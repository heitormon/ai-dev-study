package study.webhook.domain;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EventIdTest {

    @Test
    void generateProducesAUuid() {
        assertDoesNotThrow(() -> UUID.fromString(EventId.generate().value()));
    }

    @Test
    void parseRejectsAValueThatIsNotAUuid() {
        assertThrows(IllegalArgumentException.class, () -> EventId.parse("not-a-uuid"));
    }
}
