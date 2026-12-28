package dev.xantha.vss.client.prediction;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.feature.BlockColumnFeature;
import net.minecraft.world.level.levelgen.feature.HugeFungusFeature;
import net.minecraft.world.level.levelgen.feature.OverlayFeature;
import net.minecraft.world.level.levelgen.feature.SimpleBlockFeature;
import net.minecraft.world.level.levelgen.feature.stateproviders.SimpleStateProvider;
import net.minecraft.world.level.levelgen.placement.CountOnEveryLayerPlacement;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/** Modern forest patches use simple blocks with placement filters, and vines use block columns. */
final class PredictionNetherFeatures {
    private PredictionNetherFeatures() {}

    static void accept(PredictionNetherCanopy.Forest forest, PlacedFeature placed) {
        var feature = placed.feature().value();
        if (feature instanceof HugeFungusFeature f && !f.planted()) {
            forest.fungus(PredictionNetherCanopy.layerCount(placed), f.validBaseState(), f.stemState(), f.hatState(), f.decorState());
        } else if (feature instanceof SimpleBlockFeature block && !placed.placement().isEmpty()
                && placed.placement().getFirst() instanceof CountOnEveryLayerPlacement) {
            // The count and offset modifiers following the layer search scatter a single patch.
            // Cover blocks are restricted to Nether species and checked against the actual nylium.
            forest.cover(block.toPlace().value());
        } else if (feature instanceof BlockColumnFeature column) {
            vines(forest, column);
        } else if (feature instanceof OverlayFeature overlay) {
            for (var child : overlay.features())
                if (child.value().feature().value() instanceof BlockColumnFeature column) vines(forest, column);
        }
    }

    private static void vines(PredictionNetherCanopy.Forest forest, BlockColumnFeature column) {
        if (column.layers().isEmpty() || !(column.layers().getFirst().state().value() instanceof SimpleStateProvider base)) return;
        if (column.direction() == Direction.DOWN && base.state().is(Blocks.WEEPING_VINES_PLANT)) forest.weeping = true;
        if (column.direction() == Direction.UP && base.state().is(Blocks.TWISTING_VINES_PLANT)) forest.twisting = true;
    }
}
