package dev.xantha.vss.networking.client;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import dev.xantha.vss.common.VSSConstants;
import dev.xantha.vss.networking.VSSNetworking;
import dev.xantha.vss.networking.payloads.*;
import dev.xantha.vss.networking.server.VSSServerNetworking;
import dev.xantha.vss.networking.server.hints.TerrainHintService;
import dev.xantha.vss.networking.server.state.PlayerRequestState;
import dev.xantha.vss.testutil.MinecraftTestBootstrap;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientLoginNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerLoginNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.junit.jupiter.api.Test;

/** Exercise the actual byte-channel callbacks, including the end of Fabric's buffer lifetime. */
class LegacyTerrainNetworkingTest {
    @Test void routesSixChannelsAndRequiresAnAdvertisedRegionReplyChannel() throws Exception {
        MinecraftTestBootstrap.initialize();
        var client = mock(Minecraft.class);
        var server = mock(MinecraftServer.class);
        var player = mock(ServerPlayer.class);
        var tasks = new ArrayDeque<Runnable>();
        doAnswer(call -> tasks.add(call.getArgument(0))).when(server).execute(any(Runnable.class));
        doAnswer(call -> tasks.add(call.getArgument(0))).when(client).execute(any(Runnable.class));
        when(client.isSameThread()).thenReturn(true);
        var inbound = new HashMap<ResourceLocation, ClientPlayNetworking.PlayChannelHandler>();
        var outbound = new HashMap<ResourceLocation, ServerPlayNetworking.PlayChannelHandler>();
        var state = new PlayerRequestState();
        state.setClientCapabilities(VSSConstants.CAPABILITY_PREDICTIVE_WORLDGEN | VSSConstants.CAPABILITY_TERRAIN_HINTS
                | VSSConstants.CAPABILITY_TERRAIN_BATCHES | VSSConstants.CAPABILITY_TERRAIN_REGIONS);
        try (var play = mockStatic(ServerPlayNetworking.class); var clients = mockStatic(ClientPlayNetworking.class);
             var login = mockStatic(ServerLoginNetworking.class); var clientLogin = mockStatic(ClientLoginNetworking.class);
             var sessions = mockStatic(VSSServerNetworking.class); var service = mockStatic(TerrainHintService.class);
             var dispatch = mockStatic(VSSClientNetworking.class); var game = mockStatic(Minecraft.class);
             var loader = mockStatic(FabricLoader.class)) {
            loader.when(FabricLoader::getInstance).thenReturn(mock(FabricLoader.class));
            game.when(Minecraft::getInstance).thenReturn(client);
            sessions.when(() -> VSSServerNetworking.terrainHintSession(player)).thenReturn(state);
            play.when(() -> ServerPlayNetworking.registerGlobalReceiver(any(ResourceLocation.class), any()))
                    .thenAnswer(c -> outbound.put(c.getArgument(0), c.getArgument(1)) == null);
            clients.when(() -> ClientPlayNetworking.registerGlobalReceiver(any(ResourceLocation.class), any()))
                    .thenAnswer(c -> inbound.put(c.getArgument(0), c.getArgument(1)) == null);
            VSSNetworking.register();
            VSSClientPacketHandlers.registerFabricReceivers();
            clients.when(() -> ClientPlayNetworking.send(any(ResourceLocation.class), any(FriendlyByteBuf.class)))
                    .thenAnswer(c -> {
                        FriendlyByteBuf buf = c.getArgument(1);
                        try {
                            outbound.get(c.getArgument(0)).receive(server, player, null, buf, null);
                            assertFalse(buf.isReadable());
                        } finally { buf.release(); }
                        return null;
                    });
            play.when(() -> ServerPlayNetworking.send(eq(player), any(ResourceLocation.class), any(FriendlyByteBuf.class)))
                    .thenAnswer(c -> {
                        FriendlyByteBuf buf = c.getArgument(2);
                        try {
                            inbound.get(c.getArgument(1)).receive(client, null, buf, null);
                            assertFalse(buf.isReadable());
                        } finally { buf.release(); }
                        return null;
                    });
            var dim = new ResourceLocation("minecraft:overworld");
            var demand = new TerrainDemandC2SPayload(dim, -32, 64, 4, Long.MIN_VALUE);
            var region = new TerrainRegionC2SPayload(dim, 42, -32, 64, 8, 8, false);
            VSSNetworking.sendToServer(demand);
            VSSNetworking.sendToServer(region);
            service.verifyNoInteractions();
            tasks.remove().run();
            tasks.remove().run();
            service.verify(() -> TerrainHintService.demand(player, demand));
            service.verifyNoMoreInteractions();
            play.when(() -> ServerPlayNetworking.canSend(player, TerrainRegionS2CPayload.TYPE.id())).thenReturn(true);
            VSSNetworking.sendToServer(region);
            tasks.remove().run();
            service.verify(() -> TerrainHintService.region(player, region));

            var anchor = new LodAnchorS2CPayload(dim, -2, 4, 7);
            var points = List.of(new TerrainHintS2CPayload.Point(0, 61, 64, 1, null, new ResourceLocation("minecraft:plains")));
            VSSNetworking.sendToPlayer(player, anchor);
            VSSNetworking.sendToPlayer(player, TerrainHintS2CPayload.pack(dim, -2, 4, points));
            VSSNetworking.sendToPlayer(player, TerrainBatchS2CPayload.pack(dim, -32, 64, 4, points));
            VSSNetworking.sendToPlayer(player, TerrainRegionS2CPayload.ack(42, true));
            dispatch.verifyNoInteractions();
            assertEquals(4, tasks.size());
            while (!tasks.isEmpty()) tasks.remove().run();
            dispatch.verify(() -> VSSClientNetworking.handleLodAnchor(anchor));
            var hint = org.mockito.ArgumentCaptor.forClass(TerrainHintS2CPayload.class);
            var batch = org.mockito.ArgumentCaptor.forClass(TerrainBatchS2CPayload.class);
            dispatch.verify(() -> VSSClientNetworking.handleTerrainHint(hint.capture()));
            dispatch.verify(() -> VSSClientNetworking.handleTerrainBatch(batch.capture()));
            assertEquals(points, hint.getValue().unpack());
            assertEquals(points, batch.getValue().unpack());
            dispatch.verify(() -> VSSClientNetworking.handleTerrainRegion(argThat(p -> p.id() == 42
                    && p.status() == TerrainRegionS2CPayload.ACCEPTED)));
        }
    }
}
