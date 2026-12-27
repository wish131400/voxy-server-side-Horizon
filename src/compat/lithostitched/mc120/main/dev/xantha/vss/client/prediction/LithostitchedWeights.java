package dev.xantha.vss.client.prediction;

import java.util.List;
import net.minecraft.util.random.SimpleWeightedRandomList;
import net.minecraft.util.random.WeightedEntry;

/** Earlier selectors store vanilla entries. Direct calls are remapped by Loom. */
final class LithostitchedWeights {
    private LithostitchedWeights() { }

    static List<?> entries(Object weights) throws ReflectiveOperationException {
        if (weights instanceof SimpleWeightedRandomList<?> vanilla) return vanilla.unwrap();
        return (List<?>) weights.getClass().getMethod("unwrap").invoke(weights);
    }

    static int weight(Object entry) throws ReflectiveOperationException {
        if (entry instanceof WeightedEntry.Wrapper<?> vanilla) return vanilla.getWeight().asInt();
        return (int) entry.getClass().getMethod("weight").invoke(entry);
    }

    static Object value(Object entry) throws ReflectiveOperationException {
        if (entry instanceof WeightedEntry.Wrapper<?> vanilla) return vanilla.getData();
        return entry.getClass().getMethod("value").invoke(entry);
    }
}
