package io.github.shanastasia06.productcatalogservice.product.service;

import io.github.shanastasia06.productcatalogservice.product.domain.Product;
import io.github.shanastasia06.productcatalogservice.product.domain.ProductId;

import java.time.Instant;

/**
 * Must be called inside the same transactions as the aggregate change
 */
public interface ProductEventOutbox {
    void recordChanged(Product saved, Instant now);
    void recordDeleted(ProductId id,Instant now);
}
