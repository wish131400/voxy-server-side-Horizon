package dev.xantha.vss.client.prediction;

/** One aligned preview grid, owned by a single sampling task. Neither the
 * mutable rule context nor its height provider enters the per-chunk cache. */
final class PredictionPreviewBatch implements ClientTerrainSampler.TerrainFunction {
    private final ClientTerrainSampler source;
    ClientSurfaceResolver.Worker worker;

    PredictionPreviewBatch(ClientTerrainSampler source) { this.source = source; }

    @Override public int surfaceY(int x, int z) {
        return source.previewSurfaceY(x, z);
    }
}
