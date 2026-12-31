package com.portfolio.payments.webhook;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/**
 * An Adyen standard webhook: a batch of NotificationRequestItems. Field names match Adyen's JSON,
 * so a real Adyen test account can point straight at this endpoint.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AdyenNotification(String live, List<Item> notificationItems) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Item(@JsonProperty("NotificationRequestItem") NotificationRequestItem item) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record NotificationRequestItem(Map<String, String> additionalData,
                                          Amount amount,
                                          String eventCode,
                                          OffsetDateTime eventDate,
                                          String merchantAccountCode,
                                          String merchantReference,
                                          String originalReference,
                                          String pspReference,
                                          String reason,
                                          String success) {

        public String hmacSignature() {
            return additionalData == null ? null : additionalData.get("hmacSignature");
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Amount(String currency, long value) {}
}
