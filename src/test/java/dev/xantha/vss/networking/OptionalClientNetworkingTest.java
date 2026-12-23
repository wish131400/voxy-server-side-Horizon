package dev.xantha.vss.networking;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.*;
import dev.xantha.vss.networking.payloads.HandshakeRequestS2CPayload;
import dev.xantha.vss.networking.payloads.LodAnchorS2CPayload;
import dev.xantha.vss.networking.payloads.TerrainHintS2CPayload;
import dev.xantha.vss.networking.payloads.TerrainBatchS2CPayload;
import dev.xantha.vss.networking.payloads.TerrainDemandC2SPayload;
import dev.xantha.vss.networking.payloads.TerrainRegionC2SPayload;
import dev.xantha.vss.networking.payloads.TerrainRegionS2CPayload;
import dev.xantha.vss.networking.server.VSSServerNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class OptionalClientNetworkingTest {
    @BeforeAll static void bootstrap() { dev.xantha.vss.testutil.MinecraftTestBootstrap.initialize(); }

    @Test
    void anchorRefreshIsIndependentOfRequestsAndTracksDimension() {
        var state = new dev.xantha.vss.networking.server.state.PlayerRequestState();
        var overworld = net.minecraft.world.level.Level.OVERWORLD;
        assertTrue(state.updateAnchor(overworld, 0, 0, 0));
        assertFalse(state.updateAnchor(overworld, 0, 0, 19));
        assertTrue(state.updateAnchor(overworld, 0, 0, 20));
        assertTrue(state.updateAnchor(overworld, -1, 0, 21));
        assertTrue(state.updateAnchor(net.minecraft.world.level.Level.NETHER, -1, 0, 22));
    }

    @Test void configurationIdentityDoesNotCreateATaskForClientsWithoutVss() {
        try (var registry = mockStatic(PayloadTypeRegistry.class, RETURNS_DEEP_STUBS);
             var play = mockStatic(ServerPlayNetworking.class);
             var configuration = mockStatic(net.fabricmc.fabric.api.networking.v1.ServerConfigurationNetworking.class);
             var identity = mockStatic(dev.xantha.vss.networking.server.ServerIdentityConfigurationTask.class)) {
            VSSNetworking.register();
            verify(FabricPayloadRegistries.playS2C()).register(LodAnchorS2CPayload.TYPE, LodAnchorS2CPayload.STREAM_CODEC);
            verify(FabricPayloadRegistries.playS2C()).register(TerrainHintS2CPayload.TYPE, TerrainHintS2CPayload.STREAM_CODEC);
            verify(FabricPayloadRegistries.playS2C()).register(TerrainBatchS2CPayload.TYPE, TerrainBatchS2CPayload.STREAM_CODEC);
            verify(FabricPayloadRegistries.playC2S()).register(TerrainDemandC2SPayload.TYPE, TerrainDemandC2SPayload.STREAM_CODEC);
            verify(FabricPayloadRegistries.playS2C()).register(TerrainRegionS2CPayload.TYPE, TerrainRegionS2CPayload.STREAM_CODEC);
            verify(FabricPayloadRegistries.playC2S()).register(TerrainRegionC2SPayload.TYPE, TerrainRegionC2SPayload.STREAM_CODEC);
            play.verify(() -> ServerPlayNetworking.registerGlobalReceiver(eq(TerrainDemandC2SPayload.TYPE), any()));
            play.verify(() -> ServerPlayNetworking.registerGlobalReceiver(eq(TerrainRegionC2SPayload.TYPE), any()));
            var listener = mock(net.minecraft.server.network.ServerConfigurationPacketListenerImpl.class);
            var server = mock(net.minecraft.server.MinecraftServer.class);
            var callback = net.fabricmc.fabric.api.networking.v1.ServerConfigurationConnectionEvents.CONFIGURE.invoker();
            callback.onSendConfiguration(listener, server);
            identity.verifyNoInteractions();
            configuration.when(() -> net.fabricmc.fabric.api.networking.v1.ServerConfigurationNetworking.canSend(
                    listener, dev.xantha.vss.networking.payloads.ServerIdentityS2CPayload.TYPE)).thenReturn(true);
            callback.onSendConfiguration(listener, server);
            identity.verify(() -> dev.xantha.vss.networking.server.ServerIdentityConfigurationTask.send(listener));
        }
    }

    @Test void onlyPlayersAdvertisingVssReceiveThePlayHandshake() {
        var player = mock(ServerPlayer.class);
        try (var api = mockStatic(ServerPlayNetworking.class);
             var sending = mockStatic(VSSNetworking.class)) {
            VSSServerNetworking.onPlayerLogin(player);
            sending.verifyNoInteractions();
            api.when(() -> ServerPlayNetworking.canSend(player, HandshakeRequestS2CPayload.TYPE)).thenReturn(true);
            VSSServerNetworking.onPlayerLogin(player);
            sending.verify(() -> VSSNetworking.sendToPlayer(eq(player), any(HandshakeRequestS2CPayload.class)));
        }
    }
}
