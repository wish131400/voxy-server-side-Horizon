package dev.xantha.vss.client.prediction;

import net.minecraft.world.level.biome.BiomeSpecialEffects;

/** Version-specific minimum biome effects for offline vegetation fixtures. */
final class PredictionTestBiomeEffects {
    static BiomeSpecialEffects empty() {
        return new BiomeSpecialEffects.Builder().waterColor(0).build();
    }

    static boolean cold(net.minecraft.world.level.biome.Biome biome, net.minecraft.core.BlockPos water, int seaLevel) {
        return biome.coldEnoughToSnow(water, seaLevel);
    }
}
