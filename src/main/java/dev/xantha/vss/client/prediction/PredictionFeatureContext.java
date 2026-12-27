package dev.xantha.vss.client.prediction;

/** Explicit read-only generator ownership for isolated feature and model worlds. */
public interface PredictionFeatureContext {
    default net.minecraft.world.level.levelgen.RandomState predictionRandomState() {
        var context = predictionContext();
        return context == null ? null : context.randomStateContext();
    }

    default ClientTerrainSampler predictionContext() { return null; }
}
