package dev.xantha.vss.client.prediction;

import java.lang.reflect.Modifier;
import java.util.function.Predicate;
import net.minecraft.util.random.WeightedList;
import net.minecraft.util.random.Weighted;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.util.valueproviders.WeightedListInt;

/** Audit the actual count providers once. An opaque child can execute mod callbacks even if its biome is absent. */
final class PredictionWeightedCount {
    private PredictionWeightedCount() { }

    static boolean known(Object provider, Predicate<Class<?>> pristine) throws ReflectiveOperationException {
        if (provider.getClass() != WeightedListInt.class || !pristine.test(WeightedListInt.class)
                || !pristine.test(WeightedList.class) || !pristine.test(Weighted.class)) return false;
        for (var field : WeightedListInt.class.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers()) || field.getType() != WeightedList.class) continue;
            if (!field.trySetAccessible()) return false;
            var weights = (WeightedList<?>) field.get(provider);
            if (weights.getClass() != WeightedList.class || weights.unwrap().isEmpty()) return false;
            for (var entry : weights.unwrap()) {
                if (entry.getClass() != Weighted.class) return false;
                Class<?> type = entry.value().getClass();
                if ((type != ConstantInt.class && type != UniformInt.class) || !pristine.test(type)) return false;
            }
            return true;
        }
        return false;
    }
}
