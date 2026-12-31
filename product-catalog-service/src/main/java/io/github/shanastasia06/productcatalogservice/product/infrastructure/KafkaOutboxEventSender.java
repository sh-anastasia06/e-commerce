package io.github.shanastasia06.productcatalogservice.product.infrastructure;

import io.github.shanastasia06.productcatalogservice.common.exception.EventSendException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
class KafkaOutboxEventSender implements OutboxEventSender {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final Duration sendTimeout;

    KafkaOutboxEventSender(KafkaTemplate<String, String> kafkaTemplate,
                           @Value("${catalog.outbox.send-timeout:12s}") Duration sendTimeout) {
        this.kafkaTemplate = kafkaTemplate;
        this.sendTimeout = sendTimeout;
    }

    @Override
    public void send(String topic, String key, String payload) {
        try {
            kafkaTemplate.send(topic, key, payload)
                    .get(sendTimeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new EventSendException("Interrupted while sending", e);
        } catch (ExecutionException | TimeoutException | KafkaException e) {
            throw new EventSendException("Kafka send failed: " + e.getMessage(), e);
        }
    }
}
