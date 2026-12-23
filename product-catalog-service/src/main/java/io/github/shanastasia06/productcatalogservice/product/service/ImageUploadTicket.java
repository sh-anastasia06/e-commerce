package io.github.shanastasia06.productcatalogservice.product.service;

public record ImageUploadTicket(String imageId, PresignedUpload upload) { }
