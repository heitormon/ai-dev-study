package study.webhook.domain;

public final class DuplicateDeliveryException extends RuntimeException {

    public DuplicateDeliveryException(String source, String deliveryId) {
        super("delivery " + source + "/" + deliveryId + " is already stored");
    }
}
