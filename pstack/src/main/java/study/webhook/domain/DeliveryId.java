package study.webhook.domain;

public record DeliveryId(String value) {

    public DeliveryId {
        if (value == null) {
            throw new IllegalArgumentException("delivery id is required");
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty() || trimmed.length() > 128 || !isSinglePathSegment(trimmed)) {
            throw new IllegalArgumentException(
                    "delivery id must be 1 to 128 characters and must not contain path separators");
        }
        value = trimmed;
    }

    public static DeliveryId parse(String raw) {
        return new DeliveryId(raw);
    }

    private static boolean isSinglePathSegment(String value) {
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '/' || c == '\\' || Character.isISOControl(c)) {
                return false;
            }
        }
        return true;
    }
}
