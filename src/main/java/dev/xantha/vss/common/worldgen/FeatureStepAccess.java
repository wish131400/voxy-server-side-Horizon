package dev.xantha.vss.common.worldgen;

import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/** Registry and placeholder APIs used while restoring the server's feature numbers. */
final class FeatureStepAccess {
    private FeatureStepAccess() { }
    static Registry<PlacedFeature> placed(RegistryAccess access) { return access.lookupOrThrow(Registries.PLACED_FEATURE); }
    static Registry<Biome> biomes(RegistryAccess access) { return access.lookupOrThrow(Registries.BIOME); }
    static <T> T resolve(Registry<T> registry, String name) { return registry.getValue(Identifier.tryParse(name)); }
    static PlacedFeature noOp() {
        return new PlacedFeature(Holder.direct(new ConfiguredFeature<>(Feature.NO_OP, FeatureConfiguration.NONE)), List.of());
    }
}
