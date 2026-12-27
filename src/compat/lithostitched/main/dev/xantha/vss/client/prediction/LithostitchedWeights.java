package dev.xantha.vss.client.prediction;

import java.util.List;

/** Lithostitched's own weighted entries use unmapped accessors. */
final class LithostitchedWeights {
    private LithostitchedWeights() { }

    static List<?> entries(Object weights) throws ReflectiveOperationException {
        return (List<?>) weights.getClass().getMethod("unwrap").invoke(weights);
    }

    static int weight(Object entry) throws ReflectiveOperationException {
        return (int) entry.getClass().getMethod("weight").invoke(entry);
    }

    static Object value(Object entry) throws ReflectiveOperationException {
        return entry.getClass().getMethod("value").invoke(entry);
    }
}
