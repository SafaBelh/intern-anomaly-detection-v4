package com.anomaly.detection.support;

import com.anomaly.detection.engine.python.DetectRequest;

public final class PythonPayloadFixtures {
    private PythonPayloadFixtures() {
    }

    public static DetectRequest amountRequest(double mu, double tolerancePct, double amount) {
        DetectRequest request = new DetectRequest();
        request.setMu(mu);
        request.setTolerancePct(tolerancePct);
        request.setAmount(amount);
        request.setDate("2026-07-01");
        return request;
    }
}
