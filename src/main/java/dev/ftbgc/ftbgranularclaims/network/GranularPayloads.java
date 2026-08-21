package dev.ftbgc.ftbgranularclaims.network;

import dev.ftbgc.ftbgranularclaims.FTBGranularClaims;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * All custom payloads. Values travel as strings (permission id → serialized level) so the wire
 * format is independent of enum ordinals; the server re-validates every id and value on receipt.
 */
public final class GranularPayloads {
    private GranularPayloads() {
    }

    private static void writeStringMap(FriendlyByteBuf buf, Map<String, String> map) {
        buf.writeVarInt(map.size());
        map.forEach((k, v) -> {
            buf.writeUtf(k);
            buf.writeUtf(v);
        });
    }

    private static Map<String, String> readStringMap(FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        Map<String, String> map = new HashMap<>(size);
        for (int i = 0; i < size; i++) {
            map.put(buf.readUtf(), buf.readUtf());
        }
        return map;
    }

    // ------------------------------------------------------------------ C2S

    public record RequestChunkPermissions(ResourceLocation dimension, int chunkX, int chunkZ) implements CustomPacketPayload {
        public static final Type<RequestChunkPermissions> TYPE = new Type<>(FTBGranularClaims.rl("request_chunk_permissions"));
        public static final StreamCodec<FriendlyByteBuf, RequestChunkPermissions> CODEC = StreamCodec.of(
                (buf, msg) -> {
                    buf.writeResourceLocation(msg.dimension);
                    buf.writeVarInt(msg.chunkX);
                    buf.writeVarInt(msg.chunkZ);
                },
                buf -> new RequestChunkPermissions(buf.readResourceLocation(), buf.readVarInt(), buf.readVarInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record UpdateChunkPermissions(ResourceLocation dimension, int chunkX, int chunkZ,
                                         Map<String, String> values) implements CustomPacketPayload {
        public static final Type<UpdateChunkPermissions> TYPE = new Type<>(FTBGranularClaims.rl("update_chunk_permissions"));
        public static final StreamCodec<FriendlyByteBuf, UpdateChunkPermissions> CODEC = StreamCodec.of(
                (buf, msg) -> {
                    buf.writeResourceLocation(msg.dimension);
                    buf.writeVarInt(msg.chunkX);
                    buf.writeVarInt(msg.chunkZ);
                    writeStringMap(buf, msg.values);
                },
                buf -> new UpdateChunkPermissions(buf.readResourceLocation(), buf.readVarInt(), buf.readVarInt(), readStringMap(buf)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record ResetChunkPermissions(ResourceLocation dimension, int chunkX, int chunkZ) implements CustomPacketPayload {
        public static final Type<ResetChunkPermissions> TYPE = new Type<>(FTBGranularClaims.rl("reset_chunk_permissions"));
        public static final StreamCodec<FriendlyByteBuf, ResetChunkPermissions> CODEC = StreamCodec.of(
                (buf, msg) -> {
                    buf.writeResourceLocation(msg.dimension);
                    buf.writeVarInt(msg.chunkX);
                    buf.writeVarInt(msg.chunkZ);
                },
                buf -> new ResetChunkPermissions(buf.readResourceLocation(), buf.readVarInt(), buf.readVarInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record UpdatePlayerOverrides(ResourceLocation dimension, int chunkX, int chunkZ, UUID target,
                                        Map<String, String> values) implements CustomPacketPayload {
        public static final Type<UpdatePlayerOverrides> TYPE = new Type<>(FTBGranularClaims.rl("update_player_overrides"));
        public static final StreamCodec<FriendlyByteBuf, UpdatePlayerOverrides> CODEC = StreamCodec.of(
                (buf, msg) -> {
                    buf.writeResourceLocation(msg.dimension);
                    buf.writeVarInt(msg.chunkX);
                    buf.writeVarInt(msg.chunkZ);
                    buf.writeUUID(msg.target);
                    writeStringMap(buf, msg.values);
                },
                buf -> new UpdatePlayerOverrides(buf.readResourceLocation(), buf.readVarInt(), buf.readVarInt(),
                        buf.readUUID(), readStringMap(buf)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record AddPlayerOverride(ResourceLocation dimension, int chunkX, int chunkZ,
                                    String playerName) implements CustomPacketPayload {
        public static final Type<AddPlayerOverride> TYPE = new Type<>(FTBGranularClaims.rl("add_player_override"));
        public static final StreamCodec<FriendlyByteBuf, AddPlayerOverride> CODEC = StreamCodec.of(
                (buf, msg) -> {
                    buf.writeResourceLocation(msg.dimension);
                    buf.writeVarInt(msg.chunkX);
                    buf.writeVarInt(msg.chunkZ);
                    buf.writeUtf(msg.playerName, 16);
                },
                buf -> new AddPlayerOverride(buf.readResourceLocation(), buf.readVarInt(), buf.readVarInt(), buf.readUtf(16)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record RemovePlayerOverride(ResourceLocation dimension, int chunkX, int chunkZ,
                                       UUID target) implements CustomPacketPayload {
        public static final Type<RemovePlayerOverride> TYPE = new Type<>(FTBGranularClaims.rl("remove_player_override"));
        public static final StreamCodec<FriendlyByteBuf, RemovePlayerOverride> CODEC = StreamCodec.of(
                (buf, msg) -> {
                    buf.writeResourceLocation(msg.dimension);
                    buf.writeVarInt(msg.chunkX);
                    buf.writeVarInt(msg.chunkZ);
                    buf.writeUUID(msg.target);
                },
                buf -> new RemovePlayerOverride(buf.readResourceLocation(), buf.readVarInt(), buf.readVarInt(), buf.readUUID()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // ------------------------------------------------------------------ S2C

    public record PlayerOverrideEntry(UUID uuid, String name, Map<String, String> values) {
        static void write(FriendlyByteBuf buf, PlayerOverrideEntry entry) {
            buf.writeUUID(entry.uuid);
            buf.writeUtf(entry.name);
            writeStringMap(buf, entry.values);
        }

        static PlayerOverrideEntry read(FriendlyByteBuf buf) {
            return new PlayerOverrideEntry(buf.readUUID(), buf.readUtf(), readStringMap(buf));
        }
    }

    /**
     * Full snapshot of one chunk's granular permission state, sent after every request and after
     * every successful mutation so open GUIs always reflect the authoritative server state.
     */
    public record ChunkPermissionsData(ResourceLocation dimension, int chunkX, int chunkZ, String teamName,
                                       boolean editable, Map<String, String> teamDefaults,
                                       Map<String, String> chunkOverrides,
                                       List<PlayerOverrideEntry> playerOverrides) implements CustomPacketPayload {
        public static final Type<ChunkPermissionsData> TYPE = new Type<>(FTBGranularClaims.rl("chunk_permissions_data"));
        public static final StreamCodec<FriendlyByteBuf, ChunkPermissionsData> CODEC = StreamCodec.of(
                (buf, msg) -> {
                    buf.writeResourceLocation(msg.dimension);
                    buf.writeVarInt(msg.chunkX);
                    buf.writeVarInt(msg.chunkZ);
                    buf.writeUtf(msg.teamName);
                    buf.writeBoolean(msg.editable);
                    writeStringMap(buf, msg.teamDefaults);
                    writeStringMap(buf, msg.chunkOverrides);
                    buf.writeVarInt(msg.playerOverrides.size());
                    msg.playerOverrides.forEach(entry -> PlayerOverrideEntry.write(buf, entry));
                },
                buf -> {
                    ResourceLocation dimension = buf.readResourceLocation();
                    int x = buf.readVarInt();
                    int z = buf.readVarInt();
                    String teamName = buf.readUtf();
                    boolean editable = buf.readBoolean();
                    Map<String, String> teamDefaults = readStringMap(buf);
                    Map<String, String> chunkOverrides = readStringMap(buf);
                    int count = buf.readVarInt();
                    List<PlayerOverrideEntry> players = new ArrayList<>(count);
                    for (int i = 0; i < count; i++) {
                        players.add(PlayerOverrideEntry.read(buf));
                    }
                    return new ChunkPermissionsData(dimension, x, z, teamName, editable, teamDefaults, chunkOverrides, players);
                });

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
