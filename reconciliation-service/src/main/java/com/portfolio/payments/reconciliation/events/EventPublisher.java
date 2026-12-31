package com.portfolio.payments.reconciliation.events;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class EventPublisher {

    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper json;

    public EventPublisher(KafkaTemplate<String, String> kafka, ObjectMapper json) {
        this.kafka = kafka;
        this.json = json;
    }

    public void publish(String topic, String key, Object message) {
        try {
            kafka.send(topic, key, json.writeValueAsString(message));
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Cannot serialise " + message, e);
        }
    }
}
