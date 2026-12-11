package ruby.ruby_races.race;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Runtime-only per-player state. Created on join, dropped on quit (the plugin leaked it). */
public final class PlayerData {
    public Race race;

    public double energyShield = 0.0;
    public double lastDamagedSeconds = 0.0;
    public boolean glideEnabled = false;
    public int fireworkBoostLeft = 0;

    // movement tracking (blocks/tick, from position deltas) and Quake state
    public double prevX = Double.NaN, prevZ = Double.NaN;
    public double vx = 0, vz = 0;
    public double airVx = 0, airVz = 0;
    public boolean lastJumpKey = false;
    public boolean lastShiftKey = false;

    /** Latest key state from the companion client; null = none (vanilla 1.21.1 clients do not report keys on foot). */
    public ruby.ruby_races.compat.Compat.PlayerInput input = null;
    public boolean wasOnGround = true;

    /** Jump flag from the vanilla input packet, and whether one has ever arrived while NOT riding (1.21.1 clients may only send it when riding). */
    public ruby.ruby_races.compat.Compat.PlayerInput vanillaInput = null;
    public boolean vanillaInputSeen = false;

    // Console input diagnostics. These are intentionally runtime-only.
    public int inputDebugTicks = 0;
    public float lastLoggedXxa = Float.NaN, lastLoggedZza = Float.NaN;
    public boolean lastLoggedJumping = false, lastLoggedShift = false, lastLoggedSprint = false;

    /** Server tick of the last accepted Companion ability key (anti-spam). Runtime-only. */
    public int lastAbilityTick = -100;

    /** Companion keys currently held (a press was delivered to the race, its release has not been yet). */
    public final java.util.Set<Key> keysDown = new java.util.HashSet<>();
    /** Key-channel flood guard: events accepted in server tick keyTick. Runtime-only. */
    public int keyTick = -1, keyCount = 0;

    /** Set when the client reported the optional companion mod (see net/Companion). */
    private ruby.ruby_races.net.CompanionInfo companion = null;

    public ruby.ruby_races.net.CompanionInfo companion() { return companion; }

    /** Ignores null so a failed/malformed decode can never wipe an already-reported companion. */
    public boolean setCompanion(ruby.ruby_races.net.CompanionInfo info) {
        if (info == null) return false;
        this.companion = info;
        return true;
    }

    /** Text the scoreboard/HUD should show for this race (phase 4 renders it as a sidebar). */
    public String hud = "";

    /** Per-player scratch state owned by the current race (cooldowns, timers...). Dropped on quit. */
    public final Map<String, Object> extra = new HashMap<>();

    @SuppressWarnings("unchecked")
    public <T> T state(String key, Supplier<T> init) {
        return (T) extra.computeIfAbsent(key, k -> init.get());
    }

    /** Previous tick's Y, used to derive vertical speed. NaN = no sample yet. */
    public double prevY = Double.NaN;

    private final double[] ring;
    private int head = 0, count = 0;
    private double sum = 0.0;

    public PlayerData(Race race, int windowSize) {
        this.race = race;
        this.ring = new double[Math.max(1, windowSize)];
    }

    public void pushVelocity(double v) {
        if (count == ring.length) sum -= ring[head]; else count++;
        ring[head] = v;
        head = (head + 1) % ring.length;
        sum += v;
    }

    public double avgVelocity() { return count == 0 ? 0.0 : sum / count; }

    /** Fastest downward speed (blocks/tick) in the window: close to the real impact speed. */
    public double peakVelocity() {
        if (count == 0) return 0.0;
        double m = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < count; i++) m = Math.max(m, ring[i]);
        return m;
    }

    public void resetMotion() {
        prevX = Double.NaN; prevZ = Double.NaN; vx = 0; vz = 0; wasOnGround = true;
        prevY = Double.NaN;
        head = 0; count = 0; sum = 0.0;
    }
}
