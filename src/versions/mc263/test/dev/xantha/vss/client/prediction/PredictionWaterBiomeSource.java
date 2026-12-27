package dev.xantha.vss.client.prediction;

import net.minecraft.world.level.biome.BiomeSource;

/** A synthetic source that is never serialized. */
abstract class PredictionWaterBiomeSource extends BiomeSource {
    @Override protected com.mojang.serialization.MapCodec<? extends BiomeSource> codec() {
        throw new UnsupportedOperationException();
    }

    public abstract net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> getNoiseBiome(
            int x, int y, int z, net.minecraft.world.level.biome.Climate.Sampler climate);

    @Override public net.minecraft.world.level.biome.BiomeResolver createResolver(
            net.minecraft.world.level.biome.Climate.Sampler climate) {
        return (x, y, z) -> getNoiseBiome(x, y, z, climate);
    }
}
