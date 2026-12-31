package study.webhook.domain;

import java.util.regex.Pattern;

public record SourceId(String value) {

    private static final Pattern PATTERN = Pattern.compile("[a-z0-9][a-z0-9_-]{0,63}");

    public SourceId {
        if (value == null || !PATTERN.matcher(value).matches()) {
            throw new IllegalArgumentException(
                    "source must match [a-z0-9][a-z0-9_-]{0,63}, got: " + value);
        }
    }

    public static SourceId parse(String raw) {
        return new SourceId(raw);
    }
}
