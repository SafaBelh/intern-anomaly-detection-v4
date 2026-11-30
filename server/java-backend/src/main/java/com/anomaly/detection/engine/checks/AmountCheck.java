package com.anomaly.detection.engine.checks;

import com.anomaly.detection.engine.python.DetectRequest;
import com.anomaly.detection.engine.python.DetectResponse;
import org.springframework.stereotype.Component;

@Component
public class AmountCheck implements DetectionCheck {

    private record AmountScore(double score, String direction, double limit) {}

    @Override
    public String name() {
        return "AMOUNT";
    }

    @Override
    public Category category() {
        return Category.ROW;
    }

    public DetectResponse score(DetectRequest req) {
        DetectResponse out = new DetectResponse();
        double mu = referenceMean(req);
        double tolPct = req.getTolerancePct() != null ? req.getTolerancePct() : 10.0;
        double amount = req.getAmount() != null ? req.getAmount() : 0.0;
        if (mu <= 0) { out.setScore(0.0); out.setSeverity("OK"); return out; }
        double max = mu * (1 + tolPct / 100);
        double min = mu * (1 - tolPct / 100);
        double denom = mu * tolPct / 100;
        AmountScore amountScore = scoreAmount(amount, min, max, denom);
        out.setScore(Math.round(amountScore.score() * 100.0) / 100.0);
        out.setSeverity(severityFor(amountScore.score()));
        out.setReferenceMu(Math.round(mu * 100.0) / 100.0);
        out.setMaxAcceptable(Math.round(amountScore.limit() * 100.0) / 100.0);
        if (amountScore.score() > 0) {
            out.setAnomalyType("AMOUNT");
            out.setExplanation(amountExplanation(amount, amountScore, mu, tolPct));
        }
        return out;
    }

    private double referenceMean(DetectRequest req) {
        double mu = req.getMu() != null ? req.getMu() : 0.0;
        if (Boolean.TRUE.equals(req.getUseSeasonality()) && req.getMonthlyMu() != null && req.getDate() != null) {
            return seasonalMean(req, mu);
        }
        return mu;
    }

    private double seasonalMean(DetectRequest req, double fallback) {
        try {
            int month = java.time.LocalDate.parse(req.getDate()).getMonthValue();
            Double seasonal = req.getMonthlyMu().get(month);
            return seasonal != null && seasonal > 0 ? seasonal : fallback;
        } catch (Exception _) {
            return fallback;
        }
    }

    private AmountScore scoreAmount(double amount, double min, double max, double denom) {
        if (amount > max) return new AmountScore(limitScore(amount - max, denom), "EXCEEDS", max);
        if (amount < min) return new AmountScore(limitScore(min - amount, denom), "BELOW", min);
        return new AmountScore(0, null, max);
    }

    private double limitScore(double diff, double denom) {
        return denom > 0 ? Math.min(100, 60 + diff / denom * 25) : 100;
    }

    private String severityFor(double score) {
        if (score > 85) return "CRITIQUE";
        if (score > 60) return "ALERTE";
        return "OK";
    }

    private String amountExplanation(double amount, AmountScore amountScore, double mu, double tolPct) {
        return "montant " + String.format(java.util.Locale.FRANCE, "%.2f", amount)
                + ("EXCEEDS".equals(amountScore.direction()) ? " dépasse la limite " : " est sous la limite ")
                + String.format(java.util.Locale.FRANCE, "%.2f", amountScore.limit())
                + " (normal " + String.format(java.util.Locale.FRANCE, "%.2f", mu) + ", tolérance " + tolPct + "%)";
    }
}
