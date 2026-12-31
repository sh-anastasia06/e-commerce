package io.github.shanastasia06.productcatalogservice.product.infrastructure;

import io.github.shanastasia06.productcatalogservice.TestcontainersConfiguration;
import io.github.shanastasia06.productcatalogservice.product.domain.ProductFixtures;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.data.mongodb.test.autoconfigure.DataMongoTest;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

import org.testcontainers.kafka.KafkaContainer;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;

@DataMongoTest
@Import({
        TestcontainersConfiguration.class,
        MongoProductRepository.class,
        ProductMapperImpl.class,
        MongoProductEventOutbox.class
})
@ImportAutoConfiguration(JacksonAutoConfiguration.class)
class OutboxRelayKafkaTest {
    private static final Instant NOW = Instant.parse("2026-12-30T10:00:00Z");
    private static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka-native:3.8.0");

    @Autowired MongoProductEventOutbox outbox;
    @Autowired MongoProductRepository repository;
    @Autowired MongoTemplate mongoTemplate;

    @BeforeAll
    static void startKafka() {
        KAFKA.start();
    }

    @AfterAll
    static void stopKafka() {
        KAFKA.stop();
    }

    @BeforeEach
    void clean() {
        mongoTemplate.remove(new Query(), OutboxDocument.class);
        mongoTemplate.remove(new Query(), ProductDocument.class);
    }

    @Test
    void recordedEventReachesKafkaAndRowIsMarked() {
        var saved = repository.save(ProductFixtures.draftProduct());
        outbox.recordChanged(saved, NOW);
        var row = mongoTemplate.findAll(OutboxDocument.class).getFirst();

        var factory = KafkaOutboxEventSenderTest.producerFactory(KAFKA.getBootstrapServers());
        try {
            var relay = new OutboxRelay(mongoTemplate, KafkaOutboxEventSenderTest.sender(factory),
                    Clock.fixed(NOW, ZoneOffset.UTC), 100);

            relay.publishPending();
        } finally {
            factory.destroy();
        }

        var record = KafkaOutboxEventSenderTest.readOne(KAFKA.getBootstrapServers(), "product-changed");
        assertThat(record.key()).isEqualTo(row.getKey());
        assertThat(record.value()).isEqualTo(row.getPayload());
        assertThat(mongoTemplate.findAll(OutboxDocument.class).getFirst().getPublishedAt())
                .isEqualTo(NOW);
    }
}
