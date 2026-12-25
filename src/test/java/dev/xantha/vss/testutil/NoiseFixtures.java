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
    public static HolderLookup.Provider lookup() { return VanillaRegistries.createLookup(); }
    public static RandomState create(HolderLookup.Provider lookup, NoiseGeneratorSettings settings, long seed) {
        return RandomState.create(settings, lookup.lookupOrThrow(Registries.NOISE), seed);
    }
    public static Climate.Sampler climate(RandomState state) { return state.sampler(); }
    public interface Resolver { Holder<Biome> at(int x, int y, int z); }
    public static Resolver resolver(MultiNoiseBiomeSource source, Climate.Sampler climate) {
        return (x, y, z) -> source.getNoiseBiome(x, y, z, climate);
    }
}
