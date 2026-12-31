package com.portfolio.payments.webhook;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AdyenWebhookController {

    private static final Logger log = LoggerFactory.getLogger(AdyenWebhookController.class);

    private final AdyenHmacValidator hmac;
    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper json;
    private final MeterRegistry metrics;

    public AdyenWebhookController(AdyenHmacValidator hmac, KafkaTemplate<String, String> kafka,
                                  ObjectMapper json, MeterRegistry metrics) {
        this.hmac = hmac;
        this.kafka = kafka;
        this.json = json;
        this.metrics = metrics;
    }

    /**
     * Verify every item, hand off to Kafka, answer fast. Adyen retries until it gets "[accepted]",
     * so this endpoint only answers that once every item is safely on the topic. A bad signature
     * rejects the whole batch and nothing is published.
     */
    @PostMapping("/webhooks/adyen")
    public ResponseEntity<String> receive(@RequestBody AdyenNotification notification) throws Exception {
        List<AdyenNotification.NotificationRequestItem> items = notification.notificationItems().stream()
                .map(AdyenNotification.Item::item).toList();

        for (var item : items) {
            if (!hmac.isValid(item)) {
                log.warn("Rejected webhook: bad HMAC for pspReference {}", item.pspReference());
                metrics.counter("webhook.rejected", "reason", "hmac").increment();
                return ResponseEntity.status(401).body("invalid signature");
            }
        }
        for (var item : items) {
            // wait for the broker's ack: if Kafka is down we fail, and Adyen retries later
            kafka.send(WebhookConfig.PSP_NOTIFICATIONS, item.merchantReference(), toJson(item))
                    .get(10, TimeUnit.SECONDS);
            metrics.counter("webhook.accepted", "event", item.eventCode()).increment();
        }
        return ResponseEntity.ok("[accepted]");
    }

    private String toJson(AdyenNotification.NotificationRequestItem item) throws JsonProcessingException {
        return json.writeValueAsString(PspNotificationMessage.fromAdyen(item));
    }
}
