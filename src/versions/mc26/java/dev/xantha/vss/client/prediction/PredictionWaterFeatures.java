package dev.xantha.vss.client.prediction;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.blockpredicates.BlockPredicate;
import net.minecraft.world.level.levelgen.feature.DiskFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.DiskConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.SimpleBlockConfiguration;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/** Version-specific access to the water features used by the shared grid sampler. */
final class PredictionWaterFeatures {
    private PredictionWaterFeatures() {}

    record Disk(DiskConfiguration config) {
        BlockPredicate target() { return config.target(); }
        IntProvider radius() { return config.radius(); }
        int maxRadius() { return radius().maxInclusive(); }
        int halfHeight() { return config.halfHeight(); }
        BlockState state(WorldGenLevel level, RandomSource random, BlockPos pos) {
            return config.stateProvider().getState(level, random, pos);
        }
    }

    static Disk disk(PlacedFeature placed) {
        var feature = placed.feature().value();
        return feature.feature() instanceof DiskFeature && feature.config() instanceof DiskConfiguration disk ? new Disk(disk) : null;
    }

    static boolean freezes(PlacedFeature placed) {
        return placed.feature().value().feature() == Feature.FREEZE_TOP_LAYER;
    }

    static boolean laysIce(PlacedFeature feature, java.util.function.Supplier<WorldGenLevel> sea) {
        return feature.getFeatures().anyMatch(part -> part.value().config() instanceof SimpleBlockConfiguration block
                && block.toPlace().getState(sea.get(), RandomSource.create(0), BlockPos.ZERO).is(Blocks.ICE));
    }
}
