package ruby.ruby_races.neoforge.client;

import dev.architectury.event.events.client.ClientPlayerEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import ruby.ruby_races.net.Companion;

public final class RubyRacesNeoForgeClient {
    private RubyRacesNeoForgeClient() {}

    public static void init() {
        ClientPlayerEvent.CLIENT_PLAYER_JOIN.register(player -> {
            Minecraft mc = Minecraft.getInstance();
            ServerData server = mc.getCurrentServer();
            if (server != null) {
                //Companion.sendHelloIfAdvertised(server.name, server.motd == null ? "" : server.motd.getString());
            }
        });
    }
}
