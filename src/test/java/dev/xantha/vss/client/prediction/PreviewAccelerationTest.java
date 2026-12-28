package dev.xantha.vss.client.prediction;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class PreviewAccelerationTest {
    @BeforeAll static void bootstrap() { DensityMemoBenchTest.bootstrap(); }

    @Test void alignedBatchMatchesIndependentChunkContexts() throws Exception {
        var doc = LithostitchedNativeTest.document();
        try (var plain = DensityMemoBenchTest.previewSampler(doc, 42);
             var fast = DensityMemoBenchTest.previewSampler(doc, 42)) {
            var batch = fast.previewBatch();
            assertNotNull(batch);
            for (int i = 0; i < 128; i++) {
                int x = (i - 64) * 32, z = ((i * 17) % 127 - 63) * 64;
                assertEquals(plain.samplePreview(x, z), fast.batchedPreview(x, z, batch), x + "," + z);
            }
            assertNotNull(batch.worker);
            assertNull(ClientTerrainSampler.withSurfaceOverride(fast, (x,z) -> 64).previewBatch());
        }
    }

    @Test void rustCpuDispatchUsesGuidedSearchAndPreservesExactColumns() throws Exception {
        assertTrue(RustTerrainSampler.available());
        var doc = RustBiomeIdentityTest.fixedDocument();
        long world = RustWorldgenBackend.create(42, 0, doc.toString());
        try {
            var points = direct(64 * 8);
            for (int i = 0; i < 64; i++) points.putInt((i-32)*64).putInt((i%13-6)*128);
            var coarse = direct(64 * 40);
            var guided = direct(64 * 40);
            var actual = direct(64 * 40);
            var before = direct(40);
            var after = direct(40);
            assertEquals(1, RustWorldgenBackend.surfacePoints(world, points, before, 1));
            assertEquals(64, RustWorldgenBackend.previewPoints(world, points, coarse, 64));
            assertEquals(64, RustWorldgenBackend.guidedPreviewPoints(world, points, guided, 64));
            assertNotEquals(coarse, guided);
            assertEquals(64, new PredictionSamplingTimers().previewPoints(world, points, actual, 64));
            assertEquals(guided, actual);
            assertEquals(1, RustWorldgenBackend.surfacePoints(world, points, after, 1));
            assertEquals(before, after);
            assertThrows(IllegalArgumentException.class, () ->
                    RustWorldgenBackend.guidedPreviewPoints(world, points, actual, 65));
        } finally { RustWorldgenBackend.close(world); }
    }

    @Test void coarseAndGuidedRowsNeverAlias() {
        var cache = new PredictionPreviewRows();
        var input = direct(8).putInt(-128).putInt(0);
        var out = direct(128 * 40);
        out.putInt(0, 68);
        cache.scatter(input, out, 1, 0, 0, false);
        assertFalse(cache.readOne(input, out, 0, true));
        out.putInt(0, 71);
        cache.scatter(input, out, 1, 0, 0, true);
        assertTrue(cache.readOne(input, out, 0, false));
        assertEquals(68, out.getInt(0));
        assertTrue(cache.readOne(input, out, 0, true));
        assertEquals(71, out.getInt(0));
    }

    private static ByteBuffer direct(int n) {
        return ByteBuffer.allocateDirect(n).order(ByteOrder.LITTLE_ENDIAN);
    }
}
