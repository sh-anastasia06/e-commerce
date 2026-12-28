package io.github.shanastasia06.productcatalogservice.product.service;

/**
 * Details of file as found in storage, used to verify an upload
 *
 * @param sizeBytes file actual size
 * @param contentType content type saved with the file; it was declared at upload so it is verified against {@code header}
 * @param header file first bytes, used for signature checks (magic bytes)
 */
public record StoredObject(
        long sizeBytes,
        String contentType,
        byte[] header
) { }
