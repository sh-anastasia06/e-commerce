package io.github.shanastasia06.productcatalogservice.product.service;

import io.github.shanastasia06.productcatalogservice.category.domain.CategoryId;
import io.github.shanastasia06.productcatalogservice.common.domain.PageQuery;
import io.github.shanastasia06.productcatalogservice.common.domain.PageResult;
import io.github.shanastasia06.productcatalogservice.common.exception.DomainValidationException;
import io.github.shanastasia06.productcatalogservice.common.service.AfterCommit;
import io.github.shanastasia06.productcatalogservice.product.domain.*;
import io.github.shanastasia06.productcatalogservice.product.exception.CategoryReferenceNotFoundException;
import io.github.shanastasia06.productcatalogservice.product.exception.ProductNotFoundException;
import io.github.shanastasia06.productcatalogservice.product.exception.SkuAlreadyExistsException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Currency;
import java.util.Objects;
import java.util.UUID;

@Service
public class ProductService {
    private final ProductRepository productRepository;
    private final ProductCache cache;
    private final CategoryExistenceChecker categoryExistenceChecker;
    private final ProductEventOutbox outbox;
    private final Clock clock;
    private final Currency allowedCurrency;

    public ProductService(ProductRepository productRepository, ProductCache cache, CategoryExistenceChecker categoryExistenceChecker,
                          ProductEventOutbox outbox, Clock clock, @Value("${catalog.currency}") Currency allowedCurrency) {
        this.productRepository = productRepository;
        this.cache = cache;
        this.categoryExistenceChecker = categoryExistenceChecker;
        this.outbox = outbox;
        this.clock = clock;
        this.allowedCurrency = allowedCurrency;
    }

    @Transactional
    public Product create(ProductCommand command) {
        Sku sku = new Sku(command.sku());
        ProductName name = new ProductName(command.name());
        Money price = toMoney(command.priceAmount(), command.priceCurrency());
        CategoryId categoryId = new CategoryId(command.categoryId());
        Attributes attributes = new Attributes(command.attributes());

        if (!categoryExistenceChecker.exists(categoryId)) {
            throw new CategoryReferenceNotFoundException(categoryId);
        }
        if (productRepository.existsBySku(sku)) {
            throw new SkuAlreadyExistsException(sku);
        }

        Product product = Product.create(
                sku, name, command.description(), price, categoryId, attributes, Instant.now(clock)
        );

        Product saved = productRepository.save(product);
        outbox.recordChanged(saved, Instant.now(clock));

        return saved;
    }

    public Product getById(UUID uuid, Audience audience) {
        Objects.requireNonNull(audience, "audience must not be null");

        ProductId id = new ProductId(uuid);
        Product product = cache.get(id).orElseGet(() -> {
            Product loaded = findOrThrow(id);
            cache.put(loaded);
            return loaded;
        });

        if (!audience.canSee(product)) {
            throw new ProductNotFoundException(id);
        }
        return product;
    }

    public PageResult<Product> search(ProductSearchQuery query, Audience audience) {
        Objects.requireNonNull(audience, "audience must not be null");

        PageQuery pageQuery = new PageQuery(query.page(), query.size());

        Money minPrice = query.minPrice() != null ? new Money(query.minPrice(), allowedCurrency) : null;
        Money maxPrice = query.maxPrice() != null ? new Money(query.maxPrice(), allowedCurrency) : null;

        CategoryId categoryId = query.categoryId() != null ? new CategoryId(query.categoryId()) : null;

        ProductSearchCriteria criteria = new ProductSearchCriteria(categoryId, minPrice, maxPrice, audience.statusFilter());

        return productRepository.search(criteria, pageQuery);
    }

    @Transactional
    public Product update(UUID id, ProductCommand command) {
        Sku sku = new Sku(command.sku());
        ProductName name = new ProductName(command.name());
        Money price = toMoney(command.priceAmount(), command.priceCurrency());
        CategoryId categoryId = new CategoryId(command.categoryId());
        Attributes attributes = new Attributes(command.attributes());
        String description = command.description().strip();

        Product product = findOrThrow(new ProductId(id));
        product.ensureCanBeEdited();

        if (!categoryExistenceChecker.exists(categoryId)) {
            throw new CategoryReferenceNotFoundException(categoryId);
        }
        if (productRepository.existsBySkuAndIdNot(sku, product.getId())) {
            throw new SkuAlreadyExistsException(sku);
        }

        product.update(sku, name, description, price, categoryId, attributes, Instant.now(clock));
        Product updated = productRepository.save(product);
        outbox.recordChanged(updated, Instant.now(clock));
        AfterCommit.run(() -> cache.evict(updated.getId()));
        return updated;
    }

    @Transactional
    public Product activate(UUID id) {
        Product product = findOrThrow(new ProductId(id));
        product.activate(Instant.now(clock));
        Product activated = productRepository.save(product);
        outbox.recordChanged(activated, Instant.now(clock));
        AfterCommit.run(() -> cache.evict(activated.getId()));
        return activated;
    }

    @Transactional
    public Product archive(UUID id) {
        Product product = findOrThrow(new ProductId(id));
        product.archive(Instant.now(clock));
        Product archived = productRepository.save(product);
        outbox.recordChanged(archived, Instant.now(clock));
        AfterCommit.run(() -> cache.evict(archived.getId()));
        return archived;
    }

    @Transactional
    public void delete(UUID id) {
        ProductId productId = new ProductId(id);
        Product product = findOrThrow(productId);
        product.ensureCanBeDeleted();
        productRepository.delete(product);
        outbox.recordDeleted(productId, Instant.now(clock));
        AfterCommit.run(() -> cache.evict(productId));
    }

    private Money toMoney(BigDecimal amount, String currencyCode) {
        if (currencyCode == null) {
            throw new DomainValidationException("Currency code must not be null");
        }
        Currency currency;
        try {
            currency = Currency.getInstance(currencyCode);
        } catch (IllegalArgumentException e) {
            throw new DomainValidationException("Invalid currency code '" + currencyCode + "'");
        }

        if (!currency.equals(allowedCurrency)) {
            throw new DomainValidationException("Only '" + allowedCurrency + "' allowed currencies are supported");
        }
        return new Money(amount, currency);
    }

    private Product findOrThrow(ProductId id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new ProductNotFoundException(id));
    }
}
