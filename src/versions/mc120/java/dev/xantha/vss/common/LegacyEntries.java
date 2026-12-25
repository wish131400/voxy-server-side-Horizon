package dev.xantha.vss.common;

import java.util.LinkedHashMap;
import java.util.Map;

/** Java 17 equivalent of SequencedMap.pollFirstEntry for ordered hint queues. */
public final class LegacyEntries {
    private LegacyEntries() { }

    public static <K, V> Map.Entry<K, V> pollFirstEntry(LinkedHashMap<K, V> map) {
        var iterator = map.entrySet().iterator();
        if (!iterator.hasNext()) return null;
        var entry = Map.Entry.copyOf(iterator.next());
        iterator.remove();
        return entry;
    }
}
