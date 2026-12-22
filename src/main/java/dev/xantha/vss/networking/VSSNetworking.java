package dev.xantha.vss.networking;

import dev.xantha.vss.common.VSSLogger;
import dev.xantha.vss.networking.payloads.LodAnchorS2CPayload;
import dev.xantha.vss.networking.payloads.TerrainBatchS2CPayload;
import dev.xantha.vss.networking.payloads.TerrainRegionC2SPayload;
import dev.xantha.vss.networking.payloads.TerrainRegionS2CPayload;
import dev.xantha.vss.networking.payloads.TerrainHintS2CPayload;
import dev.xantha.vss.networking.payloads.TerrainDemandC2SPayload;
import dev.xantha.vss.networking.payloads.BandwidthUpdateC2SPayload;
import dev.xantha.vss.networking.payloads.BatchChunkRequestC2SPayload;
import dev.xantha.vss.networking.payloads.BatchResponseS2CPayload;
import dev.xantha.vss.networking.payloads.CancelRequestC2SPayload;
import dev.xantha.vss.networking.payloads.DirtyColumnsS2CPayload;
import dev.xantha.vss.networking.payloads.FarPlayersS2CPayload;
import dev.xantha.vss.networking.payloads.HandshakeC2SPayload;
import dev.xantha.vss.networking.payloads.HandshakeRequestS2CPayload;
import dev.xantha.vss.networking.payloads.RegionPresenceC2SPayload;
import dev.xantha.vss.networking.payloads.ServerIdentityS2CPayload;
import dev.xantha.vss.networking.payloads.SessionConfigS2CPayload;
import dev.xantha.vss.networking.payloads.VoxelColumnS2CPayload;
import dev.xantha.vss.networking.payloads.WorldgenProfileS2CPayload;
import dev.xantha.vss.networking.payloads.WorldgenProfileFragmentS2CPayload;
import dev.xantha.vss.networking.payloads.LostCityHintsC2SPayload;
import dev.xantha.vss.networking.payloads.LostCityHintsS2CPayload;
import dev.xantha.vss.networking.payloads.StructureTemplateRequestC2SPayload;
import dev.xantha.vss.networking.payloads.StructureTemplateFragmentS2CPayload;
import dev.xantha.vss.networking.server.VSSServerNetworking;
import dev.xantha.vss.compat.BandwidthOptimizerCompat;
import io.netty.channel.Channel;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import dev.xantha.vss.platform.ConnectionChannelAccess;
import java.util.function.Consumer;

import dev.xantha.vss.networking.server.ServerIdentityConfigurationTask;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

public final class VSSNetworking {
    private static final String CLIENT_PACKET_HANDLERS_CLASS = "dev.xantha.vss.networking.client.VSSClientPacketHandlers";

    private VSSNetworking() {
    }

    private static Consumer<CustomPacketPayload> clientSender;

    public static void register() {
        PayloadTypeRegistry.configurationS2C().register(ServerIdentityS2CPayload.TYPE, ServerIdentityS2CPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(HandshakeC2SPayload.TYPE, HandshakeC2SPayload.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(HandshakeC2SPayload.TYPE, (payload, context) ->
                VSSServerNetworking.handleHandshake(payload, context.player()));
        PayloadTypeRegistry.playC2S().register(BatchChunkRequestC2SPayload.TYPE, BatchChunkRequestC2SPayload.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(BatchChunkRequestC2SPayload.TYPE, (payload, context) ->
                VSSServerNetworking.handleBatchRequest(payload, context.player()));
        PayloadTypeRegistry.playC2S().register(CancelRequestC2SPayload.TYPE, CancelRequestC2SPayload.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(CancelRequestC2SPayload.TYPE, (payload, context) ->
                VSSServerNetworking.handleCancel(payload, context.player()));
        PayloadTypeRegistry.playC2S().register(BandwidthUpdateC2SPayload.TYPE, BandwidthUpdateC2SPayload.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(BandwidthUpdateC2SPayload.TYPE, (payload, context) ->
                VSSServerNetworking.handleBandwidthUpdate(payload, context.player()));
        PayloadTypeRegistry.playC2S().register(RegionPresenceC2SPayload.TYPE, RegionPresenceC2SPayload.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(RegionPresenceC2SPayload.TYPE, (payload, context) ->
                VSSServerNetworking.handleRegionPresence(payload, context.player()));
        PayloadTypeRegistry.playC2S().register(LostCityHintsC2SPayload.TYPE, LostCityHintsC2SPayload.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(LostCityHintsC2SPayload.TYPE, (payload, context) ->
                VSSServerNetworking.handleLostCityHints(payload, context.player()));
        PayloadTypeRegistry.playC2S().register(StructureTemplateRequestC2SPayload.TYPE, StructureTemplateRequestC2SPayload.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(StructureTemplateRequestC2SPayload.TYPE, (payload, context) ->
                VSSServerNetworking.handleStructureTemplateRequest(payload, context.player()));
        PayloadTypeRegistry.playS2C().register(LodAnchorS2CPayload.TYPE, LodAnchorS2CPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(TerrainBatchS2CPayload.TYPE, TerrainBatchS2CPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(TerrainHintS2CPayload.TYPE, TerrainHintS2CPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(TerrainDemandC2SPayload.TYPE, TerrainDemandC2SPayload.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(TerrainDemandC2SPayload.TYPE, (payload, context) ->
                dev.xantha.vss.networking.server.hints.TerrainHintService.demand(context.player(), payload));
        PayloadTypeRegistry.playS2C().register(SessionConfigS2CPayload.TYPE, SessionConfigS2CPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(BatchResponseS2CPayload.TYPE, BatchResponseS2CPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(DirtyColumnsS2CPayload.TYPE, DirtyColumnsS2CPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(VoxelColumnS2CPayload.TYPE, VoxelColumnS2CPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(FarPlayersS2CPayload.TYPE, FarPlayersS2CPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(HandshakeRequestS2CPayload.TYPE, HandshakeRequestS2CPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(WorldgenProfileS2CPayload.TYPE, WorldgenProfileS2CPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(WorldgenProfileFragmentS2CPayload.TYPE, WorldgenProfileFragmentS2CPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(LostCityHintsS2CPayload.TYPE, LostCityHintsS2CPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(StructureTemplateFragmentS2CPayload.TYPE, StructureTemplateFragmentS2CPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(TerrainRegionC2SPayload.TYPE, TerrainRegionC2SPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(TerrainRegionS2CPayload.TYPE, TerrainRegionS2CPayload.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(TerrainRegionC2SPayload.TYPE, (payload, context) -> {
            if (supportsTerrainRegions(context.player()))
                dev.xantha.vss.networking.server.hints.TerrainHintService.region(context.player(), payload);
        });
        // Configuration packets arrive before play and before Voxy chooses its cache identity.
        ServerConfigurationConnectionEvents.CONFIGURE.register((handler, server) -> {
            if (ServerConfigurationNetworking.canSend(handler, ServerIdentityS2CPayload.TYPE)) {
                ServerIdentityConfigurationTask.send(handler);
            }
        });
    }

    public static void bindClientSender(Consumer<CustomPacketPayload> sender) {
        clientSender = java.util.Objects.requireNonNull(sender);
    }

    public static void sendToServer(CustomPacketPayload payload) {
        Consumer<CustomPacketPayload> sender = clientSender;
        if (sender == null) throw new IllegalStateException("VSS client networking has not initialized");
        sender.accept(payload);
    }

    private static boolean supportsWideTerrainRegions(ServerPlayer player) {
        var state = VSSServerNetworking.terrainHintSession(player);
        return state != null && state.supportsWideTerrainRegions();
    }

    private static boolean supportsTerrainRegions(ServerPlayer player) {
        var state = VSSServerNetworking.terrainHintSession(player);
        return state != null && state.supportsTerrainRegions() && ServerPlayNetworking.canSend(player, TerrainRegionS2CPayload.TYPE);
    }

    public static void sendToPlayer(ServerPlayer player, CustomPacketPayload payload) {
        if (payload instanceof SessionConfigS2CPayload config)
            payload = config.negotiateTerrainRegions(supportsTerrainRegions(player), supportsWideTerrainRegions(player));
        if (trySendToIntegratedHost(player, payload)) {
            return;
        }
        if (payload instanceof WorldgenProfileS2CPayload profile) {
            WorldgenProfileTransfer.send(profile, part -> ServerPlayNetworking.send(player, part));
        } else {
            ServerPlayNetworking.send(player, payload);
        }
    }

    public static boolean canSendQueuedToPlayer(ServerPlayer player) {
        Channel channel = ((ConnectionChannelAccess) ((dev.xantha.vss.platform.ServerConnectionAccess) player.connection).vss$connection()).vss$channel();
        return channel != null && channel.isActive() && channel.isWritable()
                && !BandwidthOptimizerCompat.isWaitingForClient(channel);
    }

    public static void sendQueuedToPlayer(ServerPlayer player, CustomPacketPayload payload, Runnable encoded) {
        try {
            sendToPlayer(player, payload);
            // Connection schedules encoding on this event loop. Release our
            // reservation only after that work, without changing BO's batching.
            ((ConnectionChannelAccess) ((dev.xantha.vss.platform.ServerConnectionAccess) player.connection).vss$connection()).vss$channel().eventLoop().execute(encoded);
        } catch (RuntimeException | Error e) {
            encoded.run();
            throw e;
        }
    }

    private static boolean trySendToIntegratedHost(ServerPlayer player, CustomPacketPayload payload) {
        if (FabricLoader.getInstance().getEnvironmentType() != EnvType.CLIENT) {
            return false;
        }
        Object handled = invokeClientHandler(
                "tryHandleIntegratedHostPayload",
                new Class<?>[] {ServerPlayer.class, CustomPacketPayload.class},
                player,
                payload);
        return Boolean.TRUE.equals(handled);
    }

    private static Object invokeClientHandler(String methodName, Class<?>[] parameterTypes, Object... args) {
        if (FabricLoader.getInstance().getEnvironmentType() != EnvType.CLIENT) {
            return null;
        }
        try {
            Class<?> handlersClass = Class.forName(CLIENT_PACKET_HANDLERS_CLASS);
            Method method = dev.xantha.vss.common.ReflectionAccess.method(handlersClass, methodName, parameterTypes);
            return method.invoke(null, args);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw new IllegalStateException("VSS client packet handler failed: " + methodName, cause);
        } catch (ReflectiveOperationException e) {
            VSSLogger.error("Unable to invoke VSS client packet handler: " + methodName, e);
            return null;
        }
    }
}