package dev.ftbgc.ftbgranularclaims.mixin;

import dev.ftbgc.ftbgranularclaims.api.PermissionContext;
import dev.ftbgc.ftbgranularclaims.api.PermissionDecision;
import dev.ftbgc.ftbgranularclaims.permission.ActionType;
import dev.ftbgc.ftbgranularclaims.permission.InteractionPhase;
import dev.ftbgc.ftbgranularclaims.permission.PermissionResolver;
import dev.ftbgc.ftbgranularclaims.permission.PermissionService;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Two jobs at the packet layer:
 *
 * <p><b>Phase tracking (primary).</b> {@link InteractionPhase} used to be maintained only via
 * HEAD injections in {@code ServerPlayerGameMode.useItemOn} / {@code handleBlockBreakAction}.
 * That is fragile: Fabric API fires {@code UseBlockCallback} / {@code AttackBlockCallback} from
 * HEAD injections into the <em>same</em> methods, and at HEAD the callback of the mixin applied
 * <em>last</em> runs <em>first</em>. Which mixin is applied last depends on mod (and nested-jar)
 * registration order and therefore differs between environments - in large modpacks Fabric's
 * event (and with it FTB Chunks' protection check) can run <em>before</em> the phase was pushed,
 * so the granular engine saw {@code NONE} and stayed neutral for every block action. Pushing the
 * phase here, one frame up in the packet handler that <em>calls</em> those methods, is immune to
 * injection ordering: by the time {@code useItemOn}/{@code handleBlockBreakAction} is entered the
 * phase is already set. The handlers in {@link ServerPlayerGameModeMixin} remain as a secondary
 * layer for code that invokes the game-mode methods directly (bots, automation mods).
 * The RETURN hooks clear the whole stack: these are top-level handlers, so clearing also heals
 * any entry leaked by a third-party callback cancelling the inner method (injected early returns
 * skip other mixins' RETURN pops).</p>
 *
 * <p><b>DROP_ITEM.</b> Cancels the drop-key packet before {@code player.drop(...)} touches the
 * inventory, then resyncs the held slot (the client already predicted the drop). Covers Q and
 * Ctrl+Q.</p>
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerImplMixin {
    @Shadow
    public ServerPlayer player;

    // ------------------------------------------------------------------ USE_BLOCK phase

    // Injected after PacketUtils.ensureRunningOnSameThread has re-scheduled the packet onto the
    // server thread; resetLastActionTime is the first player call on the main-thread path.
    @Inject(method = "handleUseItemOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;resetLastActionTime()V", shift = At.Shift.AFTER))
    private void ftbgc$pushUseBlockPhase(ServerboundUseItemOnPacket packet, CallbackInfo ci) {
        InteractionPhase.resetForTopLevel();
        InteractionPhase.push(InteractionPhase.Phase.USE_BLOCK);
    }

    @Inject(method = "handleUseItemOn", at = @At("RETURN"))
    private void ftbgc$popUseBlockPhase(ServerboundUseItemOnPacket packet, CallbackInfo ci) {
        InteractionPhase.resetForTopLevel();
    }

    // ------------------------------------------------------------------ BREAK phase

    @Inject(method = "handlePlayerAction", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;resetLastActionTime()V", shift = At.Shift.AFTER))
    private void ftbgc$pushBreakPhase(ServerboundPlayerActionPacket packet, CallbackInfo ci) {
        if (ftbgc$isDestroyAction(packet.getAction())) {
            InteractionPhase.resetForTopLevel();
            InteractionPhase.push(InteractionPhase.Phase.BREAK);
        }
    }

    @Inject(method = "handlePlayerAction", at = @At("RETURN"))
    private void ftbgc$popBreakPhase(ServerboundPlayerActionPacket packet, CallbackInfo ci) {
        if (ftbgc$isDestroyAction(packet.getAction())) {
            InteractionPhase.resetForTopLevel();
        }
    }

    private static boolean ftbgc$isDestroyAction(ServerboundPlayerActionPacket.Action action) {
        return action == ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK
                || action == ServerboundPlayerActionPacket.Action.ABORT_DESTROY_BLOCK
                || action == ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK;
    }

    // ------------------------------------------------------------------ DROP_ITEM

    @Inject(method = "handlePlayerAction", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;resetLastActionTime()V", shift = At.Shift.AFTER),
            cancellable = true)
    private void ftbgc$checkDrop(ServerboundPlayerActionPacket packet, CallbackInfo ci) {
        ServerboundPlayerActionPacket.Action action = packet.getAction();
        if (action != ServerboundPlayerActionPacket.Action.DROP_ITEM
                && action != ServerboundPlayerActionPacket.Action.DROP_ALL_ITEMS) {
            return;
        }
        if (player.isSpectator() || player.getMainHandItem().isEmpty()) {
            return;
        }
        PermissionContext ctx = PermissionContext.item(player, (ServerLevel) player.level(),
                player.blockPosition(), ActionType.DROP_ITEM, null, player.getMainHandItem());
        PermissionResolver.Resolution resolution = PermissionService.resolveDirect(ctx);
        if (resolution.decision() == PermissionDecision.DENY) {
            PermissionService.notifyDenied(player, resolution.matched());
            // client already predicted the drop - restore the held stack
            player.connection.send(new ClientboundContainerSetSlotPacket(-2, 0,
                    player.getInventory().selected, player.getMainHandItem()));
            ci.cancel();
        }
    }
}
