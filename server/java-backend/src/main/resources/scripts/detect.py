import sys
import json
from datetime import datetime

# A score above ALERTE is critical; above OK (but not critical) is an alert.
SEVERITY_OK = 60
SEVERITY_ALERTE = 85


def classify_severity(score):
    if score > SEVERITY_ALERTE:
        return "CRITIQUE"
    if score > SEVERITY_OK:
        return "ALERTE"
    return "OK"


def get_reference_mu(payload):
    """Return (reference_mu, seasonal) — when the series is seasonal and has a mean for the
    document's month, that month's mean is used and seasonal=True."""
    use_seasonality = payload.get("use_seasonality", False)
    monthly_mu = payload.get("monthly_mu") or {}
    mu = float(payload["mu"])

    if use_seasonality and monthly_mu:
        try:
            document_date = datetime.strptime(payload["date"], "%Y-%m-%d")
            month_key = str(document_date.month)
            if month_key in monthly_mu and monthly_mu[month_key]:
                return float(monthly_mu[month_key]), True
        except Exception:
            pass
    return mu, False


def detect_amount(payload):

    amount = float(payload["amount"])
    tolerance_pct = float(payload.get("tolerance_pct", 10.0))
    reference_mu, seasonal = get_reference_mu(payload)

    max_acceptable = reference_mu * (1 + tolerance_pct / 100)
    min_acceptable = reference_mu * (1 - tolerance_pct / 100)
    band_width = reference_mu * tolerance_pct / 100  # one "tolerance band"

    if amount > max_acceptable:
        excess = amount - max_acceptable
        score = min(100.0, 60.0 + (excess / band_width) * 25.0) if band_width else 100.0
        return score, reference_mu, min_acceptable, max_acceptable, "EXCEEDS", seasonal

    if amount < min_acceptable:
        deficit = min_acceptable - amount
        score = min(100.0, 60.0 + (deficit / band_width) * 25.0) if band_width else 100.0
        return score, reference_mu, min_acceptable, max_acceptable, "BELOW", seasonal

    return 0.0, reference_mu, min_acceptable, max_acceptable, None, seasonal


def score_one(payload):
    score, reference_mu, min_acceptable, max_acceptable, direction, seasonal = detect_amount(payload)
    anomaly_type = None
    explanation = ""

    if score > 0:
        anomaly_type = "AMOUNT"
        tolerance_pct = payload.get("tolerance_pct", 10)
        limit = max_acceptable if direction == "EXCEEDS" else min_acceptable
        season_txt = " — moyenne du mois (saisonnalité)" if seasonal else ""
        verb = "exceeds" if direction == "EXCEEDS" else "is below"
        explanation = (
            f"amount {payload['amount']:.2f} {verb} limit {limit:.2f} "
            f"(normal {reference_mu:.2f}{season_txt}, tolerance {tolerance_pct}%)"
        )

    return {
        "score": round(score, 2),
        "severity": classify_severity(score),
        "anomaly_type": anomaly_type,
        "explanation": explanation,
        "reference_mu": round(reference_mu, 2) if reference_mu is not None else None,
        "min_acceptable": round(min_acceptable, 2) if min_acceptable is not None else None,
        "max_acceptable": round(max_acceptable, 2) if max_acceptable is not None else None,
        "seasonal": seasonal,
    }


def main():
    try:
        payload = json.loads(sys.stdin.read())
    except Exception as e:
        json.dump([{
            "score": 0.0, "severity": "OK", "anomaly_type": None,
            "explanation": f"Parse error: {e}", "reference_mu": None, "max_acceptable": None,
        }], sys.stdout)
        sys.exit(1)

    # Accept a single object as well as an array.
    if isinstance(payload, dict):
        payload = [payload]

    results = [score_one(item) for item in payload]
    json.dump(results, sys.stdout)


if __name__ == "__main__":
    main()
