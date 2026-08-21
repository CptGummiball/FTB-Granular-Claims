package dev.ftbgc.ftbgranularclaims.target;

import dev.ftbgc.ftbgranularclaims.api.ClaimPermission;
import dev.ftbgc.ftbgranularclaims.config.GroupsConfig;
import dev.ftbgc.ftbgranularclaims.permission.Permissions;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Maps a clicked block to the most specific interaction permission.
 *
 * <p>Order: configured block groups (file order) → stable vanilla class checks → dynamic
 * container/menu heuristics for modded blocks → generic {@code interact_block}. The static part
 * is cached per {@link Block}; the cache is cleared on config/datapack reload.</p>
 */
public final class BlockClassifier {
    private static final Map<Block, Optional<ClaimPermission>> STATIC_CACHE = new ConcurrentHashMap<>();

    private BlockClassifier() {
    }

    public static void invalidate() {
        STATIC_CACHE.clear();
    }

    /**
     * The most specific interaction permission for this block; its {@code chain()} supplies the
     * generic fallbacks.
     */
    public static ClaimPermission classifyInteraction(ServerLevel level, BlockPos pos, BlockState state) {
        Optional<ClaimPermission> cached = STATIC_CACHE.computeIfAbsent(state.getBlock(), b -> Optional.ofNullable(classifyStatic(state)));
        if (cached.isPresent()) {
            return cached.get();
        }

        // Dynamic heuristics for blocks no group covered (mostly modded blocks)
        if (level.getBlockEntity(pos) instanceof Container) {
            return Permissions.OPEN_CONTAINER;
        }
        if (state.getMenuProvider(level, pos) != null) {
            return Permissions.USE_MACHINE;
        }
        return Permissions.INTERACT_BLOCK;
    }

    @Nullable
    private static ClaimPermission classifyStatic(BlockState state) {
        for (GroupsConfig.BlockGroup group : GroupsConfig.blockGroups()) {
            if (group.matches(state)) {
                ClaimPermission permission = group.permission();
                if (permission != null) {
                    return permission;
                }
            }
        }

        Block block = state.getBlock();
        if (block instanceof DoorBlock) {
            return Permissions.USE_DOOR;
        } else if (block instanceof TrapDoorBlock) {
            return Permissions.USE_TRAPDOOR;
        } else if (block instanceof FenceGateBlock) {
            return Permissions.USE_FENCE_GATE;
        } else if (block instanceof ButtonBlock) {
            return Permissions.USE_BUTTON;
        } else if (block instanceof LeverBlock) {
            return Permissions.USE_LEVER;
        } else if (block instanceof BasePressurePlateBlock) {
            return Permissions.USE_PRESSURE_PLATE;
        } else if (block instanceof ChestBlock || block instanceof EnderChestBlock || block instanceof BarrelBlock
                || block instanceof ShulkerBoxBlock || block instanceof HopperBlock || block instanceof DispenserBlock) {
            return Permissions.OPEN_CONTAINER;
        }
        return null;
    }
}
