package io.github.shanastasia06.productcatalogservice.product.infrastructure;

interface OutboxEventSender {
    /**
     * Sends to the topic, throws on failure
     * @param topic
     * @param key
     * @param payload  can be <code>null</code> on deleted product (tombstone)
     */
    void send(String topic, String key, String payload);
}
