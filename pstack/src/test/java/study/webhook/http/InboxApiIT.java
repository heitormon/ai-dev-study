package study.webhook.http;

import io.micronaut.context.annotation.Property;
import io.micronaut.http.HttpRequest;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.MediaType;
import io.micronaut.http.client.HttpClient;
import io.micronaut.http.client.annotation.Client;
import io.micronaut.http.client.exceptions.HttpClientResponseException;
import io.micronaut.test.extensions.junit5.annotation.MicronautTest;
import io.micronaut.test.support.TestPropertyProvider;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import study.webhook.infrastructure.MongoTestSupport;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@MicronautTest
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@Property(name = "webhook.rate-limit.max-requests", value = "5")
@Property(name = "webhook.rate-limit.window", value = "10s")
class InboxApiIT implements TestPropertyProvider {

    private static final String DATABASE =
            "inbox_it_" + UUID.randomUUID().toString().replace("-", "");

    @Inject
    @Client("/")
    HttpClient client;

    @Override
    public Map<String, String> getProperties() {
        return Map.of("mongodb.uri", MongoTestSupport.uriFor(DATABASE));
    }

    @Test
    void ingestCreatesAnEventThatCanBeReadBack() {
        String source = uniqueSource("create");
        String deliveryId = "deliv-create-1";
        Map<String, Object> payload = Map.of("action", "opened", "n", 1);

        HttpResponse<EventResponse> created = client.toBlocking().exchange(
                ingestRequest(source, deliveryId, payload),
                EventResponse.class
        );

        assertEquals(HttpStatus.CREATED, created.getStatus());
        EventResponse event = created.body();
        assertEquals(source, event.source());
        assertEquals(deliveryId, event.deliveryId());
        assertEquals("opened", event.payload().get("action"));

        EventResponse fetched = client.toBlocking().retrieve(
                HttpRequest.GET("/events/" + event.id()),
                EventResponse.class
        );
        assertEquals(event.id(), fetched.id());
        assertEquals(deliveryId, fetched.deliveryId());
    }

    @Test
    void duplicateDeliveryReturnsTheOriginalEvent() {
        String source = uniqueSource("dup");
        Map<String, Object> payload = Map.of("action", "retry");

        EventResponse first = client.toBlocking().retrieve(
                ingestRequest(source, "same-delivery", payload),
                EventResponse.class
        );
        HttpResponse<EventResponse> second = client.toBlocking().exchange(
                ingestRequest(source, "same-delivery", payload),
                EventResponse.class
        );

        assertEquals(HttpStatus.OK, second.getStatus());
        assertEquals(first.id(), second.body().id());
    }

    @Test
    void concurrentDuplicateInsertReturnsConflictThenRetryReturnsTheOriginal() throws Exception {
        Map<String, Object> payload = Map.of("action", "race");
        HttpResponse<?> conflict = null;
        String source = null;
        String deliveryId = null;

        for (int attempt = 0; attempt < 20 && conflict == null; attempt++) {
            source = uniqueSource("race");
            deliveryId = "same-race-" + attempt;
            List<HttpResponse<?>> responses = postTwiceAtOnce(source, deliveryId, payload);
            for (HttpResponse<?> response : responses) {
                if (response.getStatus() == HttpStatus.CONFLICT) {
                    conflict = response;
                }
            }
        }

        if (conflict == null) {
            throw new AssertionError("concurrent inserts never hit the unique delivery index");
        }
        ApiError body = conflict.getBody(ApiError.class).orElseThrow();
        assertEquals("conflict", body.code());

        HttpResponse<EventResponse> retry = client.toBlocking().exchange(
                ingestRequest(source, deliveryId, payload),
                EventResponse.class
        );
        assertEquals(HttpStatus.OK, retry.getStatus());
        EventResponse stored = client.toBlocking().retrieve(
                HttpRequest.GET("/events?source=" + source),
                io.micronaut.core.type.Argument.listOf(EventResponse.class)
        ).getFirst();
        assertEquals(stored.id(), retry.body().id());
        assertEquals(deliveryId, retry.body().deliveryId());
    }

    @Test
    void listFiltersBySource() {
        String sourceA = uniqueSource("lista");
        String sourceB = uniqueSource("listb");
        client.toBlocking().retrieve(ingestRequest(sourceA, "a1", Map.of("k", "a")), EventResponse.class);
        client.toBlocking().retrieve(ingestRequest(sourceB, "b1", Map.of("k", "b")), EventResponse.class);

        List<EventResponse> onlyA = client.toBlocking().retrieve(
                HttpRequest.GET("/events?source=" + sourceA),
                io.micronaut.core.type.Argument.listOf(EventResponse.class)
        );

        assertEquals(1, onlyA.size());
        assertEquals(sourceA, onlyA.getFirst().source());
        assertNotEquals(sourceB, onlyA.getFirst().source());

        List<EventResponse> all = client.toBlocking().retrieve(
                HttpRequest.GET("/events"),
                io.micronaut.core.type.Argument.listOf(EventResponse.class)
        );
        assertTrue(all.stream().anyMatch(event -> event.source().equals(sourceA)));
        assertTrue(all.stream().anyMatch(event -> event.source().equals(sourceB)));
    }

    @Test
    void invalidSourceIsRejectedAtTheBoundary() {
        HttpClientResponseException error = assertThrows(
                HttpClientResponseException.class,
                () -> client.toBlocking().exchange(
                        ingestRequest("GitHub", "d1", Map.of("ok", true)),
                        EventResponse.class
                )
        );
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        ApiError body = error.getResponse().getBody(ApiError.class).orElseThrow();
        assertEquals("invalid_request", body.code());
    }

    @Test
    void invalidDeliveryIdIsRejectedAtTheBoundary() {
        String source = uniqueSource("baddeliv");
        HttpClientResponseException error = assertThrows(
                HttpClientResponseException.class,
                () -> client.toBlocking().exchange(
                        ingestRequest(source, "../escape-probe", Map.of("ok", true)),
                        EventResponse.class
                )
        );
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        ApiError body = error.getResponse().getBody(ApiError.class).orElseThrow();
        assertEquals("invalid_request", body.code());
    }

    @Test
    void missingEventReturnsNotFound() {
        String missing = UUID.randomUUID().toString();
        HttpClientResponseException error = assertThrows(
                HttpClientResponseException.class,
                () -> client.toBlocking().retrieve(HttpRequest.GET("/events/" + missing), EventResponse.class)
        );
        assertEquals(HttpStatus.NOT_FOUND, error.getStatus());
    }

    @Test
    void malformedEventIdIsRejectedAtTheBoundary() {
        HttpClientResponseException error = assertThrows(
                HttpClientResponseException.class,
                () -> client.toBlocking().retrieve(HttpRequest.GET("/events/not-a-uuid"), EventResponse.class)
        );
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        ApiError body = error.getResponse().getBody(ApiError.class).orElseThrow();
        assertEquals("invalid_request", body.code());
    }

    @Test
    void missingDeliveryIdIsRejectedAtTheBoundary() {
        String source = uniqueSource("nodeliv");
        HttpClientResponseException error = assertThrows(
                HttpClientResponseException.class,
                () -> client.toBlocking().exchange(
                        HttpRequest.POST("/webhooks/" + source, Map.of("ok", true))
                                .contentType(MediaType.APPLICATION_JSON),
                        EventResponse.class
                )
        );
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
    }

    @Test
    void nonObjectJsonBodyIsRejectedAtTheBoundary() {
        String source = uniqueSource("nonobj");
        HttpClientResponseException error = assertThrows(
                HttpClientResponseException.class,
                () -> client.toBlocking().exchange(
                        HttpRequest.POST("/webhooks/" + source, "[]")
                                .contentType(MediaType.APPLICATION_JSON)
                                .header("X-Delivery-Id", "array-body"),
                        EventResponse.class
                )
        );
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
    }

    @Test
    void invalidListSourceIsRejectedAtTheBoundary() {
        HttpClientResponseException error = assertThrows(
                HttpClientResponseException.class,
                () -> client.toBlocking().retrieve(
                        HttpRequest.GET("/events?source=GitHub"),
                        io.micronaut.core.type.Argument.listOf(EventResponse.class)
                )
        );
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        ApiError body = error.getResponse().getBody(ApiError.class).orElseThrow();
        assertEquals("invalid_request", body.code());
    }

    @Test
    void sixthNewDeliveryInTheWindowIsRateLimited() {
        String source = uniqueSource("limit");
        for (int i = 1; i <= 5; i++) {
            HttpResponse<EventResponse> response = client.toBlocking().exchange(
                    ingestRequest(source, "d" + i, Map.of("i", i)),
                    EventResponse.class
            );
            assertEquals(HttpStatus.CREATED, response.getStatus());
        }

        HttpClientResponseException error = assertThrows(
                HttpClientResponseException.class,
                () -> client.toBlocking().exchange(
                        ingestRequest(source, "d6", Map.of("i", 6)),
                        EventResponse.class
                )
        );
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, error.getStatus());
        assertTrue(error.getResponse().getHeaders().contains("Retry-After"));
        ApiError body = error.getResponse().getBody(ApiError.class).orElseThrow();
        assertEquals("rate_limited", body.code());
    }

    @Test
    void duplicateDoesNotConsumeRateLimitQuota() {
        String source = uniqueSource("duplimit");
        client.toBlocking().retrieve(ingestRequest(source, "same", Map.of("n", 1)), EventResponse.class);
        for (int i = 0; i < 5; i++) {
            HttpResponse<EventResponse> duplicate = client.toBlocking().exchange(
                    ingestRequest(source, "same", Map.of("n", 1)),
                    EventResponse.class
            );
            assertEquals(HttpStatus.OK, duplicate.getStatus());
        }
        HttpResponse<EventResponse> nextNew = client.toBlocking().exchange(
                ingestRequest(source, "other", Map.of("n", 2)),
                EventResponse.class
        );
        assertEquals(HttpStatus.CREATED, nextNew.getStatus());
    }

    @Test
    void healthReportsUp() {
        String body = client.toBlocking().retrieve("/health");
        assertTrue(body.contains("UP"));
    }

    private List<HttpResponse<?>> postTwiceAtOnce(
            String source,
            String deliveryId,
            Map<String, Object> payload
    ) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<HttpResponse<?>> post = () -> {
                try {
                    return client.toBlocking().exchange(ingestRequest(source, deliveryId, payload), String.class);
                } catch (HttpClientResponseException error) {
                    return error.getResponse();
                }
            };
            Future<HttpResponse<?>> first = pool.submit(post);
            Future<HttpResponse<?>> second = pool.submit(post);
            List<HttpResponse<?>> responses = new ArrayList<>();
            responses.add(first.get());
            responses.add(second.get());
            return responses;
        } finally {
            pool.shutdownNow();
        }
    }

    private static HttpRequest<Map<String, Object>> ingestRequest(
            String source,
            String deliveryId,
            Map<String, Object> payload
    ) {
        return HttpRequest.POST("/webhooks/" + source, payload)
                .header("X-Delivery-Id", deliveryId);
    }

    private static String uniqueSource(String prefix) {
        return prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
