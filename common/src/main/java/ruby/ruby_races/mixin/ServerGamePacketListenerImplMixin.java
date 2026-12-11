package ruby.ruby_races.mixin;

import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ruby.ruby_races.RubyRaces;
import ruby.ruby_races.movement.Movement;

/**
 * Taps the vanilla input packet, the same job the plugin's Netty handler (NmsPacketBridge) did, but at the
 * packet handler so there is no pipeline injection. Carries strafe, forward, jump and sneak.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerImplMixin {
    @Shadow public ServerPlayer player;

    @Inject(
            method = "handlePlayerInput(Lnet/minecraft/network/protocol/game/ServerboundPlayerInputPacket;)V",
            at = @At("HEAD")
    )
    private void ruby_races$input(ServerboundPlayerInputPacket packet, CallbackInfo ci) {
        // The handler runs once on the netty thread (then re-queues itself) and once on the server thread.
        RubyRaces.LOG.info("got the vanilla input packet on foot: jump/WASD are available without the companion");
        if (!this.player.server.isSameThread()) return;
        Movement.onVanillaInput(this.player, packet.getXxa(), packet.getZza(), packet.isJumping(), packet.isShiftKeyDown());
    }
}
