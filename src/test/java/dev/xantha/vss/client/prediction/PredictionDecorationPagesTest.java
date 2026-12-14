package dev.xantha.vss.client.prediction;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class PredictionDecorationPagesTest {
    @Test void neighboringJobsReuseOnlyMatchingCoordinatesAndGeneration() {
        var pages = new PredictionDecorationPages();
        PredictionDecorationPages.Loader load = (x, z) -> new int[][] {{x, z}};
        var first = pages.get(-4, -8, 0, load);
        assertSame(first, pages.get(-4, -8, 0, load));
        assertNotSame(first, pages.get(-4, -8, 1, load));
        assertArrayEquals(new int[]{252, 120}, pages.get(252, 120, 1, load)[0]);
        assertArrayEquals(new int[]{-4, -8}, pages.get(-4, -8, 1, load)[0]);
    }

    @Test void quartCacheDistinguishesHeightAndDoesNotStoreUnresolvedBiomes() {
        var pages = new PredictionDecorationPages();
        PredictionDecorationQueryTest.bootstrap();
        var biome = PredictionDecorationQueryTest.warm;
        assertNotNull(biome);
        assertNull(pages.biome(-1, -10, -1, (x,y,z) -> null));
        assertSame(biome, pages.biome(-1, -10, -1, (x,y,z) -> biome));
        assertSame(biome, pages.biome(-1, -10, -1, (x,y,z) -> fail()));
        assertNull(pages.biome(-1, 54, -1, (x,y,z) -> null));
        assertNull(pages.biome(15, -10, 15, (x,y,z) -> null));
    }

    @Test void failedLoadsNeverPublishOrPoisonRetries() {
        var pages = new PredictionDecorationPages();
        assertThrows(java.util.concurrent.CancellationException.class, () -> pages.get(8, 4, 0,
                (x, z) -> { throw new java.util.concurrent.CancellationException(); }));
        assertEquals(8, pages.get(8, 4, 0, (x, z) -> new int[][]{{x}})[0][0]);
    }
}
