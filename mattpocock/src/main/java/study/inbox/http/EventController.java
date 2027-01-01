package study.inbox.http;

import io.micronaut.core.annotation.Nullable;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.MediaType;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.http.annotation.QueryValue;
import study.inbox.application.Inbox;
import study.inbox.domain.EventId;
import study.inbox.domain.SourceId;
import study.inbox.domain.StoredEvent;

import java.util.List;

@Controller("/events")
public class EventController {

    private final Inbox inbox;

    public EventController(Inbox inbox) {
        this.inbox = inbox;
    }

    @Get(produces = MediaType.APPLICATION_JSON)
    public HttpResponse<?> list(@Nullable @QueryValue String source) {
        List<StoredEvent> events;
        if (source == null || source.isBlank()) {
            events = inbox.list();
        } else {
            try {
                events = inbox.list(SourceId.parse(source));
            } catch (IllegalArgumentException e) {
                return HttpResponse.badRequest(new ApiError("invalid_request", e.getMessage()));
            }
        }
        return HttpResponse.ok(events.stream().map(EventResponse::from).toList());
    }

    @Get(uri = "/{id}", produces = MediaType.APPLICATION_JSON)
    public HttpResponse<?> get(String id) {
        EventId eventId;
        try {
            eventId = EventId.parse(id);
        } catch (RuntimeException e) {
            return HttpResponse.badRequest(new ApiError("invalid_request", "event id must be a UUID"));
        }
        return inbox.find(eventId)
                .<HttpResponse<?>>map(event -> HttpResponse.ok(EventResponse.from(event)))
                .orElseGet(() -> HttpResponse.notFound(new ApiError("not_found", "event " + id + " was not found")));
    }
}
