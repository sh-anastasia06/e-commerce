package io.github.shanastasia06.productcatalogservice.product.infrastructure;

import io.github.shanastasia06.productcatalogservice.common.exception.EventSendException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;

/**
 * Created only if <code>catalog.outbox.relay.enabled</code> property is <code>true</code>
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "catalog.outbox.relay.enabled", havingValue = "true")
class OutboxRelay {

    private final MongoTemplate mongoTemplate;
    private final OutboxEventSender sender;
    private final Clock clock;
    private final int batchSize;

    OutboxRelay(MongoTemplate mongoTemplate, OutboxEventSender sender, Clock clock,
                @Value("${catalog.outbox.batch-size:100}") int batchSize) {
        this.mongoTemplate = mongoTemplate;
        this.sender = sender;
        this.clock = clock;
        this.batchSize = batchSize;
    }

    /**
     * Waits the given time between one run ending and the next starting.
     * <p>To set time use <code>catalog.outbox.poll-interval</code>, default value is <code>500ms</code>.</p>
     */
    @Scheduled(fixedDelayString = "${catalog.outbox.poll-interval:500ms}")
    void poll() {
        publishPending();
    }

    void publishPending() {
        var query = Query.query(Criteria.where("publishedAt").is(null))
                .with(Sort.by("id").ascending())
                .limit(batchSize);

        for (OutboxDocument row : mongoTemplate.find(query, OutboxDocument.class)) {
            try {
                sender.send(row.getTopic(), row.getKey(), row.getPayload());
            } catch (EventSendException e) {
                log.warn("Outbox send failed: id={} error={}",
                        row.getId(), row.getKey(), e.getMessage());
                break; // keeps the order
            }
            mongoTemplate.updateFirst(
                    Query.query(Criteria.where("id").is(row.getId())),
                    Update.update("publishedAt", clock.instant()),
                    OutboxDocument.class
            );
        }
    }
}
