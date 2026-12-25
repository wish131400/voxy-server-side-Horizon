package dev.xantha.vss.networking.client;

import dev.xantha.vss.common.VSSLogger;
import dev.xantha.vss.networking.payloads.TerrainBatchS2CPayload;
import dev.xantha.vss.networking.payloads.TerrainRegionS2CPayload;
import dev.xantha.vss.networking.payloads.TerrainHintS2CPayload;
import dev.xantha.vss.networking.payloads.LodAnchorS2CPayload;
import dev.xantha.vss.networking.payloads.BatchResponseS2CPayload;
import dev.xantha.vss.networking.payloads.DirtyColumnsS2CPayload;
import dev.xantha.vss.networking.payloads.FarPlayersS2CPayload;
import dev.xantha.vss.networking.payloads.HandshakeRequestS2CPayload;
import dev.xantha.vss.networking.payloads.ServerIdentityS2CPayload;
import dev.xantha.vss.networking.payloads.SessionConfigS2CPayload;
import dev.xantha.vss.networking.payloads.VoxelColumnS2CPayload;
import dev.xantha.vss.networking.payloads.WorldgenProfileS2CPayload;
import dev.xantha.vss.networking.payloads.WorldgenProfileFragmentS2CPayload;
import dev.xantha.vss.networking.payloads.LostCityHintsS2CPayload;
import dev.xantha.vss.networking.payloads.StructureTemplateFragmentS2CPayload;
import dev.xantha.vss.networking.payloads.LegacyStreamCodec;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.server.IntegratedServer;
import dev.xantha.vss.networking.payloads.LegacyPayload;
import net.minecraft.server.level.ServerPlayer;

public final class VSSClientPacketHandlers {
    private static final long INTEGRATED_HOST_DELIVERY_DIAGNOSTIC_INTERVAL_NANOS = 5_000_000_000L;
    private static volatile long lastIntegratedHostDeliveryDiagnosticNanos;

    private VSSClientPacketHandlers() {
    }

    public static void registerFabricReceivers() {
        dev.xantha.vss.networking.VSSNetworking.bindClientSender(payload ->
                ClientPlayNetworking.send(payload.type().id(),
                        dev.xantha.vss.networking.VSSNetworking.encode(payload)));
        net.fabricmc.fabric.api.client.networking.v1.ClientLoginNetworking.registerGlobalReceiver(ServerIdentityS2CPayload.TYPE.id(),
                (client, handler, buffer, listenerAdder) -> {
                    handleServerIdentity(ServerIdentityS2CPayload.decode(buffer));
                    return java.util.concurrent.CompletableFuture.completedFuture(net.fabricmc.fabric.api.networking.v1.PacketByteBufs.empty());
                });
        receive(LodAnchorS2CPayload.TYPE, LodAnchorS2CPayload.STREAM_CODEC, VSSClientPacketHandlers::handleLodAnchor);
        receive(TerrainBatchS2CPayload.TYPE, TerrainBatchS2CPayload.STREAM_CODEC, VSSClientPacketHandlers::handleTerrainBatch);
        receive(TerrainHintS2CPayload.TYPE, TerrainHintS2CPayload.STREAM_CODEC, VSSClientPacketHandlers::handleTerrainHint);
        receive(SessionConfigS2CPayload.TYPE, SessionConfigS2CPayload.STREAM_CODEC, VSSClientPacketHandlers::handleSessionConfig);
        receive(BatchResponseS2CPayload.TYPE, BatchResponseS2CPayload.STREAM_CODEC, VSSClientPacketHandlers::handleBatchResponse);
        receive(DirtyColumnsS2CPayload.TYPE, DirtyColumnsS2CPayload.STREAM_CODEC, VSSClientPacketHandlers::handleDirtyColumns);
        receive(VoxelColumnS2CPayload.TYPE, VoxelColumnS2CPayload.STREAM_CODEC, VSSClientPacketHandlers::handleVoxelColumn);
        receive(FarPlayersS2CPayload.TYPE, FarPlayersS2CPayload.STREAM_CODEC, VSSClientPacketHandlers::handleFarPlayers);
        receive(HandshakeRequestS2CPayload.TYPE, HandshakeRequestS2CPayload.STREAM_CODEC, VSSClientPacketHandlers::handleHandshakeRequest);
        receive(WorldgenProfileS2CPayload.TYPE, WorldgenProfileS2CPayload.STREAM_CODEC, VSSClientPacketHandlers::handleWorldgenProfile);
        receive(WorldgenProfileFragmentS2CPayload.TYPE, WorldgenProfileFragmentS2CPayload.STREAM_CODEC, VSSClientPacketHandlers::handleWorldgenFragment);
        receive(LostCityHintsS2CPayload.TYPE, LostCityHintsS2CPayload.STREAM_CODEC, VSSClientPacketHandlers::handleLostCityHints);
        receive(StructureTemplateFragmentS2CPayload.TYPE, StructureTemplateFragmentS2CPayload.STREAM_CODEC, VSSClientPacketHandlers::handleStructureTemplateFragment);
        receive(TerrainRegionS2CPayload.TYPE, TerrainRegionS2CPayload.STREAM_CODEC, VSSClientPacketHandlers::handleTerrainRegion);
    }

    private static <T extends LegacyPayload> void receive(LegacyPayload.Type<T> type,
            LegacyStreamCodec<FriendlyByteBuf, T> codec, Consumer<T> handler) {
        ClientPlayNetworking.registerGlobalReceiver(type.id(), (client, listener, buffer, response) -> {
            // Fabric owns the buffer only for this callback; enqueue the decoded value.
            T payload = codec.decode(buffer);
            client.execute(() -> handler.accept(payload));
        });
    }

    public static boolean tryHandleIntegratedHostPayload(ServerPlayer player, LegacyPayload payload) {
        Minecraft minecraft = Minecraft.getInstance();
        IntegratedServer server = minecraft.getSingleplayerServer();
        if (server == null || server != player.level().getServer()) {
            return false;
        }

        LocalPlayer localPlayer = minecraft.player;
        if (localPlayer == null) {
            return false;
        }

        ServerPlayer integratedPlayer = server.getPlayerList().getPlayer(localPlayer.getUUID());
        if (integratedPlayer == null || integratedPlayer != player) {
            return false;
        }

        logIntegratedHostDelivery(payload);
        runOnClientThread(() -> handleDirectPayload(payload));
        return true;
    }

    public static void handleSessionConfig(SessionConfigS2CPayload payload) {
        runOnClientThread(() -> VSSClientNetworking.handleSessionConfig(payload));
    }

    public static void handleServerIdentity(ServerIdentityS2CPayload payload) {
        ClientConnectionIdentity.acceptServerIdentity(payload);
    }

    public static void handleTerrainRegion(TerrainRegionS2CPayload payload) {
        runOnClientThread(() -> VSSClientNetworking.handleTerrainRegion(payload));
    }

    public static void handleTerrainBatch(TerrainBatchS2CPayload payload) {
        runOnClientThread(() -> VSSClientNetworking.handleTerrainBatch(payload));
    }

    public static void handleTerrainHint(TerrainHintS2CPayload payload) {
        runOnClientThread(() -> VSSClientNetworking.handleTerrainHint(payload));
    }

    public static void handleLodAnchor(LodAnchorS2CPayload payload) {
        runOnClientThread(() -> VSSClientNetworking.handleLodAnchor(payload));
    }

    public static void handleBatchResponse(BatchResponseS2CPayload payload) {
        runOnClientThread(() -> VSSClientNetworking.handleBatchResponse(payload));
    }

    public static void handleDirtyColumns(DirtyColumnsS2CPayload payload) {
        runOnClientThread(() -> VSSClientNetworking.handleDirtyColumns(payload));
    }

    public static void handleVoxelColumn(VoxelColumnS2CPayload payload) {
        runOnClientThread(() -> VSSClientNetworking.handleVoxelColumn(payload));
    }

    public static void handleFarPlayers(FarPlayersS2CPayload payload) {
        runOnClientThread(() -> FarPlayerClientRenderer.handleFarPlayers(payload));
    }

    public static void handleHandshakeRequest(HandshakeRequestS2CPayload payload) {
        runOnClientThread(() -> VSSClientNetworking.handleHandshakeRequest(payload));
    }

    public static void handleWorldgenProfile(WorldgenProfileS2CPayload payload) {
        runOnClientThread(() -> VSSClientNetworking.handleWorldgenProfile(payload));
    }

    public static void handleWorldgenFragment(WorldgenProfileFragmentS2CPayload payload) {
        runOnClientThread(() -> VSSClientNetworking.handleWorldgenFragment(payload));
    }

    public static void handleLostCityHints(LostCityHintsS2CPayload payload) {
        runOnClientThread(() -> dev.xantha.vss.client.prediction.ClientPredictionState.onLostCityHints(payload));
    }

    public static void handleStructureTemplateFragment(StructureTemplateFragmentS2CPayload payload) {
        dev.xantha.vss.client.prediction.PredictionTemplateRepository.receive(payload);
    }

    private static void handleDirectPayload(LegacyPayload payload) {
        if (payload instanceof SessionConfigS2CPayload sessionConfig) {
            VSSClientNetworking.handleSessionConfig(sessionConfig);
        } else if (payload instanceof LodAnchorS2CPayload anchor) {
            VSSClientNetworking.handleLodAnchor(anchor);
        } else if (payload instanceof TerrainBatchS2CPayload batch) {
            VSSClientNetworking.handleTerrainBatch(batch);
        } else if (payload instanceof TerrainHintS2CPayload hint) {
            VSSClientNetworking.handleTerrainHint(hint);
        } else if (payload instanceof BatchResponseS2CPayload batchResponse) {
            VSSClientNetworking.handleBatchResponse(batchResponse);
        } else if (payload instanceof DirtyColumnsS2CPayload dirtyColumns) {
            VSSClientNetworking.handleDirtyColumns(dirtyColumns);
        } else if (payload instanceof VoxelColumnS2CPayload voxelColumn) {
            VSSClientNetworking.handleVoxelColumn(voxelColumn);
        } else if (payload instanceof FarPlayersS2CPayload farPlayers) {
            FarPlayerClientRenderer.handleFarPlayers(farPlayers);
        } else if (payload instanceof HandshakeRequestS2CPayload handshakeRequest) {
            VSSClientNetworking.handleHandshakeRequest(handshakeRequest);
        } else if (payload instanceof WorldgenProfileS2CPayload worldgenProfile) {
            VSSClientNetworking.handleWorldgenProfile(worldgenProfile);
        } else if (payload instanceof WorldgenProfileFragmentS2CPayload fragment) {
            VSSClientNetworking.handleWorldgenFragment(fragment);
        } else if (payload instanceof LostCityHintsS2CPayload hints) {
            dev.xantha.vss.client.prediction.ClientPredictionState.onLostCityHints(hints);
        } else if (payload instanceof StructureTemplateFragmentS2CPayload fragment) {
            handleStructureTemplateFragment(fragment);
        } else if (payload instanceof TerrainRegionS2CPayload region) {
            VSSClientNetworking.handleTerrainRegion(region);
        }
    }

    private static void runOnClientThread(Runnable task) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.isSameThread()) {
            task.run();
        } else {
            minecraft.execute(task);
        }
    }

    private static void logIntegratedHostDelivery(LegacyPayload payload) {
        if (!VSSLogger.isDebugEnabled()) {
            return;
        }
        long now = System.nanoTime();
        if (now - lastIntegratedHostDeliveryDiagnosticNanos < INTEGRATED_HOST_DELIVERY_DIAGNOSTIC_INTERVAL_NANOS) {
            return;
        }
        lastIntegratedHostDeliveryDiagnosticNanos = now;
        VSSLogger.debug("Integrated host direct S2C delivered: " + payload.getClass().getSimpleName());
    }
}
