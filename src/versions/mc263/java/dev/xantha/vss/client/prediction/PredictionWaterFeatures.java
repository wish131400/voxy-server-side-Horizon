package dev.xantha.vss.client.prediction;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.blockpredicates.BlockPredicate;
import net.minecraft.world.level.levelgen.feature.DiskFeature;
import net.minecraft.world.level.levelgen.feature.SnowAndFreezeFeature;
import net.minecraft.world.level.levelgen.feature.SimpleBlockFeature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/** Version-specific access to the water features used by the shared grid sampler. */
final class PredictionWaterFeatures {
    private PredictionWaterFeatures() {}

    record Disk(DiskFeature config) {
        BlockPredicate target() { return config.target(); }
        IntProvider radius() { return config.radius(); }
        int maxRadius() { return radius().maxInclusive(); }
        int halfHeight() { return config.halfHeight(); }
        BlockState state(WorldGenLevel level, RandomSource random, BlockPos pos) {
            return config.stateProvider().value().getState(level, random, pos);
        }
    }

    static Disk disk(PlacedFeature placed) {
        var feature = placed.feature().value();
        return feature instanceof DiskFeature disk ? new Disk(disk) : null;
    }

    static boolean freezes(PlacedFeature placed) {
        return placed.feature().value() instanceof SnowAndFreezeFeature;
    }

    static boolean laysIce(PlacedFeature feature, java.util.function.Supplier<WorldGenLevel> sea) {
        return feature.getFeatures().anyMatch(part -> part.value() instanceof SimpleBlockFeature block
                && block.toPlace().value().getState(sea.get(), RandomSource.create(0), BlockPos.ZERO).is(Blocks.ICE));
    }
}
