package io.github.shanastasia06.productcatalogservice.product.infrastructure;

import io.github.shanastasia06.productcatalogservice.product.domain.Product;
import io.github.shanastasia06.productcatalogservice.product.domain.ProductId;
import io.github.shanastasia06.productcatalogservice.product.service.ProductEventOutbox;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;

@Component
@RequiredArgsConstructor
public class MongoProductEventOutbox implements ProductEventOutbox {

    private static final String TOPIC = "product-changed";

    private final MongoTemplate mongoTemplate;
    private final JsonMapper jsonMapper;

    @Override
    public void recordChanged(Product saved, Instant now) {
        var message = ProductChangedMessage.from(saved, now);
        insert(message.productId().toString(), jsonMapper.writeValueAsString(message), now);
    }

    @Override
    public void recordDeleted(ProductId id, Instant now) {
        insert(id.toString(), null, now);
    }

    private void insert(String key, String payload, Instant now) {
        mongoTemplate.insert(OutboxDocument.pending(TOPIC, key, payload, now));
    }
}
