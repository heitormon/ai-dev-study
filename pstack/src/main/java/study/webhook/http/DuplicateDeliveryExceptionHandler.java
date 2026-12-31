package study.webhook.http;

import io.micronaut.http.HttpRequest;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.annotation.Produces;
import io.micronaut.http.server.exceptions.ExceptionHandler;
import jakarta.inject.Singleton;
import study.webhook.domain.DuplicateDeliveryException;

@Produces
@Singleton
public class DuplicateDeliveryExceptionHandler
        implements ExceptionHandler<DuplicateDeliveryException, HttpResponse<ApiError>> {

    @Override
    public HttpResponse<ApiError> handle(HttpRequest request, DuplicateDeliveryException exception) {
        return HttpResponse.status(HttpStatus.CONFLICT)
                .body(new ApiError("conflict", exception.getMessage()));
    }
}
