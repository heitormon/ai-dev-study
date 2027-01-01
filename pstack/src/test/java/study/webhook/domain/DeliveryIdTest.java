package study.webhook.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DeliveryIdTest {

    @Test
    void parseTrimsWhitespace() {
        assertEquals("abc", DeliveryId.parse("  abc  ").value());
    }

    @Test
    void parseRejectsBlank() {
        assertThrows(IllegalArgumentException.class, () -> DeliveryId.parse("   "));
    }

    @Test
    void parseRejectsMoreThan128Characters() {
        assertThrows(IllegalArgumentException.class, () -> DeliveryId.parse("a".repeat(129)));
    }

    @Test
    void parseAcceptsGithubStyleAndUuidIds() {
        assertEquals("tutorial-1", DeliveryId.parse("tutorial-1").value());
        assertEquals(
                "550e8400-e29b-41d4-a716-446655440000",
                DeliveryId.parse("550e8400-e29b-41d4-a716-446655440000").value());
    }

    @Test
    void parseRejectsParentDirectorySegment() {
        assertThrows(IllegalArgumentException.class, () -> DeliveryId.parse("../escape-probe"));
    }

    @Test
    void parseRejectsNestedPath() {
        assertThrows(IllegalArgumentException.class, () -> DeliveryId.parse("nested/bar"));
    }

    @Test
    void parseRejectsAbsolutePath() {
        assertThrows(IllegalArgumentException.class, () -> DeliveryId.parse("/tmp/escape-abs"));
    }

    @Test
    void parseRejectsBackslash() {
        assertThrows(IllegalArgumentException.class, () -> DeliveryId.parse("nested\\bar"));
    }

    @Test
    void parseRejectsIsoControlCharacter() {
        assertThrows(IllegalArgumentException.class, () -> DeliveryId.parse("abc\u0001def"));
    }
}
