package study.inbox.http;

import io.micronaut.context.annotation.Property;
import io.micronaut.http.HttpRequest;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.client.HttpClient;
import io.micronaut.http.client.annotation.Client;
import io.micronaut.http.client.exceptions.HttpClientResponseException;
import io.micronaut.test.extensions.junit5.annotation.MicronautTest;
import io.micronaut.test.support.TestPropertyProvider;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import study.inbox.infrastructure.MongoTestSupport;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
    void firstDeliveryIsStoredAndReadable() {
        String source = uniqueSource("create");
        HttpResponse<EventResponse> created = client.toBlocking().exchange(
                ingest(source, "slice-1", Map.of("action", "opened")),
                EventResponse.class
        );
        assertEquals(HttpStatus.CREATED, created.getStatus());
        EventResponse fetched = client.toBlocking().retrieve(
                HttpRequest.GET("/events/" + created.body().id()),
                EventResponse.class
        );
        assertEquals("slice-1", fetched.deliveryId());
        assertEquals(source, fetched.source());
    }

    @Test
    void retryReturnsTheOriginalStoredEvent() {
        String source = uniqueSource("retry");
        EventResponse first = client.toBlocking().retrieve(
                ingest(source, "same", Map.of("n", 1)),
                EventResponse.class
        );
        HttpResponse<EventResponse> second = client.toBlocking().exchange(
                ingest(source, "same", Map.of("n", 1)),
                EventResponse.class
        );
        assertEquals(HttpStatus.OK, second.getStatus());
        assertEquals(first.id(), second.body().id());
    }

    @Test
    void concurrentFirstInsertReturnsConflictThenRetryReturnsOriginal() throws Exception {
        Map<String, Object> payload = Map.of("action", "race");
        HttpResponse<?> conflict = null;
        String source = null;
        String deliveryId = null;
        for (int attempt = 0; attempt < 20 && conflict == null; attempt++) {
            source = uniqueSource("race");
            deliveryId = "same-race-" + attempt;
            for (HttpResponse<?> response : postTwiceAtOnce(source, deliveryId, payload)) {
                if (response.getStatus() == HttpStatus.CONFLICT) {
                    conflict = response;
                }
            }
        }
        if (conflict == null) {
            throw new AssertionError("concurrent inserts never hit the unique delivery index");
        }
        HttpResponse<EventResponse> retry = client.toBlocking().exchange(
                ingest(source, deliveryId, payload),
                EventResponse.class
        );
        assertEquals(HttpStatus.OK, retry.getStatus());
    }

    @Test
    void listReturnsNewestFirstAndFiltersBySource() throws InterruptedException {
        String sourceA = uniqueSource("lista");
        String sourceB = uniqueSource("listb");
        EventResponse older = client.toBlocking().retrieve(
                ingest(sourceA, "a1", Map.of("k", "a")),
                EventResponse.class
        );
        Thread.sleep(5);
        EventResponse newer = client.toBlocking().retrieve(
                ingest(sourceA, "a2", Map.of("k", "b")),
                EventResponse.class
        );
        client.toBlocking().retrieve(ingest(sourceB, "b1", Map.of("k", "c")), EventResponse.class);

        List<EventResponse> onlyA = client.toBlocking().retrieve(
                HttpRequest.GET("/events?source=" + sourceA),
                io.micronaut.core.type.Argument.listOf(EventResponse.class)
        );
        assertEquals(2, onlyA.size());
        assertEquals(newer.id(), onlyA.getFirst().id());
        assertEquals(older.id(), onlyA.get(1).id());
        assertTrue(onlyA.stream().allMatch(event -> event.source().equals(sourceA)));
    }

    @Test
    void invalidSourceAndDeliveryIdAreRejected() {
        HttpClientResponseException sourceError = assertThrows(
                HttpClientResponseException.class,
                () -> client.toBlocking().exchange(ingest("GitHub", "d1", Map.of("ok", true)), EventResponse.class)
        );
        assertEquals(HttpStatus.BAD_REQUEST, sourceError.getStatus());

        HttpClientResponseException deliveryError = assertThrows(
                HttpClientResponseException.class,
                () -> client.toBlocking().exchange(
                        ingest(uniqueSource("bad"), "../escape-probe", Map.of("ok", true)),
                        EventResponse.class
                )
        );
        assertEquals(HttpStatus.BAD_REQUEST, deliveryError.getStatus());
    }

    @Test
    void missingEventReturnsNotFound() {
        HttpClientResponseException error = assertThrows(
                HttpClientResponseException.class,
                () -> client.toBlocking().retrieve(
                        HttpRequest.GET("/events/" + UUID.randomUUID()),
                        EventResponse.class
                )
        );
        assertEquals(HttpStatus.NOT_FOUND, error.getStatus());
    }

    @Test
    void sixthNewDeliveryIsRateLimitedAndRetryStaysFree() {
        String source = uniqueSource("limit");
        for (int i = 1; i <= 5; i++) {
            HttpResponse<EventResponse> response = client.toBlocking().exchange(
                    ingest(source, "d" + i, Map.of("i", i)),
                    EventResponse.class
            );
            assertEquals(HttpStatus.CREATED, response.getStatus());
        }
        HttpClientResponseException error = assertThrows(
                HttpClientResponseException.class,
                () -> client.toBlocking().exchange(ingest(source, "d6", Map.of("i", 6)), EventResponse.class)
        );
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, error.getStatus());
        assertTrue(error.getResponse().getHeaders().contains("Retry-After"));

        String retrySource = uniqueSource("duplimit");
        client.toBlocking().retrieve(ingest(retrySource, "same", Map.of("n", 1)), EventResponse.class);
        HttpResponse<EventResponse> retry = client.toBlocking().exchange(
                ingest(retrySource, "same", Map.of("n", 1)),
                EventResponse.class
        );
        assertEquals(HttpStatus.OK, retry.getStatus());
        HttpResponse<EventResponse> nextNew = client.toBlocking().exchange(
                ingest(retrySource, "other", Map.of("n", 2)),
                EventResponse.class
        );
        assertEquals(HttpStatus.CREATED, nextNew.getStatus());
    }

    @Test
    void healthReportsUp() {
        String body = client.toBlocking().retrieve("/health");
        assertTrue(body.contains("UP"));
    }

    private List<HttpResponse<?>> postTwiceAtOnce(String source, String deliveryId, Map<String, Object> payload)
            throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<HttpResponse<?>> post = () -> {
                try {
                    return client.toBlocking().exchange(ingest(source, deliveryId, payload), String.class);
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

    private static HttpRequest<Map<String, Object>> ingest(String source, String deliveryId, Map<String, Object> payload) {
        return HttpRequest.POST("/webhooks/" + source, payload).header("X-Delivery-Id", deliveryId);
    }

    private static String uniqueSource(String prefix) {
        return prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
