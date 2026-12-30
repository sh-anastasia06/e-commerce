package io.github.shanastasia06.productcatalogservice.product.infrastructure;

import io.github.shanastasia06.productcatalogservice.common.exception.EventSendException;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.config.ConfigResource;
import org.apache.kafka.common.serialization.StringSerializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.testcontainers.kafka.KafkaContainer;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;
import static org.assertj.core.api.AssertionsForInterfaceTypes.assertThat;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertTimeout;

class KafkaOutboxEventSenderTest {
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka-native:3.8.0");

    private static DefaultKafkaProducerFactory<String, String> factory;
    private static KafkaOutboxEventSender sender;

    @BeforeAll
    static void start() {
        KAFKA.start();
        factory = producerFactory(KAFKA.getBootstrapServers());
        sender = sender(factory);
    }

    @AfterAll
    static void stop() {
        factory.destroy();
        KAFKA.stop();
    }

    @Test
    void messageArrivesWithSameKeyAndValue() {
        var topic = "test-" + UUID.randomUUID();

        sender.send(topic, "key-1", "{\"name\":\"Keyboard\"}");

        var record = readOne(KAFKA.getBootstrapServers(), topic);
        assertThat(record.key()).isEqualTo("key-1");
        assertThat(record.value()).isEqualTo("{\"name\":\"Keyboard\"}");
    }

    @Test
    void nullPayloadArrivesAsTombstone() {
        var topic = "test-" + UUID.randomUUID();

        sender.send(topic, "key-1", null);

        var record = readOne(KAFKA.getBootstrapServers(), topic);
        assertThat(record.key()).isEqualTo("key-1");
        assertThat(record.value()).isNull();
    }

    @Test
    void unreachableBrokerThrowsEventSendException() {
        var deadFactory = producerFactory("localhost:1");   // nothing listens here
        try {
            var deadSender = sender(deadFactory);

            assertTimeout(Duration.ofSeconds(15), () ->
                    assertThatThrownBy(() -> deadSender.send("any", "key", "value"))
                            .isInstanceOf(EventSendException.class));
        } finally {
            deadFactory.destroy();
        }
    }

    @Test
    void topicIsCompactedAndHasThreePartitions() {
        Map<String, Object> config =
                Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        new KafkaAdmin(config)
                .createOrModifyTopics(new ProductTopicConfiguration().productChangedTopic());
        var resource = new ConfigResource(ConfigResource.Type.TOPIC, "product-changed");

        try (var admin = Admin.create(config)) {
            await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
                var topic = admin.describeTopics(List.of("product-changed"))
                        .allTopicNames().get().get("product-changed");
                assertThat(topic.partitions()).hasSize(3);

                var topicConfig = admin.describeConfigs(List.of(resource)).all().get().get(resource);
                assertThat(topicConfig.get("cleanup.policy").value()).isEqualTo("compact");
            });
        }
    }

    // ----- helpers, also used by OutboxRelayKafkaTest -----

    static DefaultKafkaProducerFactory<String, String> producerFactory(String servers) {
        // the same settings as in application.yaml
        return new DefaultKafkaProducerFactory<>(Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, servers,
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                ProducerConfig.ACKS_CONFIG, "all",
                ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true,
                ProducerConfig.MAX_BLOCK_MS_CONFIG, 5000,
                ProducerConfig.REQUEST_TIMEOUT_MS_CONFIG, 5000,
                ProducerConfig.DELIVERY_TIMEOUT_MS_CONFIG, 10000));
    }

    static KafkaOutboxEventSender sender(DefaultKafkaProducerFactory<String, String> factory) {
        return new KafkaOutboxEventSender(new KafkaTemplate<>(factory), Duration.ofSeconds(12));
    }

    static ConsumerRecord<String, String> readOne(String servers, String topic) {
        Map<String, Object> props = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, servers,
                ConsumerConfig.GROUP_ID_CONFIG, "test-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);

        try (var consumer = new KafkaConsumer<String, String>(props)) {
            consumer.subscribe(List.of(topic));
            var records = new ArrayList<ConsumerRecord<String, String>>();
            await().pollInSameThread()          // KafkaConsumer is not thread-safe
                    .atMost(Duration.ofSeconds(15))
                    .until(() -> {
                        consumer.poll(Duration.ofMillis(200)).forEach(records::add);
                        return !records.isEmpty();
                    });
            assertThat(records).hasSize(1);
            return records.getFirst();
        }
    }
}
