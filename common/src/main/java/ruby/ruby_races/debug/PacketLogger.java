package ruby.ruby_races.debug;

import dev.architectury.platform.Platform;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundPongPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerAbilitiesPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.server.level.ServerPlayer;
import ruby.ruby_races.RubyRaces;

import java.io.BufferedWriter;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

/**
 * Logs the packets a client sends, to answer "does this client really send X?" (the input packet on foot above all).
 * Fed from ConnectionMixin on the netty thread, so everything here is thread-safe. Movement and keep-alive
 * packets are only counted unless "all" was asked for. Files go to <game dir>/ruby_races/packet_logs/.
 *
 * /races packetlog start <player> [all] ... /races packetlog stop <player> prints the summary.
 */
public final class PacketLogger {
    private static final Map<UUID, Session> SESSIONS = new ConcurrentHashMap<>();
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private static final class Session {
        final String name;
        final boolean all;
        final Path file;
        final long startNs = System.nanoTime();
        final Map<String, LongAdder> counts = new ConcurrentHashMap<>();
        final LongAdder inputOnFoot = new LongAdder();
        final LongAdder inputRiding = new LongAdder();
        final LongAdder jumpDown = new LongAdder();
        BufferedWriter out;
        int unflushed = 0;

        Session(String name, boolean all, Path file) { this.name = name; this.all = all; this.file = file; }

        synchronized void line(String text) {
            if (out == null) return;
            try {
                out.write(String.format(Locale.ROOT, "[%8.3fs] %s%n", (System.nanoTime() - startNs) / 1e9, text));
                if (++unflushed >= 20) { out.flush(); unflushed = 0; }
            } catch (IOException ignored) { }
        }

        synchronized void close() {
            try { if (out != null) { out.flush(); out.close(); } } catch (IOException ignored) { }
            out = null;
        }
    }

    private PacketLogger() {}

    public static boolean isActive() { return !SESSIONS.isEmpty(); }
    public static boolean isLogging(UUID id) { return SESSIONS.containsKey(id); }

    /** @return the log file, or null if it could not be created or a session is already running. */
    public static Path start(ServerPlayer p, boolean all) {
        if (SESSIONS.containsKey(p.getUUID())) return null;
        try {
            Path dir = Platform.getGameFolder().resolve("ruby_races").resolve("packet_logs");
            Files.createDirectories(dir);
            Path file = dir.resolve(p.getName().getString() + "-" + LocalDateTime.now().format(STAMP) + ".log");
            Session s = new Session(p.getName().getString(), all, file);
            s.out = Files.newBufferedWriter(file);
            SESSIONS.put(p.getUUID(), s);
            s.line("session start: " + s.name + (all ? " (all packets)" : " (movement/keep-alive counted only)"));
            return file;
        } catch (IOException e) {
            RubyRaces.LOG.warn("Could not start packet log: {}", e.toString());
            return null;
        }
    }

    /** Ends the session and returns the summary lines, or null if none was running. */
    public static List<String> stop(UUID id) {
        Session s = SESSIONS.remove(id);
        if (s == null) return null;

        List<String> out = new ArrayList<>();
        double secs = (System.nanoTime() - s.startNs) / 1e9;
        long total = s.counts.values().stream().mapToLong(LongAdder::sum).sum();
        out.add(String.format(Locale.ROOT, "Packet log for %s: %d packets in %.1f s", s.name, total, secs));

        s.counts.entrySet().stream()
                .sorted((a, b) -> Long.compare(b.getValue().sum(), a.getValue().sum()))
                .limit(10)
                .forEach(e -> out.add("  " + e.getKey() + " x" + e.getValue().sum()));

        long foot = s.inputOnFoot.sum(), riding = s.inputRiding.sum();
        out.add("player_input packets: " + foot + " on foot, " + riding + " while riding, " + s.jumpDown.sum() + " with jump held");
        out.add(foot > 0
                ? "VERDICT: this client sends the input packet on foot, so jump/WASD can be read from it."
                : riding > 0
                    ? "VERDICT: input packets only arrived while riding. Not usable on foot; use the companion mod."
                    : "VERDICT: no input packet at all. Not usable; use the companion mod.");
        out.add("Full log: " + s.file);

        s.line("session end");
        s.close();
        return out;
    }

    /** Called by ConnectionMixin for every packet the server receives from a connected player (netty thread). */
    public static void onPacket(ServerPlayer p, Packet<?> packet) {
        Session s = SESSIONS.get(p.getUUID());
        if (s == null) return;

        String type = packet.type().id().toString();
        s.counts.computeIfAbsent(type, k -> new LongAdder()).increment();

        if (packet instanceof ServerboundPlayerInputPacket in) {
            boolean riding = p.isPassenger();
            (riding ? s.inputRiding : s.inputOnFoot).increment();
            if (in.isJumping()) s.jumpDown.increment();
            s.line(String.format(Locale.ROOT, "C->S player_input  %s  strafe=%.2f forward=%.2f jump=%b sneak=%b",
                    riding ? "RIDING " : "ON FOOT", in.getXxa(), in.getZza(), in.isJumping(), in.isShiftKeyDown()));
            return;
        }

        boolean noisy = packet instanceof ServerboundMovePlayerPacket
                || packet instanceof ServerboundKeepAlivePacket || packet instanceof ServerboundPongPacket;
        if (noisy && !s.all) return;

        String detail = "";
        if (packet instanceof ServerboundPlayerCommandPacket c) detail = "  action=" + c.getAction();
        else if (packet instanceof ServerboundPlayerAbilitiesPacket a) detail = "  flying=" + a.isFlying();
        else if (packet instanceof ServerboundCustomPayloadPacket cp) detail = "  channel=" + cp.payload().type().id();
        s.line("C->S " + type + detail + (s.all ? properties(packet) : ""));
    }

    /** Called by ConnectionMixin for every packet sent from the server to this player. */
    public static void onOutboundPacket(ServerPlayer p, Packet<?> packet) {
        Session s = SESSIONS.get(p.getUUID());
        if (s == null || !s.all) return;

        String type = packet.type().id().toString();
        s.line("S->C " + type + properties(packet));
    }

    /**
     * Best-effort packet field dump. This deliberately avoids calling packet encoders or mutating
     * packets. Large/recursive objects are capped so chunk packets cannot explode the log.
     */
    private static String properties(Packet<?> packet) {
        StringBuilder b = new StringBuilder("  ");
        int[] budget = {4096};
        dumpFields(packet.getClass(), packet, b, budget, "");
        return b.length() == 2 ? "  <no readable fields>" : b.toString();
    }

    private static void dumpFields(Class<?> type, Object object, StringBuilder b, int[] budget, String prefix) {
        if (type == null || type == Object.class || budget[0] <= 0) return;
        dumpFields(type.getSuperclass(), object, b, budget, prefix);
        for (Field f : type.getDeclaredFields()) {
            if (budget[0] <= 0 || Modifier.isStatic(f.getModifiers()) || f.isSynthetic()) continue;
            try {
                f.setAccessible(true);
                Object value = f.get(object);
                String text = valueText(value, 0);
                if (text.length() > 512) text = text.substring(0, 512) + "...";
                String item = (b.length() == 2 ? "" : ", ") + prefix + f.getName() + "=" + text;
                if (item.length() > budget[0]) item = item.substring(0, Math.max(0, budget[0] - 3)) + "...";
                b.append(item);
                budget[0] -= item.length();
            } catch (Throwable ignored) {
                // Some JVM/platform fields may be inaccessible; packet logging must never break networking.
            }
        }
    }

    private static String valueText(Object value, int depth) {
        if (value == null) return "null";
        if (value instanceof String || value instanceof Number || value instanceof Boolean || value instanceof Character || value.getClass().isEnum()) {
            return String.valueOf(value);
        }
        if (value.getClass().isArray()) {
            int n = Array.getLength(value);
            if (n == 0) return "[]";
            int limit = Math.min(n, 8);
            StringBuilder b = new StringBuilder("[");
            for (int i = 0; i < limit; i++) {
                if (i != 0) b.append(',');
                b.append(valueText(Array.get(value, i), depth + 1));
            }
            if (n > limit) b.append(",...").append(n).append(" items");
            return b.append(']').toString();
        }
        if (depth >= 1) return String.valueOf(value);
        if (value instanceof java.util.Collection<?> c) return "Collection[size=" + c.size() + "]";
        if (value instanceof java.util.Map<?, ?> m) return "Map[size=" + m.size() + "]";
        return String.valueOf(value);
    }

    public static void onQuit(UUID id) {
        List<String> summary = stop(id);
        if (summary != null) summary.forEach(l -> RubyRaces.LOG.info("[packetlog] {}", l));
    }
}
