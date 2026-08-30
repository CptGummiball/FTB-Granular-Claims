package dev.ftbgc.ftbgranularclaims.mixin;

import dev.ftbgc.ftbgranularclaims.permission.InteractionPhase;
import net.minecraft.server.level.ServerPlayerGameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Secondary phase tracking (see {@link InteractionPhase}): the authoritative push happens one
 * frame up at the packet layer ({@link ServerGamePacketListenerImplMixin}); these hooks cover
 * code that calls the game-mode methods directly (bot/automation mods, other packet paths).
 *
 * <p>{@code priority = 900}: Fabric API fires {@code UseBlockCallback}/{@code AttackBlockCallback}
 * from HEAD injections into these same methods. When several mixins inject at HEAD of one method
 * in the same transform session, their callbacks run in <em>application order</em> (all resolve
 * the original first instruction, so each callback is appended after the previously applied
 * ones). The lowered priority makes this mixin apply before Fabric API's (default 1000)
 * regardless of mod registration order, so the phase push always executes before the events -
 * and with them FTB Chunks' protection check - fire.</p>
 *
 * <p>No stack reset here: during a normal packet flow the packet handler has already pushed the
 * outer phase, which a reset would wipe. Pushes are balanced by the RETURN pops; entries leaked
 * through third-party cancellations are cleared at the packet layer's top-level resets.</p>
 */
@Mixin(value = ServerPlayerGameMode.class, priority = 900)
public abstract class ServerPlayerGameModeMixin {
    @Inject(method = "useItemOn", at = @At("HEAD"))
    private void ftbgc$pushUseBlock(CallbackInfoReturnable<?> cir) {
        InteractionPhase.push(InteractionPhase.Phase.USE_BLOCK);
    }

    @Inject(method = "useItemOn", at = @At("RETURN"))
    private void ftbgc$popUseBlock(CallbackInfoReturnable<?> cir) {
        InteractionPhase.pop();
    }

    @Inject(method = "handleBlockBreakAction", at = @At("HEAD"))
    private void ftbgc$pushBreak(CallbackInfo ci) {
        InteractionPhase.push(InteractionPhase.Phase.BREAK);
    }

    @Inject(method = "handleBlockBreakAction", at = @At("RETURN"))
    private void ftbgc$popBreak(CallbackInfo ci) {
        InteractionPhase.pop();
    }
}
