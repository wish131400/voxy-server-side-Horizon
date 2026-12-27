package dev.xantha.vss.client.prediction;

import net.minecraft.world.level.biome.BiomeSpecialEffects;

/** Minecraft 1.21.1 requires all four color fields in a test biome. */
final class PredictionTestBiomeEffects {
    static BiomeSpecialEffects empty() {
        return new BiomeSpecialEffects.Builder().fogColor(0).skyColor(0)
                .waterFogColor(0).waterColor(0).build();
    }

    static boolean cold(net.minecraft.world.level.biome.Biome biome, net.minecraft.core.BlockPos water, int seaLevel) {
        return biome.coldEnoughToSnow(water);
    }
}
