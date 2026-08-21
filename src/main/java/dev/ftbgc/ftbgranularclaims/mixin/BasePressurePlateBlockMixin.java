package dev.ftbgc.ftbgranularclaims.mixin;

import dev.ftbgc.ftbgranularclaims.api.PermissionContext;
import dev.ftbgc.ftbgranularclaims.api.PermissionDecision;
import dev.ftbgc.ftbgranularclaims.permission.ActionType;
import dev.ftbgc.ftbgranularclaims.permission.PermissionService;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * USE_PRESSURE_PLATE: pressure plates are triggered by movement, not clicks, so they need their
 * own hook. Only players are gated (silently); items and mobs keep triggering plates as usual.
 */
@Mixin(BasePressurePlateBlock.class)
public abstract class BasePressurePlateBlockMixin {
    @Inject(method = "entityInside", at = @At("HEAD"), cancellable = true)
    private void ftbgc$checkPlate(BlockState state, Level level, BlockPos pos, Entity entity, CallbackInfo ci) {
        if (level.isClientSide() || !(entity instanceof ServerPlayer player)) {
            return;
        }
        PermissionContext ctx = PermissionContext.block(player, (ServerLevel) level, pos, ActionType.USE_PRESSURE_PLATE, null);
        if (PermissionService.resolveDirect(ctx).decision() == PermissionDecision.DENY) {
            ci.cancel();
        }
    }
}
