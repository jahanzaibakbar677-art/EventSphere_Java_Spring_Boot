package com.eventsphere.service.payment;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Deterministic, credential-free payment simulator. Never contacts a real provider. */
@Component
public class SimulatedPaymentGateway implements PaymentGateway {

    private static final Logger log = LoggerFactory.getLogger(SimulatedPaymentGateway.class);

    @Override
    public GatewayResult charge(ChargeRequest request) {
        String gatewayReference = "SIM-" + UUID.randomUUID().toString().substring(0, 13).toUpperCase();
        if (request.simulatedOutcome() == SimulatedOutcome.SUCCESS) {
            log.info("Simulated charge approved: payment={} amount={} {}", request.paymentReference(),
                    request.amount(), request.currency());
            return new GatewayResult(true, gatewayReference, null);
        }
        String reason = request.simulatedFailureReason() != null ? request.simulatedFailureReason() : "Simulated card decline";
        log.info("Simulated charge declined: payment={} reason={}", request.paymentReference(), reason);
        return new GatewayResult(false, gatewayReference, reason);
    }

    @Override
    public GatewayResult refund(RefundRequest request) {
        log.info("Simulated refund: payment={} amount={} {}", request.paymentReference(), request.amount(), request.currency());
        return new GatewayResult(true, "SIMR-" + UUID.randomUUID().toString().substring(0, 13).toUpperCase(), null);
    }
}
