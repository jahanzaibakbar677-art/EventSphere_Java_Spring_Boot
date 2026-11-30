package com.eventsphere.service.payment;

import java.math.BigDecimal;

/**
 * Port to an external payment provider. EventSphere ships only a simulated implementation; a real
 * provider adapter would implement this interface without touching booking or payment services.
 */
public interface PaymentGateway {

    GatewayResult charge(ChargeRequest request);

    GatewayResult refund(RefundRequest request);

    /**
     * @param simulatedOutcome only meaningful for the simulator; real adapters ignore it
     */
    record ChargeRequest(String paymentReference, BigDecimal amount, String currency, SimulatedOutcome simulatedOutcome,
                         String simulatedFailureReason) {
    }

    record RefundRequest(String paymentReference, String gatewayReference, BigDecimal amount, String currency) {
    }

    record GatewayResult(boolean successful, String gatewayReference, String failureReason) {
    }

    enum SimulatedOutcome { SUCCESS, FAILURE }
}
