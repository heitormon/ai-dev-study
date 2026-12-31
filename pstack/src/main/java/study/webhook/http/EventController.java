package study.webhook.http;

import io.micronaut.core.annotation.Nullable;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.MediaType;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.http.annotation.QueryValue;
import study.webhook.application.FindEvent;
import study.webhook.application.ListEvents;
import study.webhook.domain.EventId;
import study.webhook.domain.SourceId;
import study.webhook.domain.StoredEvent;

import java.util.List;

@Controller("/events")
public class EventController {

    private final FindEvent findEvent;
    private final ListEvents listEvents;

    public EventController(FindEvent findEvent, ListEvents listEvents) {
        this.findEvent = findEvent;
        this.listEvents = listEvents;
    }

    @Get(produces = MediaType.APPLICATION_JSON)
    public HttpResponse<?> list(@Nullable @QueryValue String source) {
        List<StoredEvent> events;
        if (source == null || source.isBlank()) {
            events = listEvents.execute();
        } else {
            try {
                events = listEvents.execute(SourceId.parse(source));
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
        return findEvent.execute(eventId)
                .<HttpResponse<?>>map(event -> HttpResponse.ok(EventResponse.from(event)))
                .orElseGet(() -> HttpResponse.notFound(new ApiError("not_found", "event " + id + " was not found")));
    }
}
