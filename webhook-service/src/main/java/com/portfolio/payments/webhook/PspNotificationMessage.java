package com.portfolio.payments.webhook;

import java.time.OffsetDateTime;

/**
 * What goes on the psp-notifications topic. Provider-neutral, so reconciliation-service doesn't
 * depend on Adyen's format; a second PSP would get its own webhook endpoint and the same message.
 */
public record PspNotificationMessage(String psp, String pspReference, String originalReference,
                                     String merchantReference, String eventCode, boolean success,
                                     long amountMinor, String currency, String reason, OffsetDateTime eventDate) {

    static PspNotificationMessage fromAdyen(AdyenNotification.NotificationRequestItem i) {
        return new PspNotificationMessage("ADYEN", i.pspReference(), i.originalReference(), i.merchantReference(),
                i.eventCode(), Boolean.parseBoolean(i.success()), i.amount().value(), i.amount().currency(),
                i.reason(), i.eventDate());
    }
}
