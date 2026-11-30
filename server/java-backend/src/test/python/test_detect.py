import io
import json

import pytest

import detect


def payload(amount=1000, mu=1000, **overrides):
    value = {"amount": amount, "mu": mu, "date": "2026-07-01", "tolerance_pct": 10}
    value.update(overrides)
    return value


def run_main(monkeypatch, value):
    stdout = io.StringIO()
    monkeypatch.setattr(detect.sys, "stdin", io.StringIO(value))
    monkeypatch.setattr(detect.sys, "stdout", stdout)
    detect.main()
    return json.loads(stdout.getvalue())


class TestClassifySeverity:
    def test_score_sixty_is_ok(self):
        assert detect.classify_severity(60) == "OK"

    def test_score_just_over_sixty_is_alert(self):
        assert detect.classify_severity(60.01) == "ALERTE"

    def test_score_eighty_five_is_alert(self):
        assert detect.classify_severity(85) == "ALERTE"

    def test_score_just_over_eighty_five_is_critical(self):
        assert detect.classify_severity(85.01) == "CRITIQUE"

    def test_score_one_hundred_is_critical(self):
        assert detect.classify_severity(100) == "CRITIQUE"

    def test_score_zero_is_ok(self):
        assert detect.classify_severity(0) == "OK"


class TestReferenceMean:
    def test_non_seasonal_payload_uses_flat_mean(self):
        assert detect.get_reference_mu(payload(use_seasonality=False)) == (1000, False)

    def test_seasonal_payload_uses_present_month_mean(self):
        assert detect.get_reference_mu(payload(use_seasonality=True, monthly_mu={"7": 1550})) == (1550, True)

    def test_zero_month_mean_falls_back_to_flat_mean(self):
        assert detect.get_reference_mu(payload(use_seasonality=True, monthly_mu={"7": 0})) == (1000, False)

    def test_missing_month_mean_falls_back_to_flat_mean(self):
        assert detect.get_reference_mu(payload(use_seasonality=True, monthly_mu={"1": 1550})) == (1000, False)

    def test_bad_date_falls_back_to_flat_mean(self):
        assert detect.get_reference_mu(payload(use_seasonality=True, monthly_mu={"7": 1550}, date="oops")) == (1000, False)


class TestDetectAmount:
    def test_amount_inside_band_has_zero_score(self):
        result = detect.detect_amount(payload(amount=1050))
        assert result[0] == 0
        assert result[4] is None

    def test_amount_on_upper_edge_is_in_band(self):
        assert detect.detect_amount(payload(amount=1100))[0] == 0

    def test_amount_just_over_band_scores_sixty_point_two_five(self):
        result = detect.detect_amount(payload(amount=1101))
        assert result[0] == pytest.approx(60.25)
        assert result[4] == "EXCEEDS"
        assert detect.classify_severity(result[0]) == "ALERTE"

    def test_amount_one_band_over_scores_eighty_five(self):
        result = detect.detect_amount(payload(amount=1200))
        assert result[0] == 85
        assert result[4] == "EXCEEDS"

    def test_far_over_amount_is_capped_at_one_hundred(self):
        result = detect.detect_amount(payload(amount=1260))
        assert result[0] == 100
        assert detect.classify_severity(result[0]) == "CRITIQUE"

    def test_amount_below_band_scores_symmetrically(self):
        result = detect.detect_amount(payload(amount=800))
        assert result[0] == 85
        assert result[4] == "BELOW"

    def test_zero_mean_guard_scores_positive_amount_one_hundred(self):
        result = detect.detect_amount(payload(amount=50, mu=0))
        assert result[0] == 100
        assert result[4] == "EXCEEDS"

    def test_omitted_tolerance_uses_ten_percent(self):
        value = payload(amount=1101)
        value.pop("tolerance_pct")
        assert detect.detect_amount(value)[0] == pytest.approx(60.25)

    def test_seasonal_amount_is_scored_against_month_mean(self):
        result = detect.detect_amount(payload(amount=3000, use_seasonality=True, monthly_mu={"7": 1550}))
        assert result[1] == 1550
        assert result[5] is True


class TestScoreOne:
    def test_anomaly_shape_explains_amount_limit_normal_and_tolerance(self):
        result = detect.score_one(payload(amount=1200))
        assert result["anomaly_type"] == "AMOUNT"
        assert "amount 1200.00" in result["explanation"]
        assert "limit 1100.00" in result["explanation"]
        assert "normal 1000.00" in result["explanation"]
        assert "tolerance 10%" in result["explanation"]

    def test_seasonal_anomaly_explanation_mentions_month_mean(self):
        result = detect.score_one(payload(amount=3000, use_seasonality=True, monthly_mu={"7": 1550}))
        assert "moyenne du mois (saisonnalité)" in result["explanation"]

    def test_below_anomaly_uses_below_verb(self):
        assert "is below" in detect.score_one(payload(amount=800))["explanation"]

    def test_normal_amount_has_non_anomaly_shape(self):
        result = detect.score_one(payload(amount=1000))
        assert result["score"] == 0
        assert result["anomaly_type"] is None
        assert result["explanation"] == ""
        assert result["severity"] == "OK"

    def test_numeric_result_fields_are_rounded_to_two_decimals(self):
        result = detect.score_one(payload(amount=1101.333, mu=1000.123))
        assert result["score"] == round(result["score"], 2)
        assert result["reference_mu"] == 1000.12
        assert result["min_acceptable"] == 900.11
        assert result["max_acceptable"] == 1100.14


class TestMainContract:
    def test_single_object_is_wrapped_as_one_result(self, monkeypatch):
        result = run_main(monkeypatch, json.dumps(payload(amount=1000)))
        assert len(result) == 1

    def test_array_results_preserve_input_order(self, monkeypatch):
        values = [payload(amount=1000), payload(amount=1200), payload(amount=800)]
        result = run_main(monkeypatch, json.dumps(values))
        assert [item["score"] for item in result] == [0, 85, 85]

    def test_invalid_json_emits_safe_result_and_exits_one(self, monkeypatch):
        stdout = io.StringIO()
        monkeypatch.setattr(detect.sys, "stdin", io.StringIO("{bad"))
        monkeypatch.setattr(detect.sys, "stdout", stdout)
        with pytest.raises(SystemExit) as error:
            detect.main()
        result = json.loads(stdout.getvalue())
        assert error.value.code == 1
        assert result[0]["severity"] == "OK"
        assert result[0]["explanation"].startswith("Parse error:")

    def test_score_sixty_remains_ok_like_java_alert_gate(self, monkeypatch):
        monkeypatch.setattr(detect, "score_one", lambda value: {"score": 60, "severity": detect.classify_severity(60)})
        result = run_main(monkeypatch, json.dumps(payload(amount=1100)))
        assert result[0]["score"] == 60
        assert result[0]["severity"] == "OK"
