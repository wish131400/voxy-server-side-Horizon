package dev.xantha.vss.client.prediction;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;

final class PredictionNetherCover {
    private PredictionNetherCover() {}

    static BlockState sample(BlockStateProvider provider, RandomSource random, BlockPos pos) {
        return provider.getState(random, pos);
    }
}
