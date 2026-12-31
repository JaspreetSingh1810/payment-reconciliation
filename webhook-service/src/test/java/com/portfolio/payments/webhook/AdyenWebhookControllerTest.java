package com.portfolio.payments.webhook;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AdyenWebhookController.class)
@Import({AdyenHmacValidator.class, AdyenWebhookControllerTest.Metrics.class})
class AdyenWebhookControllerTest {

    @TestConfiguration
    static class Metrics {
        @Bean SimpleMeterRegistry meterRegistry() { return new SimpleMeterRegistry(); }
    }

    @Autowired MockMvc mvc;
    @Autowired AdyenHmacValidator hmac;
    @MockitoBean KafkaTemplate<String, String> kafka;

    static String body(String signature) {
        return """
            {"live":"false","notificationItems":[{"NotificationRequestItem":{
              "additionalData":{"hmacSignature":"%s"},
              "amount":{"currency":"INR","value":129900},
              "eventCode":"REFUND","eventDate":"2026-12-26T10:15:00+05:30",
              "merchantAccountCode":"RetailStoresIN","merchantReference":"ORD-1001",
              "originalReference":"PSP-1001","pspReference":"PSP-1001R","reason":null,"success":"true"}}]}
            """.formatted(signature);
    }

    @Test
    void publishesASignedNotification() throws Exception {
        when(kafka.send(anyString(), anyString(), anyString())).thenReturn(CompletableFuture.completedFuture(null));
        String sig = hmac.sign(AdyenHmacValidatorTest.item(129900, null));

        mvc.perform(post("/webhooks/adyen").contentType(MediaType.APPLICATION_JSON).content(body(sig)))
                .andExpect(status().isOk())
                .andExpect(content().string("[accepted]"));
        verify(kafka).send(eq("psp-notifications"), eq("ORD-1001"), anyString());
    }

    @Test
    void rejectsABadSignatureAndPublishesNothing() throws Exception {
        mvc.perform(post("/webhooks/adyen").contentType(MediaType.APPLICATION_JSON).content(body("bm90LXZhbGlk")))
                .andExpect(status().isUnauthorized());
        verify(kafka, never()).send(anyString(), anyString(), anyString());
    }
}
