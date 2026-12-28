package io.github.shanastasia06.productcatalogservice.product.api;

import io.github.shanastasia06.productcatalogservice.product.service.ConfirmResult;
import io.github.shanastasia06.productcatalogservice.product.service.ProductImageService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/products/{id}/images")
class ProductImageController {

    private final ProductImageService imageService;
    private final ImageApiMapper imageApiMapper;

    ProductImageController(ProductImageService imageService, ImageApiMapper imageApiMapper) {
        this.imageService = imageService;
        this.imageApiMapper = imageApiMapper;
    }

    @PostMapping("/upload-url")
    ImageUploadResponse requestUpload(@PathVariable UUID id,
                                      @Valid @RequestBody ImageUploadRequest request) {
        return imageApiMapper.toUploadResponse(
                imageService.requestUpload(id, request.contentType(), request.sizeBytes()));
    }

    @PostMapping
    ResponseEntity<ImageResponse> confirm(@PathVariable UUID id,
                                          @Valid @RequestBody ImageConfirmedRequest request) {
        ConfirmResult result = imageService.confirmUpload(id, request.imageId());
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(imageApiMapper.toResponse(result.image()));
    }

    @DeleteMapping("/{imageId}")
    ResponseEntity<Void> delete(@PathVariable UUID id, @PathVariable String imageId) {
        imageService.removeImage(id, imageId);
        return ResponseEntity.noContent().build();
    }
}
