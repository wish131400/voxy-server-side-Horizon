package dev.xantha.vss.client.prediction;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.feature.stateproviders.SimpleStateProvider;
import net.minecraft.world.level.levelgen.feature.stateproviders.WeightedStateProvider;

final class PredictionNetherCover {
    private PredictionNetherCover() {}

    static BlockState sample(BlockStateProvider provider, RandomSource random, BlockPos pos) {
        // These two vanilla providers do not read the level. Contextual providers need exact placement.
        if (provider.getClass() != SimpleStateProvider.class && provider.getClass() != WeightedStateProvider.class)
            return net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        return provider.getState(null, random, pos);
    }
}
