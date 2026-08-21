package dev.ftbgc.ftbgranularclaims.mixin;

import dev.ftbgc.ftbgranularclaims.api.PermissionContext;
import dev.ftbgc.ftbgranularclaims.api.PermissionDecision;
import dev.ftbgc.ftbgranularclaims.permission.ActionType;
import dev.ftbgc.ftbgranularclaims.permission.PermissionResolver;
import dev.ftbgc.ftbgranularclaims.permission.PermissionService;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * DROP_ITEM: cancels the drop-key packet before {@code player.drop(...)} touches the inventory,
 * then resyncs the held slot (the client already predicted the drop). Covers Q and Ctrl+Q.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerImplMixin {
    @Shadow
    public ServerPlayer player;

    // Injected after PacketUtils.ensureRunningOnSameThread has re-scheduled the packet onto the
    // server thread; resetLastActionTime is the first call on the main-thread path.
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
