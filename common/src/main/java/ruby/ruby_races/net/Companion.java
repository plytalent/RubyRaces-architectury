package ruby.ruby_races.net;

import dev.architectury.networking.NetworkManager;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import ruby.ruby_races.RaceConfig;
import ruby.ruby_races.RubyRaces;
import ruby.ruby_races.compat.Compat;
import ruby.ruby_races.race.PlayerData;
import ruby.ruby_races.race.Key;
import ruby.ruby_races.race.spell.SpellCasting;
import ruby.ruby_races.race.RaceManager;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

/**
 * Optional companion-mod channel (replaces the plugin's unfinished CompanionHandshake* classes).
 *
 *   C2S  ruby_races:hello  byte[]   RBRY handshake, same layout as the plugin:
 *                                   int magic 0x52425259, then length-prefixed UTF-8 strings:
 *                                   version, modId; int featureCount; features...
 *                                   Known features: "quake", "input", "ability", "keys".
 *   C2S  ruby_races:input  byte      key bitmask, sent whenever it changes (needs feature "input"):
 *                                   1 forward, 2 back, 4 left, 8 right, 16 jump, 32 sneak, 64 sprint.
 *                                   Vanilla 1.21.1 does not report these on foot, so this is the only source of WASD/jump.
 *   Companion-required races: a player who joins with such a saved race is held on the default race until
 *   the hello arrives (then the race is restored); if it never arrives within companionGraceTicks they are kicked.
 *   C2S  ruby_races:ability byte      ability key press, slot 1..5 (Z, X, C, V, G; 5 casts the race spell); needs feature "ability".
 *                                   The player's race decides what a slot does (Race.onAbility).
 *   C2S  ruby_races:key    varint+bool  EVERY key the client detects, on its own channel; needs feature "keys".
 *                                   varint = GLFW key code (GLFW_KEY_*), bool = released (true) / pressed (false).
 *                                   Sent on each edge. Delivered to Race.onKeyPress(Key, up). Independent of the
 *                                   ability and input channels, which are unchanged.
 *   S2C  ruby_races:state  bool quake, string raceId   sent after hello and whenever the race changes.
 *
 * A client without the mod never sends hello, and the server keeps working exactly as before.
 */
public final class Companion {
    private static final int MAGIC = 0x52425259; // "RBRY"

    public record Hello(byte[] data) implements CustomPacketPayload {
        public static final Type<Hello> TYPE = new Type<>(Compat.id("hello"));
        public static final StreamCodec<ByteBuf, Hello> CODEC = ByteBufCodecs.BYTE_ARRAY.map(Hello::new, Hello::data);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record Input(byte keys) implements CustomPacketPayload {
        public static final Type<Input> TYPE = new Type<>(Compat.id("input"));
        public static final StreamCodec<ByteBuf, Input> CODEC = ByteBufCodecs.BYTE.map(Input::new, Input::keys);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

        Compat.PlayerInput decode() {
            return new Compat.PlayerInput((keys & 1) != 0, (keys & 2) != 0, (keys & 4) != 0, (keys & 8) != 0,
                    (keys & 16) != 0, (keys & 32) != 0, (keys & 64) != 0);
        }
    }

    /** A Companion ability key press: slot 1..3 (Z, X, C by default). Needs feature "ability". */
    public record Ability(byte slot) implements CustomPacketPayload {
        public static final Type<Ability> TYPE = new Type<>(Compat.id("ability"));
        public static final StreamCodec<ByteBuf, Ability> CODEC = ByteBufCodecs.BYTE.map(Ability::new, Ability::slot);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** One key edge on the key channel: GLFW key code and whether it was released. Needs feature "keys". */
    public record KeyEvent(int code, boolean up) implements CustomPacketPayload {
        public static final Type<KeyEvent> TYPE = new Type<>(Compat.id("key"));
        public static final StreamCodec<ByteBuf, KeyEvent> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, KeyEvent::code, ByteBufCodecs.BOOL, KeyEvent::up, KeyEvent::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    private static final int MAX_KEY_EVENTS_PER_TICK = 40;
    private static final int MAX_KEYS_HELD = 64;

    /** quake = run Quake locally; accel / maxWalk / maxSprint are the air-strafe tuning in blocks per tick. */
    public record State(boolean quake, String raceId, float accel, float maxWalk, float maxSprint) implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(Compat.id("state"));
        public static final StreamCodec<ByteBuf, State> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, State::quake, ByteBufCodecs.STRING_UTF8, State::raceId,
                ByteBufCodecs.FLOAT, State::accel, ByteBufCodecs.FLOAT, State::maxWalk, ByteBufCodecs.FLOAT, State::maxSprint,
                State::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    private Companion() {}

    public static void init() {
        if (!RaceConfig.companionEnabled) return;
        NetworkManager.registerReceiver(NetworkManager.Side.C2S, Hello.TYPE, Hello.CODEC, (hello, ctx) -> {
            if (!(ctx.getPlayer() instanceof ServerPlayer p)) return;
            CompanionInfo info = read(hello.data());
            ctx.queue(() -> {
                PlayerData d = RaceManager.data(p);
                if (d == null || !d.setCompanion(info)) return;
                RubyRaces.LOG.info("{} reported companion {} {} {}", p.getName().getString(), info.modId(), info.version(), info.features());

                if ("KICK".equalsIgnoreCase(RaceConfig.companionAction)) {
                    p.connection.disconnect(Component.literal("RubyRaces: the Companion Mod is not allowed on this server."));
                    return;
                }

                if ("FORCE_RACE".equalsIgnoreCase(RaceConfig.companionAction)) {
                    String fallback = RaceConfig.companionFallbackRace;
                    if (RaceManager.setRace(p, fallback)) {
                        RubyRaces.LOG.info("Forced {} from companion client onto race {}", p.getName().getString(), fallback);
                    } else {
                        RubyRaces.LOG.warn("Could not force {} onto fallback race {}", p.getName().getString(), fallback);
                    }
                    RaceManager.dropPendingCompanionRace(p);
                } else {
                    // ALLOW: a Companion-required race held back at join is restored now.
                    RaceManager.restoreCompanionRace(p);
                }
                sendState(p, d);
            });
        });
        NetworkManager.registerReceiver(NetworkManager.Side.C2S, Input.TYPE, Input.CODEC, (input, ctx) -> {
            if (!(ctx.getPlayer() instanceof ServerPlayer p)) return;
            ctx.queue(() -> {
                PlayerData d = RaceManager.data(p);
                // Only trust input from a client that announced the feature in its hello.
                if (d != null && d.companion() != null && d.companion().hasFeature("input")) d.input = input.decode();
            });
        });
        NetworkManager.registerReceiver(NetworkManager.Side.C2S, Ability.TYPE, Ability.CODEC, (ability, ctx) -> {
            if (!(ctx.getPlayer() instanceof ServerPlayer p)) return;
            int slot = ability.slot();
            ctx.queue(() -> {
                PlayerData d = RaceManager.data(p);
                // Only trust a client that announced the feature in its hello, and ignore spam / dead players.
                if (d == null || d.companion() == null || !d.companion().hasFeature("ability")) return;
                if (slot < 1 || slot > 5 || !p.isAlive()) return;
                if (p.tickCount - d.lastAbilityTick < 4) return;
                if (p.containerMenu != p.inventoryMenu) return; // a GUI is already open
                d.lastAbilityTick = p.tickCount;
                if (slot == 5) { SpellCasting.cast(p, d, null); return; } // slot 5 = the race's spell
                d.race.onAbility(p, d, slot);
            });
        });
        NetworkManager.registerReceiver(NetworkManager.Side.C2S, KeyEvent.TYPE, KeyEvent.CODEC, (event, ctx) -> {
            if (!(ctx.getPlayer() instanceof ServerPlayer p)) return;
            ctx.queue(() -> {
                PlayerData d = RaceManager.data(p);
                if (d == null || d.companion() == null || !d.companion().hasFeature("keys")) return;
                if (event.code() < 0 || event.code() > 1000) return; // GLFW key codes are well below this
                Key key = Key.of(event.code());
                if (event.up()) { fireKey(p, d, key, true); return; } // releases are never filtered, or a key could stay "held"
                if (!p.isAlive()) return;
                if (p.tickCount != d.keyTick) { d.keyTick = p.tickCount; d.keyCount = 0; }
                if (++d.keyCount > MAX_KEY_EVENTS_PER_TICK || d.keysDown.size() >= MAX_KEYS_HELD) return;
                fireKey(p, d, key, false);
            });
        });
        NetworkManager.registerS2CPayloadType(State.TYPE, State.CODEC);
    }


    /**
     * Delivers one key edge to the player's race. A release only goes out if the matching press was delivered
     * (tracked in PlayerData.keysDown), so a race never sees an "up" without a "down".
     */
    public static void fireKey(ServerPlayer p, PlayerData d, Key key, boolean up) {
        if (up) { if (!d.keysDown.remove(key)) return; }
        else d.keysDown.add(key);
        d.race.onKeyPress(p, d, key, up);
    }

    /** Releases everything the player still holds (death, race change, disconnect). */
    public static void releaseAllKeys(ServerPlayer p, PlayerData d) {
        if (d.keysDown.isEmpty()) return;
        for (Key k : new java.util.ArrayList<>(d.keysDown)) fireKey(p, d, k, true);
    }

    /** Add the RBRY marker to the server MOTD. This is the server-advertised handshake trigger. */
    public static void advertiseServer(MinecraftServer server) {
        if (!RaceConfig.companionEnabled) return;
        String marker = RaceConfig.companionServerMarker;
        if (marker == null || marker.isBlank()) return;
        String motd = server.getMotd();
        if (motd == null || !motd.contains(marker)) {
            server.setMotd(marker + " " + (motd == null ? "" : motd));
        }
    }

    /** Tell the companion whether it should run Quake movement locally for this race. */
    public static void sendState(ServerPlayer p, PlayerData d) {
        if (d.companion() == null || !RaceConfig.companionEnabled) return;
        if (!NetworkManager.canPlayerReceive(p, State.TYPE)) return;
        boolean quake = d.race.quakeMovement && d.companion().hasFeature("quake");
        NetworkManager.sendToPlayer(p, new State(quake, d.race.id,
                (float) RaceConfig.quakeAccel, (float) RaceConfig.quakeMaxWalk, (float) RaceConfig.quakeMaxSprint));
    }

    public static boolean clientHandlesQuake(PlayerData d) {
        return d.companion() != null && d.companion().hasFeature("quake");
    }

    // ---- RBRY codec (kept byte-compatible with CompanionHandshakeReader/Writer) -------------------

    public static CompanionInfo read(byte[] data) {
        try {
            ByteBuffer buf = ByteBuffer.wrap(data);
            if (buf.getInt() != MAGIC) return null;
            String version = str(buf);
            String modId = str(buf);
            int n = buf.getInt();
            if (n < 0 || n > 64) return null;
            Set<String> features = new HashSet<>();
            for (int i = 0; i < n; i++) features.add(str(buf));
            return new CompanionInfo(modId, version, features);
        } catch (Exception e) {
            return null;
        }
    }

    public static byte[] write(String version, String modId, Set<String> features) {
        int size = 4 + 4 + version.getBytes(StandardCharsets.UTF_8).length + 4 + modId.getBytes(StandardCharsets.UTF_8).length + 4;
        for (String f : features) size += 4 + f.getBytes(StandardCharsets.UTF_8).length;
        ByteBuffer buf = ByteBuffer.allocate(size);
        buf.putInt(MAGIC);
        put(buf, version);
        put(buf, modId);
        buf.putInt(features.size());
        for (String f : features) put(buf, f);
        return buf.array();
    }

    private static String str(ByteBuffer buf) {
        int len = buf.getInt();
        if (len < 0 || len > 256 || len > buf.remaining()) throw new IllegalArgumentException("bad length");
        byte[] arr = new byte[len];
        buf.get(arr);
        return new String(arr, StandardCharsets.UTF_8);
    }

    private static void put(ByteBuffer buf, String s) {
        byte[] arr = s.getBytes(StandardCharsets.UTF_8);
        buf.putInt(arr.length);
        buf.put(arr);
    }
}
