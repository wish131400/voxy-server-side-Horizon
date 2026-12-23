package dev.xantha.vss.networking.payloads;

import dev.xantha.vss.networking.payloads.TerrainHintS2CPayload.Point;
import dev.xantha.vss.networking.VSSNetworking;
import dev.xantha.vss.networking.client.VSSClientPacketHandlers;
import io.netty.buffer.Unpooled;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Exercise the actual Fabric play codecs, including the legacy ResourceLocation mapping. */
class TerrainPlayCodecTest {
    private static final ResourceLocation DIM = ResourceLocation.parse("minecraft:overworld");
    private static final ResourceLocation BIOME = ResourceLocation.parse("test:valley/cold");

    private static <T extends CustomPacketPayload> T roundTrip(String path,
            StreamCodec<RegistryFriendlyByteBuf, T> codec, T packet) {
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            assertEquals(ResourceLocation.fromNamespaceAndPath("vss", path), packet.type().id());
            codec.encode(buf, packet);
            T result = codec.decode(buf);
            assertSame(packet.type(), result.type());
            assertEquals(0, buf.readableBytes());
            return result;
        } finally {
            buf.release();
        }
    }

    @Test void clientRegistersAllFourPreviewReceivers() {
        dev.xantha.vss.testutil.MinecraftTestBootstrap.initialize();
        try (var sender = mockStatic(VSSNetworking.class);
             var configuration = mockStatic(ClientConfigurationNetworking.class);
             var play = mockStatic(ClientPlayNetworking.class)) {
            VSSClientPacketHandlers.registerFabricReceivers();
            play.verify(() -> ClientPlayNetworking.registerGlobalReceiver(eq(LodAnchorS2CPayload.TYPE), any()));
            play.verify(() -> ClientPlayNetworking.registerGlobalReceiver(eq(TerrainHintS2CPayload.TYPE), any()));
            play.verify(() -> ClientPlayNetworking.registerGlobalReceiver(eq(TerrainBatchS2CPayload.TYPE), any()));
            play.verify(() -> ClientPlayNetworking.registerGlobalReceiver(eq(TerrainRegionS2CPayload.TYPE), any()));
        }
    }

    @Test void requestsAndAnchor() {
        var anchor = new LodAnchorS2CPayload(DIM, -71, 9, Integer.MAX_VALUE);
        assertEquals(anchor, roundTrip("lod_anchor", LodAnchorS2CPayload.STREAM_CODEC, anchor));
        var demand = new TerrainDemandC2SPayload(DIM, -128, 16, 4, Long.MIN_VALUE | 1);
        assertEquals(demand, roundTrip("terrain_demand_v2", TerrainDemandC2SPayload.STREAM_CODEC, demand));
        for (boolean cancel : new boolean[]{false, true}) {
            var request = new TerrainRegionC2SPayload(DIM, 77, -128, 16, 4, 8, cancel);
            assertEquals(request, roundTrip("terrain_region_request_v1", TerrainRegionC2SPayload.STREAM_CODEC, request));
        }
    }

    @Test void previewReplies() throws IOException {
        var point = new Point(0, -32, -25, 1, ResourceLocation.parse("minecraft:stone"), BIOME);
        var hint = roundTrip("terrain_hint_v1", TerrainHintS2CPayload.STREAM_CODEC,
                TerrainHintS2CPayload.pack(DIM, -8, 1, List.of(point)));
        assertEquals(DIM, hint.dimension());
        assertEquals(List.of(point), hint.unpack());
        var sparse = List.of(point, new Point(63, 72, 72, 0, null, BIOME));
        var batch = roundTrip("terrain_batch_v2", TerrainBatchS2CPayload.STREAM_CODEC,
                TerrainBatchS2CPayload.pack(DIM, -128, 16, 4, sparse));
        assertEquals(DIM, batch.dimension());
        assertEquals(sparse, batch.unpack());
        var points = Collections.nCopies(100, point);
        var region = roundTrip("terrain_region_result_v1", TerrainRegionS2CPayload.STREAM_CODEC,
                TerrainRegionS2CPayload.pack(77, points));
        assertEquals(77, region.id());
        assertEquals(points, region.unpack());
    }
}
