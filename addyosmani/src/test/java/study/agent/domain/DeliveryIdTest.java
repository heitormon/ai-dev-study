package study.agent.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DeliveryIdTest {

    @Test
    void parseTrimsWhitespace() {
        assertEquals("abc", DeliveryId.parse("  abc  ").value());
    }

    @Test
    void parseRejectsPathTraversalProbe() {
        assertThrows(IllegalArgumentException.class, () -> DeliveryId.parse("../escape-probe"));
    }

    @Test
    void parseRejectsControlCharacter() {
        assertThrows(IllegalArgumentException.class, () -> DeliveryId.parse("bad\nid"));
    }
}
