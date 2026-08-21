package dev.ftbgc.ftbgranularclaims.network;

import com.mojang.authlib.GameProfile;
import dev.ftb.mods.ftbchunks.api.ClaimedChunk;
import dev.ftbgc.ftbgranularclaims.api.AccessLevel;
import dev.ftbgc.ftbgranularclaims.api.ClaimPermission;
import dev.ftbgc.ftbgranularclaims.api.OverrideValue;
import dev.ftbgc.ftbgranularclaims.permission.PermissionRegistry;
import dev.ftbgc.ftbgranularclaims.permission.PermissionService;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Server side of the GUI protocol. Every packet is fully re-validated here: the client only ever
 * expresses wishes; claim ownership, team rank, permission ids and values are all checked
 * server-side before anything is stored. After each successful mutation the fresh authoritative
 * state is pushed back to the requesting player.
 */
public final class GranularServerNetwork {
    private GranularServerNetwork() {
    }

    public static void register() {
        PayloadTypeRegistry.playC2S().register(GranularPayloads.RequestChunkPermissions.TYPE, GranularPayloads.RequestChunkPermissions.CODEC);
        PayloadTypeRegistry.playC2S().register(GranularPayloads.UpdateChunkPermissions.TYPE, GranularPayloads.UpdateChunkPermissions.CODEC);
        PayloadTypeRegistry.playC2S().register(GranularPayloads.ResetChunkPermissions.TYPE, GranularPayloads.ResetChunkPermissions.CODEC);
        PayloadTypeRegistry.playC2S().register(GranularPayloads.UpdatePlayerOverrides.TYPE, GranularPayloads.UpdatePlayerOverrides.CODEC);
        PayloadTypeRegistry.playC2S().register(GranularPayloads.AddPlayerOverride.TYPE, GranularPayloads.AddPlayerOverride.CODEC);
        PayloadTypeRegistry.playC2S().register(GranularPayloads.RemovePlayerOverride.TYPE, GranularPayloads.RemovePlayerOverride.CODEC);
        PayloadTypeRegistry.playS2C().register(GranularPayloads.ChunkPermissionsData.TYPE, GranularPayloads.ChunkPermissionsData.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(GranularPayloads.RequestChunkPermissions.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            ClaimedChunk chunk = validateManageableChunk(player, payload.dimension(), payload.chunkX(), payload.chunkZ());
            if (chunk != null) {
                sendData(player, chunk, payload.dimension(), payload.chunkX(), payload.chunkZ());
            }
        });

        ServerPlayNetworking.registerGlobalReceiver(GranularPayloads.UpdateChunkPermissions.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            ClaimedChunk chunk = validateManageableChunk(player, payload.dimension(), payload.chunkX(), payload.chunkZ());
            if (chunk == null) {
                return;
            }
            Map<ClaimPermission, AccessLevel> parsed = new HashMap<>();
            payload.values().forEach((id, value) -> {
                ClaimPermission permission = PermissionRegistry.byId(id);
                AccessLevel level = AccessLevel.byName(value);
                if (permission != null && level != null) {
                    parsed.put(permission, level);
                }
            });
            PermissionService.setChunkOverrides(chunk, parsed);
            sendData(player, chunk, payload.dimension(), payload.chunkX(), payload.chunkZ());
        });

        ServerPlayNetworking.registerGlobalReceiver(GranularPayloads.ResetChunkPermissions.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            ClaimedChunk chunk = validateManageableChunk(player, payload.dimension(), payload.chunkX(), payload.chunkZ());
            if (chunk == null) {
                return;
            }
            PermissionService.resetChunkOverrides(chunk);
            player.displayClientMessage(Component.translatable("ftbgranularclaims.message.chunk_reset"), false);
            sendData(player, chunk, payload.dimension(), payload.chunkX(), payload.chunkZ());
        });

        ServerPlayNetworking.registerGlobalReceiver(GranularPayloads.UpdatePlayerOverrides.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            ClaimedChunk chunk = validateManageableChunk(player, payload.dimension(), payload.chunkX(), payload.chunkZ());
            if (chunk == null) {
                return;
            }
            Map<ClaimPermission, OverrideValue> parsed = new HashMap<>();
            payload.values().forEach((id, value) -> {
                ClaimPermission permission = PermissionRegistry.byId(id);
                OverrideValue overrideValue = OverrideValue.byName(value);
                if (permission != null && overrideValue != null) {
                    parsed.put(permission, overrideValue);
                }
            });
            PermissionService.setPlayerOverrides(chunk, payload.target(), parsed);
            sendData(player, chunk, payload.dimension(), payload.chunkX(), payload.chunkZ());
        });

        ServerPlayNetworking.registerGlobalReceiver(GranularPayloads.AddPlayerOverride.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            ClaimedChunk chunk = validateManageableChunk(player, payload.dimension(), payload.chunkX(), payload.chunkZ());
            if (chunk == null) {
                return;
            }
            var cache = player.server.getProfileCache();
            GameProfile profile = cache == null ? null : cache.get(payload.playerName()).orElse(null);
            if (profile == null) {
                player.displayClientMessage(Component.translatable("ftbgranularclaims.message.unknown_player",
                        payload.playerName()).withStyle(ChatFormatting.RED), false);
            } else {
                PermissionService.addPlayerOverrideRow(chunk, profile.getId());
            }
            sendData(player, chunk, payload.dimension(), payload.chunkX(), payload.chunkZ());
        });

        ServerPlayNetworking.registerGlobalReceiver(GranularPayloads.RemovePlayerOverride.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            ClaimedChunk chunk = validateManageableChunk(player, payload.dimension(), payload.chunkX(), payload.chunkZ());
            if (chunk == null) {
                return;
            }
            PermissionService.clearPlayerOverrides(chunk, payload.target());
            sendData(player, chunk, payload.dimension(), payload.chunkX(), payload.chunkZ());
        });
    }

    @Nullable
    private static ClaimedChunk validateManageableChunk(ServerPlayer player, ResourceLocation dimension, int chunkX, int chunkZ) {
        ServerLevel level = player.server.getLevel(ResourceKey.create(Registries.DIMENSION, dimension));
        if (level == null) {
            return null;
        }
        ClaimedChunk chunk = PermissionService.claimedChunkAt(level, new BlockPos(chunkX << 4, 0, chunkZ << 4));
        if (chunk == null) {
            player.displayClientMessage(Component.translatable("ftbgranularclaims.message.not_claimed")
                    .withStyle(ChatFormatting.RED), false);
            return null;
        }
        if (!PermissionService.canManageChunk(player, chunk)) {
            player.displayClientMessage(Component.translatable("ftbgranularclaims.message.no_permission")
                    .withStyle(ChatFormatting.RED), false);
            return null;
        }
        return chunk;
    }

    private static void sendData(ServerPlayer player, ClaimedChunk chunk, ResourceLocation dimension, int chunkX, int chunkZ) {
        var team = chunk.getTeamData().getTeam();

        Map<String, String> teamDefaults = new HashMap<>();
        PermissionService.teamDefaultsView(team).forEach((id, level) -> teamDefaults.put(id, level.getSerializedName()));

        Map<String, String> overrides = new HashMap<>();
        PermissionService.chunkOverridesView(chunk).forEach((id, level) -> overrides.put(id, level.getSerializedName()));

        List<GranularPayloads.PlayerOverrideEntry> players = new ArrayList<>();
        var cache = player.server.getProfileCache();
        PermissionService.playerOverridesView(chunk).forEach((uuid, values) -> {
            Map<String, String> serialized = new HashMap<>();
            values.forEach((id, value) -> serialized.put(id, value.getSerializedName()));
            String name = cache == null ? null : cache.get(uuid).map(GameProfile::getName).orElse(null);
            players.add(new GranularPayloads.PlayerOverrideEntry(uuid,
                    name != null ? name : uuid.toString().substring(0, 8), serialized));
        });

        ServerPlayNetworking.send(player, new GranularPayloads.ChunkPermissionsData(dimension, chunkX, chunkZ,
                team.getName().getString(), true, teamDefaults, overrides, players));
    }
}
