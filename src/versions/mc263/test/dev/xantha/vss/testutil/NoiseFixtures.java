package dev.xantha.vss.testutil;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.core.Holder;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;

public final class NoiseFixtures {
    private NoiseFixtures() {}
    public static HolderLookup.Provider lookup() {
        // OCEAN_FLOOR_WG requires the vanilla blocks_motion resource tag in 26.3.
        TerrainPredictionFixtures.bootstrap();
        return VanillaRegistries.createWorldLookup();
    }
    public static RandomState create(HolderLookup.Provider lookup, NoiseGeneratorSettings settings, long seed) {
        return RandomState.create(lookup.lookupOrThrow(Registries.NOISE), seed, settings);
    }
    public static Climate.Sampler climate(RandomState state) { return state.createClimateSampler(
            net.minecraft.world.level.levelgen.densityfunction.SamplerContext.EMPTY_UNCACHED); }
    public interface Resolver { Holder<Biome> at(int x, int y, int z); }
    public static Resolver resolver(MultiNoiseBiomeSource source, Climate.Sampler climate) {
        return source.createResolver(climate)::getNoiseBiome;
    }
}
