package dev.ftbgc.ftbgranularclaims.mixin;

import dev.ftbgc.ftbgranularclaims.permission.InteractionPhase;
import net.minecraft.server.level.ServerPlayerGameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Phase tracking (see {@link InteractionPhase}): marks real right-click block interaction and the
 * block digging path so the combined Fabric protection check can be disambiguated. These are
 * top-level packet handlers, so the phase stack is defensively reset at their heads.
 */
@Mixin(ServerPlayerGameMode.class)
public abstract class ServerPlayerGameModeMixin {
    @Inject(method = "useItemOn", at = @At("HEAD"))
    private void ftbgc$pushUseBlock(CallbackInfoReturnable<?> cir) {
        InteractionPhase.resetForTopLevel();
        InteractionPhase.push(InteractionPhase.Phase.USE_BLOCK);
    }

    @Inject(method = "useItemOn", at = @At("RETURN"))
    private void ftbgc$popUseBlock(CallbackInfoReturnable<?> cir) {
        InteractionPhase.pop();
    }

    @Inject(method = "handleBlockBreakAction", at = @At("HEAD"))
    private void ftbgc$pushBreak(CallbackInfo ci) {
        InteractionPhase.resetForTopLevel();
        InteractionPhase.push(InteractionPhase.Phase.BREAK);
    }

    @Inject(method = "handleBlockBreakAction", at = @At("RETURN"))
    private void ftbgc$popBreak(CallbackInfo ci) {
        InteractionPhase.pop();
    }
}
