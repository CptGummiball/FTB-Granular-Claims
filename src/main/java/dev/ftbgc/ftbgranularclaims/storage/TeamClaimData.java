package dev.ftbgc.ftbgranularclaims.storage;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * All granular permission data owned by one FTB team, keyed by dimension and chunk position.
 * Team defaults are NOT stored here - they live in FTB Teams properties.
 */
public final class TeamClaimData {
    private final UUID teamId;
    private final Map<String, Map<Long, ChunkPermissionData>> dimensions = new HashMap<>();

    public TeamClaimData(UUID teamId) {
        this.teamId = teamId;
    }

    public UUID teamId() {
        return teamId;
    }

    public static long chunkKey(int x, int z) {
        return ((long) x & 0xFFFFFFFFL) | (((long) z & 0xFFFFFFFFL) << 32);
    }

    public static int chunkX(long key) {
        return (int) (key & 0xFFFFFFFFL);
    }

    public static int chunkZ(long key) {
        return (int) ((key >>> 32) & 0xFFFFFFFFL);
    }

    private static String dimKey(ResourceKey<Level> dimension) {
        return dimension.location().toString();
    }

    @Nullable
    public ChunkPermissionData chunk(ResourceKey<Level> dimension, int x, int z) {
        Map<Long, ChunkPermissionData> chunks = dimensions.get(dimKey(dimension));
        return chunks == null ? null : chunks.get(chunkKey(x, z));
    }

    public ChunkPermissionData getOrCreateChunk(ResourceKey<Level> dimension, int x, int z) {
        return dimensions.computeIfAbsent(dimKey(dimension), k -> new HashMap<>())
                .computeIfAbsent(chunkKey(x, z), k -> new ChunkPermissionData());
    }

    public void removeChunk(ResourceKey<Level> dimension, int x, int z) {
        Map<Long, ChunkPermissionData> chunks = dimensions.get(dimKey(dimension));
        if (chunks != null) {
            chunks.remove(chunkKey(x, z));
            if (chunks.isEmpty()) {
                dimensions.remove(dimKey(dimension));
            }
        }
    }

    public Map<String, Map<Long, ChunkPermissionData>> view() {
        return dimensions;
    }
}
