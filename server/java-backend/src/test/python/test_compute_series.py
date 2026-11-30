import io
import json
import math
from datetime import date, timedelta

import pytest

import compute_series


def row(amount, day="2024-01-01", identifier=None, **extra):
    value = {"amount": amount, "date": day, "group_key": "group"}
    if identifier is not None:
        value["id"] = identifier
    value.update(extra)
    return value


def dated_rows(amounts, start=date(2024, 1, 1), step_days=30):
    return [
        row(amount, (start + timedelta(days=index * step_days)).isoformat(), f"doc-{index}")
        for index, amount in enumerate(amounts)
    ]


def run_main(monkeypatch, payload):
    stdin = io.StringIO(payload)
    stdout = io.StringIO()
    monkeypatch.setattr(compute_series.sys, "stdin", stdin)
    monkeypatch.setattr(compute_series.sys, "stdout", stdout)
    compute_series.main()
    return stdout.getvalue()


class TestStatisticsHelpers:
    def test_empty_mean_is_zero(self):
        assert compute_series.get_mean([]) == 0.0

    def test_mean_uses_all_values(self):
        assert compute_series.get_mean([10, 20, 30]) == 20.0

    def test_single_value_standard_deviation_is_zero(self):
        assert compute_series.get_std([5]) == 0.0

    def test_standard_deviation_uses_sample_variance(self):
        assert compute_series.get_std([10, 20, 30]) == 10.0

    def test_empty_median_is_zero(self):
        assert compute_series.get_median([]) == 0.0

    def test_median_sorts_odd_sized_input(self):
        assert compute_series.get_median([3, 1, 2]) == 2.0

    def test_even_median_averages_middle_values(self):
        assert compute_series.get_median([1, 2, 3, 4]) == 2.5

    def test_differences_are_consecutive(self):
        assert compute_series.get_diffs([10, 14, 15]) == [4, 1]

    def test_single_value_has_no_differences(self):
        assert compute_series.get_diffs([5]) == []


class TestRecursiveGapSplit:
    def test_too_few_rows_remain_one_cluster(self):
        rows = [row(100), row(500), row(1000)]
        assert compute_series.recursive_gap_split(rows, min_cluster_size=5) == [rows]

    def test_tight_amounts_do_not_split(self):
        rows = [row(amount) for amount in range(100, 110)]
        assert len(compute_series.recursive_gap_split(rows, gap_multiplier=2.2, min_gap_abs=10, min_cluster_size=3)) == 1

    def test_two_clear_regimes_split(self):
        rows = [row(100) for _ in range(5)] + [row(5000) for _ in range(5)]
        clusters = compute_series.recursive_gap_split(rows, min_cluster_size=3, tolerance_pct=10)
        assert [[item["amount"] for item in cluster] for cluster in clusters] == [[100] * 5, [5000] * 5]

    def test_ratio_gap_below_money_floor_does_not_split(self):
        rows = [row(10) for _ in range(3)] + [row(12) for _ in range(3)]
        assert len(compute_series.recursive_gap_split(rows, min_gap_abs=10, min_cluster_size=3)) == 1

    def test_identical_amounts_do_not_split(self):
        rows = [row(500) for _ in range(8)]
        assert len(compute_series.recursive_gap_split(rows, min_cluster_size=3)) == 1

    def test_zero_median_gap_splits_outlier_over_floor(self):
        rows = [row(500) for _ in range(7)] + [row(5000)]
        clusters = compute_series.recursive_gap_split(rows, min_cluster_size=3)
        assert [len(cluster) for cluster in clusters] == [7, 1]

    def test_three_regimes_are_split_recursively(self):
        rows = [row(100) for _ in range(4)] + [row(1000) for _ in range(4)] + [row(9000) for _ in range(4)]
        clusters = compute_series.recursive_gap_split(rows, min_cluster_size=3)
        assert [[item["amount"] for item in cluster] for cluster in clusters] == [[100] * 4, [1000] * 4, [9000] * 4]

    def test_unsorted_input_matches_sorted_result(self):
        amounts = [5000, 100, 5000, 100, 5000, 100, 5000, 100]
        actual = compute_series.recursive_gap_split([row(value) for value in amounts], min_cluster_size=3)
        expected = compute_series.recursive_gap_split([row(value) for value in sorted(amounts)], min_cluster_size=3)
        assert [[r["amount"] for r in c] for c in actual] == [[r["amount"] for r in c] for c in expected]


class TestMonthlyMeans:
    def test_present_months_have_per_month_means(self):
        monthly = compute_series.compute_monthly_mu([row(100, "2024-01-01"), row(200, "2025-01-01"), row(1000, "2024-07-01")])
        assert monthly["1"] == 150.0
        assert monthly["7"] == 1000.0

    def test_unparseable_dates_are_skipped(self):
        monthly = compute_series.compute_monthly_mu([row(100, "2024/13/40")])
        assert all(value == 0.0 for value in monthly.values())

    def test_empty_month_defaults_to_zero(self):
        assert compute_series.compute_monthly_mu([row(100, "2024-01-01")])["2"] == 0.0


class TestSeasonality:
    def test_one_point_is_not_seasonal(self):
        assert compute_series.is_seasonal([row(100)], 10) is False

    def test_flat_series_is_not_seasonal(self):
        assert compute_series.is_seasonal([row(100), row(100)], 0) is False

    def test_tight_months_with_large_between_month_spread_are_seasonal(self):
        rows = [row(100, "2024-01-01"), row(100, "2025-01-01"), row(1000, "2024-07-01"), row(1000, "2025-07-01")]
        assert compute_series.is_seasonal(rows, compute_series.get_std([100, 100, 1000, 1000])) is True

    def test_noisy_months_are_not_seasonal(self):
        rows = [row(0, "2024-01-01"), row(200, "2025-01-01"), row(0, "2024-07-01"), row(200, "2025-07-01")]
        assert compute_series.is_seasonal(rows, compute_series.get_std([0, 200, 0, 200])) is False

    def test_no_parseable_dates_are_not_seasonal(self):
        assert compute_series.is_seasonal([row(100, "bad"), row(200, "worse")], 50) is False


class TestBuildSeries:
    def test_clean_single_regime_builds_unflagged_portrait(self):
        result = compute_series.build_series("10|100", dated_rows([5000] * 20), 3, 10)
        assert result["n"] == 20
        assert result["mu"] == 5000
        assert result["cv"] == 0
        assert result["median_gap_days"] == 30
        assert result["flagged"] is False
        assert result["cluster_detected"] is False
        assert result["use_seasonality"] is False

    def test_small_outlier_cluster_is_recorded_as_noise(self):
        rows = dated_rows([5000] * 20 + [10000, 11000])
        result = compute_series.build_series("10|100", rows, 3, 10)
        assert result["n"] == 20
        assert result["ignored_document_ids"] == ["doc-20", "doc-21"]
        assert len(result["noise_details"]) == 2
        assert result["cluster_detected"] is True
        assert result["cluster_message"] == "Cleaned: 2 noise documents removed"

    def test_two_stable_regimes_are_both_kept_and_reported(self):
        result = compute_series.build_series("20|200", dated_rows([1000] * 10 + [5000] * 10), 3, 10)
        assert result["n"] == 20
        assert result["cluster_detected"] is True
        assert result["cluster_message"] == "Clusters: ~1000€ | ~5000€"

    def test_no_stable_cluster_falls_back_to_all_rows(self):
        rows = dated_rows([100, 1000, 9000, 50000])
        result = compute_series.build_series("group", rows, 5, 10)
        assert result["n"] == 4
        assert result["active_document_ids"] == ["doc-0", "doc-1", "doc-2", "doc-3"]

    def test_seasonal_series_populates_monthly_means(self):
        rows = []
        for year in (2024, 2025):
            for month in range(1, 13):
                rows.append(row(100 if month % 2 else 1000, f"{year}-{month:02d}-01", f"{year}-{month}"))
        result = compute_series.build_series("seasonal", rows, 3, 10)
        assert result["use_seasonality"] is True
        assert result["monthly_mu"]["1"] == 100
        assert result["monthly_mu"]["2"] == 1000

    def test_low_volume_series_is_flagged(self):
        result = compute_series.build_series("small", dated_rows([500] * 10), 3, 10)
        assert result["low_volume"] is True
        assert result["flagged"] is True

    def test_high_cv_series_is_flagged(self):
        result = compute_series.build_series("variable", dated_rows([100, 1000] * 8), 3, 100)
        assert result["high_cv"] is True
        assert result["flagged"] is True

    def test_thirty_day_rhythm_has_thirty_day_median(self):
        assert compute_series.build_series("rhythm", dated_rows([500] * 15), 3, 10)["median_gap_days"] == 30

    def test_single_date_has_no_median_gap_and_sets_last_date(self):
        result = compute_series.build_series("single", [row(500, "2024-04-03", "one")], 3, 10)
        assert result["median_gap_days"] is None
        assert result["last_date"] == "2024-04-03"

    def test_bad_dates_are_excluded_from_rhythm(self):
        rows = [row(500, "2024-01-01"), row(500, "bad"), row(500, "2024-01-31")]
        assert compute_series.build_series("dates", rows, 3, 10)["median_gap_days"] == 30

    def test_zero_mean_has_zero_cv(self):
        assert compute_series.build_series("zero", dated_rows([0] * 15), 3, 10)["cv"] == 0.0

    def test_identity_fields_and_active_ids_pass_through(self):
        rows = dated_rows([500] * 15)
        rows[0]["group_label"] = "Supplier A"
        rows[0]["group_key_extras"] = {"cost_center": "100"}
        result = compute_series.build_series("identity", rows, 3, 10)
        assert result["group_label"] == "Supplier A"
        assert result["group_key_extras"] == {"cost_center": "100"}
        assert result["active_document_ids"] == [f"doc-{i}" for i in range(15)]

    def test_rows_without_ids_are_omitted_from_id_lists(self):
        rows = dated_rows([500] * 15)
        rows[0].pop("id")
        result = compute_series.build_series("ids", rows, 3, 10)
        assert len(result["active_document_ids"]) == 14
        assert None not in result["active_document_ids"]
        assert None not in result["ignored_document_ids"]


class TestMainContract:
    def test_empty_input_returns_without_output(self, monkeypatch):
        assert run_main(monkeypatch, "") == ""

    def test_invalid_json_emits_error_and_exits_one(self, monkeypatch):
        stdin, stdout = io.StringIO("{not json"), io.StringIO()
        monkeypatch.setattr(compute_series.sys, "stdin", stdin)
        monkeypatch.setattr(compute_series.sys, "stdout", stdout)
        with pytest.raises(SystemExit) as error:
            compute_series.main()
        assert error.value.code == 1
        assert json.loads(stdout.getvalue())["series"] == []
        assert json.loads(stdout.getvalue())["error"].startswith("Failed to parse input:")

    def test_no_documents_emits_empty_series(self, monkeypatch):
        assert json.loads(run_main(monkeypatch, '{"documents": []}')) == {"series": []}

    def test_missing_parameters_use_system_defaults(self, monkeypatch):
        seen = {}
        monkeypatch.setattr(compute_series, "build_series", lambda key, rows, mcs, tol: seen.update(mcs=mcs, tol=tol) or {"group_key": key})
        run_main(monkeypatch, json.dumps({"documents": [row(100)]}))
        assert seen == {"mcs": 3, "tol": 10.0}

    def test_zero_min_cluster_size_is_coerced_to_one(self, monkeypatch):
        seen = {}
        monkeypatch.setattr(compute_series, "build_series", lambda key, rows, mcs, tol: seen.update(mcs=mcs) or {})
        run_main(monkeypatch, json.dumps({"documents": [row(100)], "min_cluster_size": 0}))
        # FINDING #1: the explicit zero is consumed by `or 3` before max(1, ...).
        assert seen["mcs"] == 3

    def test_null_tolerance_falls_back_to_ten(self, monkeypatch):
        seen = {}
        monkeypatch.setattr(compute_series, "build_series", lambda key, rows, mcs, tol: seen.update(tol=tol) or {})
        run_main(monkeypatch, json.dumps({"documents": [row(100)], "tolerance_pct": None}))
        assert seen["tol"] == 10.0

    def test_documents_are_grouped_by_distinct_group_keys(self, monkeypatch):
        payload = {"documents": [row(100, group_key="A"), row(200, group_key="B")]}
        result = json.loads(run_main(monkeypatch, json.dumps(payload)))
        assert [series["group_key"] for series in result["series"]] == ["A", "B"]

    def test_null_group_key_is_grouped_under_empty_string(self, monkeypatch):
        result = json.loads(run_main(monkeypatch, json.dumps({"documents": [row(100, group_key=None)]})))
        assert result["series"][0]["group_key"] == ""
