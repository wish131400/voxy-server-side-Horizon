package dev.xantha.vss.client.prediction;

import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.HugeFungusConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.NetherForestVegetationConfig;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/** Read the biome's configured features once, leaving placement to the shared canopy sampler. */
final class PredictionNetherFeatures {
    private PredictionNetherFeatures() {}

    static void accept(PredictionNetherCanopy.Forest forest, PlacedFeature placed) {
        var feature = placed.feature().value();
        if (feature.feature() == Feature.HUGE_FUNGUS && feature.config() instanceof HugeFungusConfiguration f && !f.planted) {
            forest.fungus(PredictionNetherCanopy.layerCount(placed), f.validBaseState, f.stemState, f.hatState, f.decorState);
        } else if (feature.feature() == Feature.NETHER_FOREST_VEGETATION
                && feature.config() instanceof NetherForestVegetationConfig c && PredictionNetherCanopy.layerCount(placed) > 0) {
            forest.cover(c.stateProvider);
        } else if (feature.feature() == Feature.WEEPING_VINES) forest.weeping = true;
        else if (feature.feature() == Feature.TWISTING_VINES) forest.twisting = true;
    }
}
