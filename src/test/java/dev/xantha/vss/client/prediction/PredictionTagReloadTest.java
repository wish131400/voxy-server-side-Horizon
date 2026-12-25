package dev.xantha.vss.client.prediction;

import static org.junit.jupiter.api.Assertions.*;
import java.util.HashMap;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.Test;

class PredictionTagReloadTest {
    @Test void onlyChangedContentsRetirePredictedTiles() {
        ClientTerrainSamplerTest.bootstrapMinecraft();
        var before = PredictionTestTags.snapshot();
        var tags = new HashMap<>(before);
        Holder<Block> oak = BuiltInRegistries.BLOCK.wrapAsHolder(Blocks.OAK_LOG);
        Holder<Block> birch = BuiltInRegistries.BLOCK.wrapAsHolder(Blocks.BIRCH_LOG);
        try {
            tags.put(BlockTags.LOGS, List.of(oak, birch));
            PredictionTestTags.bind(tags);
            ClientPredictionState.tagsChanged();
            long generation = PredictionVegetationTraits.generation();
            tags.put(BlockTags.LOGS, List.of(birch, oak));
            PredictionTestTags.bind(tags);
            ClientPredictionState.tagsChanged();
            assertEquals(generation, PredictionVegetationTraits.generation());
            tags.put(BlockTags.LOGS, List.of(oak));
            PredictionTestTags.bind(tags);
            ClientPredictionState.tagsChanged();
            ClientPredictionState.tagsChanged();
            assertEquals(generation + 1, PredictionVegetationTraits.generation());
        } finally {
            PredictionTestTags.bind(before);
            ClientPredictionState.tagsChanged();
        }
    }
}
