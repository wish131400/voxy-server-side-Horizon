package dev.xantha.vss.client.prediction;

import net.minecraft.world.level.biome.BiomeSource;

/** A synthetic source that is never serialized. */
abstract class PredictionWaterBiomeSource extends BiomeSource {
    @Override protected com.mojang.serialization.MapCodec<? extends BiomeSource> codec() {
        throw new UnsupportedOperationException();
    }
}
