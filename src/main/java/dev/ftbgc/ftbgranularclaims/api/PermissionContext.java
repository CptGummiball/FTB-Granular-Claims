package dev.ftbgc.ftbgranularclaims.api;

import dev.ftbgc.ftbgranularclaims.permission.ActionType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Immutable context describing one action a player is attempting. This is the single input to the
 * permission engine; GUI, commands, events and the public API all build one of these.
 */
public record PermissionContext(
        ServerPlayer player,
        ServerLevel level,
        BlockPos pos,
        ActionType action,
        @Nullable InteractionHand hand,
        @Nullable ItemStack itemStack,
        @Nullable Entity targetEntity
) {
    public static PermissionContext block(ServerPlayer player, ServerLevel level, BlockPos pos, ActionType action,
                                          @Nullable InteractionHand hand) {
        ItemStack stack = hand != null ? player.getItemInHand(hand) : player.getMainHandItem();
        return new PermissionContext(player, level, pos, action, hand, stack, null);
    }

    public static PermissionContext entity(ServerPlayer player, Entity target, ActionType action,
                                           @Nullable InteractionHand hand) {
        ItemStack stack = hand != null ? player.getItemInHand(hand) : player.getMainHandItem();
        return new PermissionContext(player, (ServerLevel) target.level(), target.blockPosition(), action, hand, stack, target);
    }

    public static PermissionContext item(ServerPlayer player, ServerLevel level, BlockPos pos, ActionType action,
                                         @Nullable InteractionHand hand, ItemStack stack) {
        return new PermissionContext(player, level, pos, action, hand, stack, null);
    }

    public BlockState blockState() {
        return level.getBlockState(pos);
    }
}
