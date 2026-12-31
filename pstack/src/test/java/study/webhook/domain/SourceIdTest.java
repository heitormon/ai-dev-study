package study.webhook.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SourceIdTest {

    @Test
    void parseAcceptsALowercaseSource() {
        assertEquals("github", SourceId.parse("github").value());
    }

    @Test
    void parseRejectsUppercase() {
        assertThrows(IllegalArgumentException.class, () -> SourceId.parse("GitHub"));
    }

    @Test
    void parseRejectsBlank() {
        assertThrows(IllegalArgumentException.class, () -> SourceId.parse(""));
    }
}
