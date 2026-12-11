package ruby.ruby_races.mixin;

import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.ChannelPromise;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ruby.ruby_races.debug.PacketLogger;

/**
 * Installs a Netty duplex tap immediately before Minecraft's packet_handler.
 *
 * This is deliberately a pipeline tap instead of a Mixin on Connection.doSendPacket():
 * the pipeline sees decoded client->server Packet objects and server->client Packet objects
 * regardless of which Connection.send(...) overload / internal send path Minecraft uses.
 */
@Mixin(Connection.class)
public abstract class ConnectionMixin {
    private static final String RUBY_RACES_TAP = "ruby_races_packet_tap";

    /**
     * Once the connection has a ServerGamePacketListenerImpl, install our handler before
     * Minecraft's packet_handler. The first packet that discovers the listener may not be
     * observed, but every subsequent packet is observed in both directions.
     */
    @Inject(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V",
            at = @At("HEAD"), require = 0)
    private void ruby_races$installPacketTap(ChannelHandlerContext ctx, Packet<?> packet, CallbackInfo ci) {
        if (!(((Connection) (Object) this).getPacketListener() instanceof ServerGamePacketListenerImpl listener)) {
            return;
        }

        ChannelPipeline pipeline = ctx.pipeline();
        if (pipeline.get(RUBY_RACES_TAP) != null) {
            return;
        }

        try {
            pipeline.addBefore("packet_handler", RUBY_RACES_TAP, new PacketTapHandler(listener));
        } catch (Throwable ignored) {
            // Never allow a debug tap to break the network connection.
        }
    }

    private static final class PacketTapHandler extends ChannelDuplexHandler {
        // Hold the listener, not the player: respawning and some dimension changes replace listener.player.
        private final ServerGamePacketListenerImpl listener;

        private PacketTapHandler(ServerGamePacketListenerImpl listener) {
            this.listener = listener;
        }

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
            // Netty has already decoded this into a Minecraft Packet by this point.
            if (msg instanceof Packet<?> packet) {
                PacketLogger.onPacket(listener.player, packet);
            }
            super.channelRead(ctx, msg);
        }

        @Override
        public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
            // The handler is before packet_handler, so outbound packets pass through it too.
            if (msg instanceof Packet<?> packet) {
                PacketLogger.onOutboundPacket(listener.player, packet);
            }
            super.write(ctx, msg, promise);
        }
    }
}
