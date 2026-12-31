package com.portfolio.payments.reconciliation.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.portfolio.payments.reconciliation.domain.PaymentRepository;
import com.portfolio.payments.reconciliation.recon.ActionService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class PaymentListeners {

    private final ObjectMapper json;
    private final PaymentRepository payments;
    private final ActionService actions;

    public PaymentListeners(ObjectMapper json, PaymentRepository payments, ActionService actions) {
        this.json = json;
        this.payments = payments;
        this.actions = actions;
    }

    /** Saving the notification and updating the ledger happen together, or not at all. */
    @KafkaListener(id = "psp-notifications", topics = Topics.PSP_NOTIFICATIONS)
    @Transactional
    public void onNotification(String payload) throws Exception {
        PspNotificationMessage n = json.readValue(payload, PspNotificationMessage.class);
        boolean firstTime = payments.saveNotification(n.pspReference(), n.originalReference(),
                n.merchantReference(), n.eventCode(), n.success(), n.amountMinor(), n.currency(),
                n.reason(), n.eventDate());
        if (!firstTime || !n.success()) return;   // duplicate delivery or failed event: no ledger change

        String newStatus = switch (n.eventCode()) {
            case "CAPTURE" -> "CAPTURED";
            case "REFUND" -> "REFUNDED";
            case "CHARGEBACK" -> "CHARGEBACK";
            case "CANCELLATION" -> "CANCELLED";
            default -> null;
        };
        if (newStatus != null) payments.setStatus(n.merchantReference(), newStatus);
    }

    @KafkaListener(id = "recon-exceptions", topics = Topics.RECON_EXCEPTIONS)
    public void onException(String payload) throws Exception {
        Topics.ExceptionMessage m = json.readValue(payload, Topics.ExceptionMessage.class);
        actions.resolve(m.exceptionId());
    }
}
