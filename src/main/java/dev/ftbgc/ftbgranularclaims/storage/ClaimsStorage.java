package dev.ftbgc.ftbgranularclaims.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import dev.ftbgc.ftbgranularclaims.FTBGranularClaims;
import dev.ftbgc.ftbgranularclaims.api.AccessLevel;
import dev.ftbgc.ftbgranularclaims.api.OverrideValue;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative persistence: one JSON file per team under
 * {@code <world>/ftb_granular_claims/<team-uuid>.json}, loaded lazily, written atomically
 * (tmp + move) on every mutation and flushed on server stop. Format carries a {@code dataVersion}
 * for future migrations. FTB Chunks remains the single source of truth for claims themselves -
 * these files only hold the additional permission layers.
 */
public final class ClaimsStorage {
    public static final int DATA_VERSION = 1;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    @Nullable
    private static ClaimsStorage instance;

    private final Path directory;
    private final Map<UUID, TeamClaimData> teams = new ConcurrentHashMap<>();

    private ClaimsStorage(Path directory) {
        this.directory = directory;
    }

    public static void init(MinecraftServer server) {
        Path dir = server.getWorldPath(LevelResource.ROOT).resolve("ftb_granular_claims");
        instance = new ClaimsStorage(dir);
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            FTBGranularClaims.LOGGER.error("Could not create storage directory {}", dir, e);
        }
    }

    public static void shutdown() {
        ClaimsStorage current = instance;
        if (current != null) {
            current.teams.keySet().forEach(current::save);
            instance = null;
        }
    }

    public static ClaimsStorage get() {
        ClaimsStorage current = instance;
        if (current == null) {
            throw new IllegalStateException("ClaimsStorage accessed before server start");
        }
        return current;
    }

    public TeamClaimData team(UUID teamId) {
        return teams.computeIfAbsent(teamId, this::load);
    }

    public void markDirtyAndSave(UUID teamId) {
        save(teamId);
    }

    private Path fileFor(UUID teamId) {
        return directory.resolve(teamId.toString() + ".json");
    }

    private TeamClaimData load(UUID teamId) {
        TeamClaimData data = new TeamClaimData(teamId);
        Path file = fileFor(teamId);
        if (!Files.exists(file)) {
            return data;
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonObject root = GSON.fromJson(reader, JsonObject.class);
            int version = root.has("dataVersion") ? root.get("dataVersion").getAsInt() : 1;
            if (version > DATA_VERSION) {
                FTBGranularClaims.LOGGER.warn("Team data {} has newer dataVersion {} than supported {}; loading best-effort",
                        teamId, version, DATA_VERSION);
            }
            // dataVersion migrations hook: currently only version 1 exists
            JsonObject chunks = root.has("chunks") ? root.getAsJsonObject("chunks") : new JsonObject();
            for (var dimEntry : chunks.entrySet()) {
                for (var chunkEntry : dimEntry.getValue().getAsJsonObject().entrySet()) {
                    String[] xz = chunkEntry.getKey().split(",");
                    int x = Integer.parseInt(xz[0].trim());
                    int z = Integer.parseInt(xz[1].trim());
                    ChunkPermissionData chunkData = new ChunkPermissionData();
                    JsonObject chunkJson = chunkEntry.getValue().getAsJsonObject();
                    if (chunkJson.has("overrides")) {
                        for (var permEntry : chunkJson.getAsJsonObject("overrides").entrySet()) {
                            var permission = dev.ftbgc.ftbgranularclaims.permission.PermissionRegistry.byId(permEntry.getKey());
                            AccessLevel level = AccessLevel.byName(permEntry.getValue().getAsString());
                            if (permission != null && level != null) {
                                chunkData.setOverride(permission, level);
                            }
                        }
                    }
                    if (chunkJson.has("players")) {
                        for (var playerEntry : chunkJson.getAsJsonObject("players").entrySet()) {
                            UUID playerId = UUID.fromString(playerEntry.getKey());
                            for (var permEntry : playerEntry.getValue().getAsJsonObject().entrySet()) {
                                var permission = dev.ftbgc.ftbgranularclaims.permission.PermissionRegistry.byId(permEntry.getKey());
                                OverrideValue value = OverrideValue.byName(permEntry.getValue().getAsString());
                                if (permission != null && value != null) {
                                    chunkData.setPlayerOverride(playerId, permission, value);
                                }
                            }
                        }
                    }
                    if (!chunkData.isEmpty()) {
                        String dimKey = dimEntry.getKey();
                        data.view().computeIfAbsent(dimKey, k -> new HashMap<>())
                                .put(TeamClaimData.chunkKey(x, z), chunkData);
                    }
                }
            }
        } catch (Exception e) {
            FTBGranularClaims.LOGGER.error("Failed to load team claim data {}", file, e);
        }
        return data;
    }

    private synchronized void save(UUID teamId) {
        TeamClaimData data = teams.get(teamId);
        if (data == null) {
            return;
        }
        Path file = fileFor(teamId);
        try {
            JsonObject root = new JsonObject();
            root.addProperty("dataVersion", DATA_VERSION);
            root.addProperty("team", teamId.toString());
            JsonObject chunks = new JsonObject();
            data.view().forEach((dimKey, chunkMap) -> {
                JsonObject dimJson = new JsonObject();
                chunkMap.forEach((key, chunkData) -> {
                    if (chunkData.isEmptyIgnoringBlankPlayers()) {
                        return; // blank rows stay in memory for the GUI but are never persisted
                    }
                    JsonObject chunkJson = new JsonObject();
                    Map<String, AccessLevel> overrides = chunkData.overridesView();
                    if (!overrides.isEmpty()) {
                        JsonObject overridesJson = new JsonObject();
                        overrides.forEach((perm, level) -> overridesJson.addProperty(perm, level.getSerializedName()));
                        chunkJson.add("overrides", overridesJson);
                    }
                    Map<UUID, Map<String, OverrideValue>> players = chunkData.playerOverridesView();
                    if (!players.isEmpty()) {
                        JsonObject playersJson = new JsonObject();
                        players.forEach((uuid, permMap) -> {
                            if (permMap.isEmpty()) {
                                return;
                            }
                            JsonObject playerJson = new JsonObject();
                            permMap.forEach((perm, value) -> playerJson.addProperty(perm, value.getSerializedName()));
                            playersJson.add(uuid.toString(), playerJson);
                        });
                        if (!playersJson.isEmpty()) {
                            chunkJson.add("players", playersJson);
                        }
                    }
                    dimJson.add(TeamClaimData.chunkX(key) + "," + TeamClaimData.chunkZ(key), chunkJson);
                });
                if (!dimJson.isEmpty()) {
                    chunks.add(dimKey, dimJson);
                }
            });
            if (chunks.isEmpty()) {
                Files.deleteIfExists(file);
                return;
            }
            root.add("chunks", chunks);

            Files.createDirectories(directory);
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(root), StandardCharsets.UTF_8);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            FTBGranularClaims.LOGGER.error("Failed to save team claim data {}", file, e);
        }
    }
}
