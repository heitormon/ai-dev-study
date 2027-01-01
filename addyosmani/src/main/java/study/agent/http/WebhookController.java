package study.agent.http;

import io.micronaut.http.HttpResponse;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.MediaType;
import io.micronaut.http.annotation.Body;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Header;
import io.micronaut.http.annotation.Post;
import study.agent.application.IngestWebhook;
import study.agent.domain.DeliveryId;
import study.agent.domain.ReceiveResult;
import study.agent.domain.SourceId;

import java.util.Map;

@Controller("/webhooks")
public class WebhookController {

    private final IngestWebhook ingestWebhook;

    public WebhookController(IngestWebhook ingestWebhook) {
        this.ingestWebhook = ingestWebhook;
    }

    @Post(uri = "/{source}", consumes = MediaType.APPLICATION_JSON, produces = MediaType.APPLICATION_JSON)
    public HttpResponse<?> ingest(
            String source,
            @Header("X-Delivery-Id") String deliveryId,
            @Body Map<String, Object> payload
    ) {
        SourceId sourceId;
        DeliveryId deliveryKey;
        try {
            sourceId = SourceId.parse(source);
            deliveryKey = DeliveryId.parse(deliveryId);
        } catch (IllegalArgumentException e) {
            return HttpResponse.badRequest(new ApiError("invalid_request", e.getMessage()));
        }
        if (payload == null) {
            return HttpResponse.badRequest(new ApiError("invalid_request", "JSON object body is required"));
        }
        ReceiveResult result = ingestWebhook.execute(sourceId, deliveryKey, payload);
        return switch (result) {
            case ReceiveResult.Accepted accepted -> HttpResponse.created(EventResponse.from(accepted.event()));
            case ReceiveResult.Retry retry -> HttpResponse.ok(EventResponse.from(retry.event()));
            case ReceiveResult.RateLimited limited -> HttpResponse.status(HttpStatus.TOO_MANY_REQUESTS)
                    .header("Retry-After", String.valueOf(Math.max(1, limited.retryAfter().toSeconds())))
                    .body(new ApiError(
                            "rate_limited",
                            "source " + limited.source().value() + " exceeded the ingest window"));
        };
    }
}
