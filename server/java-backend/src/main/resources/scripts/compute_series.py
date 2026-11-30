import sys
import json
import math
from datetime import datetime
from collections import defaultdict


# --- small statistics helpers (pure Python, no numpy needed) ---

def get_mean(data):
    if not data:
        return 0.0
    return sum(data) / len(data)


def get_std(data):
    if len(data) < 2:
        return 0.0
    mu = get_mean(data)
    variance = sum((x - mu) ** 2 for x in data) / (len(data) - 1)
    return math.sqrt(variance)


def get_median(data):
    """Middle value of a list (average of the middle two when even-sized)."""
    if not data:
        return 0.0
    ordered = sorted(data)
    n = len(ordered)
    mid = n // 2
    if n % 2 == 0:
        return (ordered[mid - 1] + ordered[mid]) / 2.0
    return float(ordered[mid])


def get_diffs(data):
    """Differences between each value and the next one."""
    return [data[i + 1] - data[i] for i in range(len(data) - 1)]


def recursive_gap_split(rows, gap_multiplier=2.5, min_gap_abs=30,
                        min_cluster_size=5, tolerance_pct=10.0):

    if len(rows) < 2 * min_cluster_size:
        return [rows]

    sorted_rows = sorted(rows, key=lambda r: r["amount"])
    amounts = [r["amount"] for r in sorted_rows]

    diffs = get_diffs(amounts)
    if not diffs:
        return [rows]

    # A gap below tolerance% of the mean amount is noise within one series.
    mean_amount = get_mean(amounts)
    effective_min_gap = max(min_gap_abs, mean_amount * (tolerance_pct / 100.0))

    def split_at(index):
        left = sorted_rows[:index]
        right = sorted_rows[index:]
        return (recursive_gap_split(left, gap_multiplier, min_gap_abs, min_cluster_size, tolerance_pct) +
                recursive_gap_split(right, gap_multiplier, min_gap_abs, min_cluster_size, tolerance_pct))

    max_gap = max(diffs)
    median_gap = get_median(diffs)

    # When the typical gap is 0 (lots of identical amounts), fall back to the floor only.
    if median_gap == 0:
        if max_gap > effective_min_gap:
            return split_at(diffs.index(max_gap) + 1)
        return [rows]

    # Otherwise split when the biggest gap clearly stands out and clears the floor.
    if max_gap > gap_multiplier * median_gap and max_gap > effective_min_gap:
        return split_at(diffs.index(max_gap) + 1)
    return [rows]


def compute_monthly_mu(rows):
    by_month = defaultdict(list)
    for row in rows:
        try:
            month = datetime.strptime(row["date"], "%Y-%m-%d").month
            by_month[month].append(row["amount"])
        except Exception:
            pass

    monthly = {}
    for m in range(1, 13):
        monthly[str(m)] = float(get_mean(by_month[m])) if by_month[m] else 0.0
    return monthly


def is_seasonal(rows, overall_std, threshold=0.7):

    if len(rows) < 2 or overall_std == 0:
        return False

    by_month = defaultdict(list)
    for r in rows:
        try:
            m = datetime.strptime(r["date"], "%Y-%m-%d").month
            by_month[m].append(r["amount"])
        except Exception:
            pass

    monthly_stds = [get_std(by_month[m]) for m in range(1, 13) if m in by_month]
    if not monthly_stds:
        return False

    avg_monthly_std = sum(monthly_stds) / len(monthly_stds)
    return (avg_monthly_std / overall_std) < threshold


def format_cluster_levels(prefix, clusters):
    ordered = sorted(clusters, key=lambda c: get_mean([r["amount"] for r in c]))
    cluster_means = [int(get_mean([r["amount"] for r in c])) for c in ordered]
    return prefix + " | ".join(f"~{m}€" for m in cluster_means)


def select_cluster_rows(all_clusters, raw_rows, min_cluster_size):
    stable_clusters = [c for c in all_clusters if len(c) >= min_cluster_size]
    noise_clusters = [c for c in all_clusters if len(c) < min_cluster_size]
    cluster_detected = False
    cluster_message_parts = []

    if stable_clusters:
        rows = [r for cluster in stable_clusters for r in cluster]
        noise_count = sum(len(c) for c in noise_clusters)
        if noise_count > 0:
            cluster_detected = True
            cluster_message_parts.append(f"Cleaned: {noise_count} noise documents removed")
        if len(stable_clusters) > 1:
            cluster_detected = True
            cluster_message_parts.append(format_cluster_levels("Clusters: ", stable_clusters))
        return rows, noise_clusters, cluster_detected, cluster_message_parts

    if len(all_clusters) > 1:
        cluster_detected = True
        cluster_message_parts.append(format_cluster_levels("Multi-group: ", all_clusters))
    return raw_rows, noise_clusters, cluster_detected, cluster_message_parts


def build_series(group_key, raw_rows, min_cluster_size, tolerance_pct):
    # 1. Split the group into amount clusters and separate the real ones from noise.
    all_clusters = recursive_gap_split(
        raw_rows, gap_multiplier=2.2, min_gap_abs=10,
        min_cluster_size=min_cluster_size, tolerance_pct=tolerance_pct)

    rows, noise_clusters, cluster_detected, cluster_message_parts = select_cluster_rows(
        all_clusters, raw_rows, min_cluster_size)

    # 2. Amount statistics over the kept rows.
    amounts = [r["amount"] for r in rows]
    n = len(amounts)
    mu = get_mean(amounts)
    sigma = get_std(amounts)
    cv = sigma / mu if mu != 0 else 0.0

    # 3. Rhythm: sort the dates and take the median gap between documents.
    dates = []
    for r in rows:
        try:
            dates.append(datetime.strptime(r["date"], "%Y-%m-%d"))
        except Exception:
            pass
    dates.sort()

    median_gap_days = None
    if len(dates) >= 2:
        gaps = [(dates[i] - dates[i - 1]).days for i in range(1, len(dates))]
        median_gap_days = int(get_median(gaps))

    last_date = dates[-1].strftime("%Y-%m-%d") if dates else None
    use_seasonality = is_seasonal(rows, sigma, 0.7)
    monthly_mu = compute_monthly_mu(rows)

    # 4. Quality flags the UI uses to warn the user about a weak series.
    low_volume = n < 15
    high_cv = cv > 0.4

    noise_details = [
        {"id": r.get("id"), "amount": r.get("amount"), "date": r.get("date")}
        for cluster in noise_clusters for r in cluster
    ]

    identity_row = raw_rows[0] if raw_rows else {}
    group_label = identity_row.get("group_label")
    group_key_extras = identity_row.get("group_key_extras") or {}

    return {
        "group_key": group_key,
        "group_label": group_label,
        "group_key_extras": group_key_extras,
        "n": n,
        "mu": mu,
        "sigma": sigma,
        "cv": cv,
        "median_gap_days": median_gap_days,
        "last_date": last_date,
        "monthly_mu": monthly_mu,
        "use_seasonality": use_seasonality,
        "low_volume": low_volume,
        "high_cv": high_cv,
        "cluster_detected": cluster_detected,
        "cluster_message": " | ".join(cluster_message_parts),
        "ignored_document_ids": [d["id"] for d in noise_details if d["id"]],
        "noise_details": noise_details,
        "active_document_ids": [r.get("id") for r in rows if r.get("id")],
        "flagged": low_volume or high_cv or cluster_detected,
    }


def main():
    try:
        input_data = sys.stdin.read()
        if not input_data:
            return
        payload = json.loads(input_data)
    except Exception as e:
        json.dump({"error": f"Failed to parse input: {e}", "series": []}, sys.stdout)
        sys.exit(1)

    documents = payload.get("documents", [])
    # Tolerance decides whether a price gap is a real regime change or just noise
    # within one series (defaults to the system 10% when the caller doesn't send it).
    tolerance_pct = float(payload.get("tolerance_pct", 10.0) or 10.0)
    # Smallest cluster that counts as a real series; smaller ones are treated as noise.
    # Defaults to 3 (matches the UI "minimum de factures par cluster").
    min_cluster_size = max(1, int(float(payload.get("min_cluster_size", 3) or 3)))

    if not documents:
        json.dump({"series": []}, sys.stdout)
        return

    # Group the documents by the opaque identity Java already computed.
    groups = defaultdict(list)
    for inv in documents:
        groups[str(inv.get("group_key") or "")].append(inv)

    results = [
        build_series(group_key, raw_rows, min_cluster_size, tolerance_pct)
        for group_key, raw_rows in groups.items()
    ]

    json.dump({"series": results}, sys.stdout)
    sys.stdout.flush()


if __name__ == "__main__":
    main()
