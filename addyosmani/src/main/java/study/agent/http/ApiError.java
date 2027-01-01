package study.agent.http;

import io.micronaut.serde.annotation.Serdeable;

@Serdeable
public record ApiError(String code, String message) {
}
