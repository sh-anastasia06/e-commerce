package io.github.shanastasia06.productcatalogservice.product.infrastructure;

import io.github.shanastasia06.productcatalogservice.product.domain.Money;
import io.github.shanastasia06.productcatalogservice.product.domain.Product;

import java.time.Instant;
import java.util.UUID;

record ProductChangedMessage(
        int schemaVersion,
        UUID eventId,
        String occurredAt,
        UUID productId,
        String sku,
        String name,
        Price price,
        UUID categoryId,
        String status,
        long version
) {
    private static final int SCHEMA_VERSION = 1;

    record Price(String amount, String currency) {
        static Price from(Money money) {
            return new Price(
                    money.amount().toPlainString(),
                    money.currency().getCurrencyCode()
            );
        }
    }

    static ProductChangedMessage from(Product product, Instant now) {
        return new ProductChangedMessage(
                SCHEMA_VERSION,
                UUID.randomUUID(),
                now.toString(),
                product.getId().value(),
                product.getSku().value(),
                product.getName().value(),
                Price.from(product.getPrice()),
                product.getCategoryId().value(),
                product.getStatus().name(),
                product.getVersion()
        );
    }
}
