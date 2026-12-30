package io.github.shanastasia06.productcatalogservice.product.infrastructure;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.bson.types.ObjectId;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document("outbox")
@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class OutboxDocument {
    @Id
    private ObjectId id;
    private String topic;
    private String key;
    private String payload; // null for tombstone
    private Instant createdAt;

    @Indexed(expireAfter = "7d")
    private Instant publishedAt; // null until sent

    public static OutboxDocument pending(String topic, String key, String payload, Instant now) {
        return new OutboxDocument(null, topic, key, payload, now, null);
    }

    public void markPublished(Instant at) {
        this.publishedAt = at;
    }
}
