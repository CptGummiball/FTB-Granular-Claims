package dev.ftbgc.ftbgranularclaims.mixin;

import dev.ftbgc.ftbgranularclaims.api.PermissionContext;
import dev.ftbgc.ftbgranularclaims.api.PermissionDecision;
import dev.ftbgc.ftbgranularclaims.permission.ActionType;
import dev.ftbgc.ftbgranularclaims.permission.PermissionResolver;
import dev.ftbgc.ftbgranularclaims.permission.PermissionService;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * PICKUP_ITEM: FTB Chunks has no pickup protection at all, so this is a pure additional deny
 * layer. Cancelling before any inventory mutation means the item simply stays on the ground -
 * no dupes, no losses.
 */
@Mixin(ItemEntity.class)
public abstract class ItemEntityMixin {
    @Inject(method = "playerTouch", at = @At("HEAD"), cancellable = true)
    private void ftbgc$checkPickup(Player player, CallbackInfo ci) {
        ItemEntity self = (ItemEntity) (Object) this;
        if (self.level().isClientSide() || !(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        PermissionContext ctx = PermissionContext.item(serverPlayer, (ServerLevel) self.level(),
                self.blockPosition(), ActionType.PICKUP_ITEM, null, self.getItem());
        PermissionResolver.Resolution resolution = PermissionService.resolveDirect(ctx);
        if (resolution.decision() == PermissionDecision.DENY) {
            ci.cancel();
        }
    }
}
