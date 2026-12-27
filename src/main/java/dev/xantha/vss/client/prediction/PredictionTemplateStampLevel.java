package dev.xantha.vss.client.prediction;

import dev.xantha.vss.client.prediction.feature.FeatureStampLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.block.state.BlockState;

/** A worker's isolated surface, backed by the same biome and noise sources as exact decoration. */
class PredictionTemplateStampLevel extends FeatureStampLevel {
    private final ClientTerrainSampler context;
    private final ChunkAccess[] chunks;

    PredictionTemplateStampLevel(long seed, ClientTerrainSampler context, BlockState ground, boolean chunkBacked) {
        super(seed, context.decorationAccess(), ground);
        chunks = chunkBacked ? new ChunkAccess[16] : null;
        this.context = context;
    }

    /** Disks mark the blocks immediately above their writes. Keep those marks in disposable chunks. */
    @Override protected ChunkAccess stampChunk(int x, int z) {
        if (chunks == null || x < -2 || x > 1 || z < -2 || z > 1) return super.stampChunk(x, z);
        int index = 4 * (z + 2) + x + 2;
        if (chunks[index] == null) chunks[index] = newStampChunk(x, z);
        return chunks[index];
    }

    @Override public ClientTerrainSampler predictionContext() { return context; }
    @Override public Identifier predictionDimension() { return context.profile().dimension(); }
    @Override public Holder<Biome> getBiome(BlockPos pos) {
        return context.noiseBiome(QuartPos.fromBlock(pos.getX()), QuartPos.fromBlock(pos.getY()), QuartPos.fromBlock(pos.getZ()));
    }
}
