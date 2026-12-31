package io.github.shanastasia06.productcatalogservice.common.exception;

public class EventSendException extends RuntimeException {
    public EventSendException(String message, Throwable cause) {
        super(message, cause);
    }
}
