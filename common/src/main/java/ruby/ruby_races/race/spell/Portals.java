package ruby.ruby_races.race.spell;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import ruby.ruby_races.compat.Compat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Temporary two-way portals opened by Dimensional Travel. Purely server-side: no blocks and no entities, just a particle
 * ring and a position check, so vanilla clients see a swirling ring and get teleported when they walk into it.
 * Anyone can use a portal, not only the caster (bring your party). By default a portal is ONE-WAY: only the entrance (A) takes
 * you through; the arrival point (B) is just a landing spot with no portal, so the way back is another cast. With twoWay the
 * arrival also gets a portal, and you must walk out of it before it works for you again so you are not bounced. Portals are runtime-only and vanish on server stop.
 */
public final class Portals {
    private Portals() {}

    private static final double RADIUS = 0.8;
    private static final int RING_POINTS = 20;

    private static final class End {
        final ResourceKey<Level> level;
        final Vec3 pos;
        final float yaw;
        End(ResourceKey<Level> level, Vec3 pos, float yaw) { this.level = level; this.pos = pos; this.yaw = yaw; }
    }

    private static final class Pair {
        final End a, b;
        final boolean twoWay;
        int ticksLeft;
        Pair(End a, End b, boolean twoWay, int ticksLeft) { this.a = a; this.b = b; this.twoWay = twoWay; this.ticksLeft = ticksLeft; }
    }

    private static final List<Pair> ACTIVE = new ArrayList<>();
    /** Players who just came through and must leave the portal before it works for them again. */
    private static final Set<UUID> DISARMED = new HashSet<>();

    /**
     * Opens a portal at aPos in aLevel that leads to bPos in bLevel, for the given number of ticks.
     * twoWay = also a portal at b that leads back to a; otherwise b is only a landing spot.
     */
    public static void open(ServerLevel aLevel, Vec3 aPos, float aYaw, ServerLevel bLevel, Vec3 bPos, float bYaw, boolean twoWay, int ticks) {
        ACTIVE.add(new Pair(new End(aLevel.dimension(), aPos, aYaw), new End(bLevel.dimension(), bPos, bYaw), twoWay, Math.max(20, ticks)));
        openEffect(aLevel, aPos);
        openEffect(bLevel, bPos);
    }

    /** Never lets a portal bug take the server down: on any error the portals are dropped and the error is logged once per tick. */
    public static void tick(MinecraftServer server) {
        try {
            tickInner(server);
        } catch (Throwable t) {
            ACTIVE.clear();
            DISARMED.clear();
            ruby.ruby_races.RubyRaces.LOG.error("Dimensional Travel portals failed and were closed", t);
        }
    }

    private static void tickInner(MinecraftServer server) {
        if (ACTIVE.isEmpty() && DISARMED.isEmpty()) return;

        Iterator<Pair> it = ACTIVE.iterator();
        while (it.hasNext()) {
            Pair pair = it.next();
            ServerLevel la = server.getLevel(pair.a.level), lb = server.getLevel(pair.b.level);
            if (la == null || lb == null || --pair.ticksLeft <= 0) {
                if (la != null) closeEffect(la, pair.a.pos);
                if (lb != null && pair.twoWay) closeEffect(lb, pair.b.pos);
                it.remove();
                continue;
            }
            draw(la, pair.a, pair.ticksLeft);
            step(la, pair.a, pair.b, lb);
            if (pair.twoWay) {
                draw(lb, pair.b, pair.ticksLeft);
                step(lb, pair.b, pair.a, la);
            }
        }

        if (!DISARMED.isEmpty()) {
            DISARMED.removeIf(id -> {
                ServerPlayer p = server.getPlayerList().getPlayer(id);
                return p == null || !p.isAlive() || !nearAny(p);
            });
        }
    }

    private static boolean nearAny(ServerPlayer p) {
        for (Pair pair : ACTIVE) {
            if (near(p, pair.a) || (pair.twoWay && near(p, pair.b))) return true;
        }
        return false;
    }

    private static boolean near(ServerPlayer p, End e) {
        if (Compat.level(p).dimension() != e.level) return false;
        double dx = p.getX() - e.pos.x, dz = p.getZ() - e.pos.z;
        return dx * dx + dz * dz < 1.6 * 1.6 && Math.abs(p.getY() - e.pos.y) < 3.0;
    }

    /** Teleports players standing in 'from' to 'to'. */
    private static void step(ServerLevel fromLevel, End from, End to, ServerLevel toLevel) {
        // Copy: teleporting a player to another level removes them from fromLevel.players() while we iterate it.
        for (ServerPlayer p : new ArrayList<>(fromLevel.players())) {
            if (!p.isAlive() || p.isSpectator() || DISARMED.contains(p.getUUID())) continue;
            double dx = p.getX() - from.pos.x, dz = p.getZ() - from.pos.z, dy = p.getY() - from.pos.y;
            if (dx * dx + dz * dz >= RADIUS * RADIUS || dy < -0.6 || dy > 2.4) continue;
            DISARMED.add(p.getUUID());
            Compat.teleportTo(p, toLevel, to.pos.x, to.pos.y, to.pos.z, to.yaw);
            toLevel.playSound(null, to.pos.x, to.pos.y, to.pos.z, SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 0.4f, 1.2f);
        }
    }

    private static void draw(ServerLevel lvl, End e, int ticksLeft) {
        // Ring in the vertical plane that faces the portal's yaw; it flickers faster in its last 3 seconds.
        if (ticksLeft < 60 && (ticksLeft / 3) % 2 == 0) return;
        double yaw = Math.toRadians(e.yaw);
        double sx = Math.cos(yaw), sz = Math.sin(yaw); // horizontal axis perpendicular to the facing direction
        for (int i = 0; i < RING_POINTS; i++) {
            double t = Math.PI * 2 * i / RING_POINTS;
            double w = Math.cos(t) * RADIUS, h = 1.0 + Math.sin(t);
            lvl.sendParticles(ParticleTypes.REVERSE_PORTAL, e.pos.x + sx * w, e.pos.y + h, e.pos.z + sz * w, 1, 0, 0, 0, 0.0);
        }
        var rnd = lvl.getRandom();
        for (int i = 0; i < 4; i++) {
            double w = (rnd.nextDouble() * 2 - 1) * RADIUS * 0.8;
            lvl.sendParticles(ParticleTypes.PORTAL, e.pos.x + sx * w, e.pos.y + 0.3 + rnd.nextDouble() * 1.5, e.pos.z + sz * w, 1, 0, 0, 0, 0.3);
        }
        if (ticksLeft % 60 == 0) {
            lvl.playSound(null, e.pos.x, e.pos.y, e.pos.z, SoundEvents.PORTAL_AMBIENT, SoundSource.BLOCKS, 0.5f, 1.0f);
        }
    }

    private static void openEffect(ServerLevel lvl, Vec3 p) {
        lvl.sendParticles(ParticleTypes.REVERSE_PORTAL, p.x, p.y + 1.0, p.z, 50, 0.4, 0.9, 0.4, 0.2);
        lvl.playSound(null, p.x, p.y, p.z, SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, 0.5f, 1.4f);
    }

    private static void closeEffect(ServerLevel lvl, Vec3 p) {
        lvl.sendParticles(ParticleTypes.POOF, p.x, p.y + 1.0, p.z, 20, 0.3, 0.8, 0.3, 0.05);
        lvl.playSound(null, p.x, p.y, p.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.BLOCKS, 0.6f, 0.5f);
    }

    /** Used by tests / debugging: how many portal pairs are open. */
    public static int openCount() { return ACTIVE.size(); }
}
