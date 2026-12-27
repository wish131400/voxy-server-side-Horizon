package dev.xantha.vss.client.prediction;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import dev.xantha.vss.testutil.TerrainPredictionFixtures;
import net.minecraft.core.Holder;
import net.minecraft.util.random.SimpleWeightedRandomList;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import org.junit.jupiter.api.Test;

class LithostitchedLegacyWeightsTest {
    @Test void vanillaEntriesUseTheirActualDataAndWeights() throws Exception {
        TerrainPredictionFixtures.bootstrap();
        var a = mock(PlacedFeature.class);
        var b = mock(PlacedFeature.class);
        var weights = SimpleWeightedRandomList.<Holder<PlacedFeature>>builder()
                .add(Holder.direct(a), 3).add(Holder.direct(b), 2).build();
        var branches = LithostitchedWeightedSelector.normalized(weights);
        assertEquals(2, branches.size());
        assertSame(a, branches.get(0).feature());
        assertEquals(.6, branches.get(0).share());
        assertSame(b, branches.get(1).feature());
        assertEquals(.4, branches.get(1).share());
    }
}
