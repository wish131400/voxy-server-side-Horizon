package dev.xantha.vss.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class VSSConstantsTest {

    @Test
    void protocolVersionIncludesScopedColumnMetadata() {
        // Current worldgen/template wire format; incompatible peers must not handshake.
        String target = System.getProperty("vss.minecraftTarget", "1.21.11");
        int expectedProtocol = switch (target) {
            case "1.21.11" -> 63;
            case "26.1" -> 64;
            case "26.1.1" -> 65;
            case "26.1.2" -> 66;
            case "26.2" -> 67;
            case "26.3" -> 68;
            case "1.21.1" -> 69;
            case "1.20.1" -> 70;
            default -> throw new AssertionError("Unverified Minecraft target: " + target);
        };
        assertEquals(expectedProtocol, VSSConstants.PROTOCOL_VERSION);
        assertEquals(expectedProtocol - 63 + 6,
                dev.xantha.vss.common.processing.EncodedColumnData.SCHEMA_VERSION);
    }

    @Test
    void columnVersionIsStrictlyMonotonic() {
        long previous = VSSConstants.columnVersion();

        for (int i = 0; i < 1000; i++) {
            long next = VSSConstants.columnVersion();
            assertTrue(next > previous);
            previous = next;
        }
    }
}
