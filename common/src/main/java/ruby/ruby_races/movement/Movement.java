package ruby.ruby_races.movement;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import ruby.ruby_races.RaceConfig;
import ruby.ruby_races.RubyRaces;
import ruby.ruby_races.compat.Compat;
import ruby.ruby_races.compat.Compat.PlayerInput;
import ruby.ruby_races.mixin.PlayerInputAccessor;
import ruby.ruby_races.net.Companion;
import ruby.ruby_races.race.PlayerData;
import ruby.ruby_races.race.RaceManager;

/**
 * Glide, firework boost and Quake movement (ports of Listener.onJump / onToggleGlide /
 * onPlayerInteractEvent, Runners' boost loop and QuakeMovementController).
 * Key input comes from the actual server-side LivingEntity input fields on Minecraft 1.21.1
 * (xxa/zza/jumping), or from the optional companion client (net/Companion). Sneak and sprint are
 * also synced by vanilla itself. /races inputcheck reports the current raw state.
 */
public final class Movement {
    // Quake constants (unchanged from the plugin)
    private static final double JUMP_VELOCITY = 0.42;

    private Movement() {}

    /** Horizontal speed (blocks/tick) from position deltas; a server-side player's deltaMovement isn't real. */
    public static void sample(ServerPlayer p, PlayerData d) {
        double x = p.getX(), z = p.getZ();
        if (!Double.isNaN(d.prevX)) {
            double dx = x - d.prevX, dz = z - d.prevZ;
            if (Math.abs(dx) < 4 && Math.abs(dz) < 4) { d.vx = dx; d.vz = dz; } else { d.vx = 0; d.vz = 0; }
        }
        d.prevX = x; d.prevZ = z;
    }

    public static void tick(ServerPlayer p, PlayerData d) {
        PlayerInput in = currentInput(p, d);
        boolean onGround = p.onGround();

        // Debug the actual Minecraft 1.21.1 server-side input fields to the server console.
        // Log once per second even when the values never change, so we can distinguish
        // "input is zero" from "the movement tick is not running". Also log immediately
        // whenever a value changes.
        debugVanillaInput(p, d);

        glide(p, d, in, onGround);
        fireworkBoost(p, d);
        quake(p, d, in, onGround);

        d.lastJumpKey = in.jump();
        d.lastShiftKey = in.shift();
        d.wasOnGround = onGround;
    }

    private static float readXxa(ServerPlayer p) {
        return (p instanceof PlayerInputAccessor acc) ? acc.ruby_races$getXxa() : 0.0F;
    }

    private static float readZza(ServerPlayer p) {
        return (p instanceof PlayerInputAccessor acc) ? acc.ruby_races$getZza() : 0.0F;
    }

    private static boolean readJumping(ServerPlayer p) {
        return (p instanceof PlayerInputAccessor acc) && acc.ruby_races$isJumping();
    }

    private static void debugVanillaInput(ServerPlayer p, PlayerData d) {
        float xxa = readXxa(p);
        float zza = readZza(p);
        boolean jumping = readJumping(p);
        boolean shift = p.isShiftKeyDown();
        boolean sprint = p.isSprinting();

        boolean changed = Float.compare(xxa, d.lastLoggedXxa) != 0
                || Float.compare(zza, d.lastLoggedZza) != 0
                || jumping != d.lastLoggedJumping
                || shift != d.lastLoggedShift
                || sprint != d.lastLoggedSprint;

        d.inputDebugTicks++;
        if (changed || d.inputDebugTicks >= 20) {
            /*
            RubyRaces.LOG.info(
                    "[INPUT] {} | xxa={} zza={} W={} S={} A={} D={} jump={} shift={} sprint={} companion={} packetSeen={}",
                    p.getGameProfile().getName(),
                    String.format(java.util.Locale.ROOT, "%.3f", xxa),
                    String.format(java.util.Locale.ROOT, "%.3f", zza),
                    zza > 0.0F, zza < 0.0F, xxa > 0.0F, xxa < 0.0F,
                    jumping, shift, sprint, d.input != null, d.vanillaInputSeen
            );
            d.inputDebugTicks = 0;
            d.lastLoggedXxa = xxa;
            d.lastLoggedZza = zza;
            d.lastLoggedJumping = jumping;
            d.lastLoggedShift = shift;
            d.lastLoggedSprint = sprint;
             */
        }
    }

    /**
     * Companion input wins. Otherwise read the actual input state stored by Minecraft 1.21.1
     * in LivingEntity (xxa/zza/jumping). ServerPlayer#setPlayerInput writes these fields when
     * a ServerboundPlayerInputPacket is handled.
     */
    public static PlayerInput currentInput(ServerPlayer p, PlayerData d) {
        if (d.input != null) return d.input;

        float xxa = readXxa(p);
        float zza = readZza(p);
        boolean jumping = readJumping(p);

        return new PlayerInput(
                zza > 0,
                zza < 0,
                xxa > 0,
                xxa < 0,
                jumping,
                p.isShiftKeyDown(),
                p.isSprinting()
        );
    }

    /** True when the companion has input or Minecraft's stored 1.21.1 input state is non-empty. */
    public static boolean hasKeyInput(ServerPlayer p, PlayerData d) {
        if (d.input != null || d.vanillaInputSeen) return true;
        return readXxa(p) != 0.0F
                || readZza(p) != 0.0F
                || readJumping(p);
    }

    /** Raw Minecraft 1.21.1 input values, useful for debugging and custom race movement. */
    public static String rawInputDebug(ServerPlayer p, PlayerData d) {
        PlayerInputAccessor raw = (PlayerInputAccessor) (Object) p;
        return String.format(
                "xxa=%.3f zza=%.3f jumping=%s shift=%s sprint=%s companion=%s packetSeen=%s",
                readXxa(p),
                readZza(p),
                readJumping(p),
                p.isShiftKeyDown(),
                p.isSprinting(),
                d.input != null,
                d.vanillaInputSeen
        );
    }

    /** Legacy packet hook retained for compatibility with the companion/input diagnostics. */
    public static void onVanillaInput(ServerPlayer p, float xxa, float zza, boolean jump, boolean shift) {
        PlayerData d = RaceManager.data(p);
        if (d == null) return;
        if (p.isPassenger()) return; // the packet also steers vehicles; that input is not ours
        // ServerPlayer#setPlayerInput has already stored these values in xxa/zza/jumping.
        // Keep vanillaInputSeen only as a diagnostic flag; Movement.currentInput reads the
        // actual fields directly every tick.
        d.vanillaInput = new PlayerInput(zza > 0, zza < 0, xxa > 0, xxa < 0, jump, shift, false);
        if (!d.vanillaInputSeen) {
            d.vanillaInputSeen = true;
            RubyRaces.LOG.info("{} sends the vanilla input packet on foot: jump/WASD are available without the companion",
                    p.getName().getString());
        }
    }

    // ---- glide ---------------------------------------------------------------------------------

    /**
     * Space in mid-air starts the glide, like vanilla elytra. LivingEntityMixin stops vanilla from clearing the flag
     * while keepsGliding() is true; landing, water or riding end it. No item is involved: the glide is fake.
     */
    private static void glide(ServerPlayer p, PlayerData d, PlayerInput in, boolean onGround) {
        if (!d.race.stats.canGlide()) { d.glideEnabled = false; return; }

        boolean pressed = hasKeyInput(p, d) && in.jump() && !d.lastJumpKey;
        if (pressed && !onGround && !d.glideEnabled && canStartGlide(p)) {
            d.glideEnabled = true;
            Compat.startGliding(p);
        }

        if (d.glideEnabled && (onGround || p.isInWater() || p.isPassenger() || p.getAbilities().flying)) {
            d.glideEnabled = false;
            Compat.stopGliding(p);
        }
    }

    private static boolean canStartGlide(ServerPlayer p) {
        return !p.isInWater() && !p.isPassenger() && !p.getAbilities().flying && !p.isFallFlying();
    }

    /** Asked by LivingEntityMixin every tick: should vanilla skip clearing this player's glide flag? */
    public static boolean keepsGliding(ServerPlayer p, PlayerData d) {
        return d.glideEnabled && d.race.stats.canGlide()
                && !p.onGround() && !p.isInWater() && !p.isPassenger();
    }

    // ---- firework boost -----------------------------------------------------------------------------

    /** Right-click with a rocket while gliding. Returns true when the use was consumed. */
    public static boolean useFirework(ServerPlayer p, PlayerData d, ItemStack stack) {
        if (!RaceConfig.customFireworkBoost) return false; // vanilla rockets work with real wings
        if (!d.race.stats.canGlide() || !d.glideEnabled || !p.isFallFlying()) return false;
        if (!stack.is(net.minecraft.world.item.Items.FIREWORK_ROCKET)) return false;

        Compat.fireworkBurst(p, stack);
        d.fireworkBoostLeft = 20 * (Compat.fireworkPower(stack) + 1);
        if (!p.getAbilities().instabuild) stack.shrink(1);
        return true;
    }

    private static void fireworkBoost(ServerPlayer p, PlayerData d) {
        if (d.fireworkBoostLeft <= 0) return;
        if (!d.race.stats.canGlide() || !p.isFallFlying()) { d.fireworkBoostLeft = 0; return; } // stop after landing
        Compat.setVelocity(p, p.getLookAngle().normalize().scale(RaceConfig.fireworkBoostSpeed));
        d.fireworkBoostLeft--;
    }

    // ---- Quake movement (server fallback; a companion client does this itself) -------------------------

    private static void quake(ServerPlayer p, PlayerData d, PlayerInput in, boolean onGround) {
        // Needs WASD: from the vanilla input packet or the companion, unless the companion runs Quake itself.
        if (!d.race.quakeMovement || !hasKeyInput(p, d) || Companion.clientHandlesQuake(d)) return;

        if (!onGround) {
            // Remember airborne speed so a hop on landing can keep it.
            d.airVx = d.vx;
            d.airVz = d.vz;

            double yaw = Math.toRadians(p.getYRot());
            double fx = -Math.sin(yaw), fz = Math.cos(yaw);      // forward
            double lx = Math.cos(yaw), lz = Math.sin(yaw);       // left (the plugin used the right vector here)
            double wx = 0, wz = 0;
            if (in.forward())  { wx += fx; wz += fz; }
            if (in.backward()) { wx -= fx; wz -= fz; }
            if (in.left())     { wx += lx; wz += lz; }
            if (in.right())    { wx -= lx; wz -= lz; }
            double len = Math.sqrt(wx * wx + wz * wz);
            if (len == 0) return;
            wx /= len; wz /= len;

            double maxSpeed = in.sprint() ? RaceConfig.quakeMaxSprint : RaceConfig.quakeMaxWalk;
            double addSpeed = maxSpeed - (d.vx * wx + d.vz * wz);
            if (addSpeed <= 0) return;
            double accelSpeed = Math.min(RaceConfig.quakeAccel * maxSpeed, addSpeed);

            Vec3 now = p.getDeltaMovement();
            Compat.setVelocity(p, new Vec3(d.vx + wx * accelSpeed, now.y, d.vz + wz * accelSpeed));
        } else if (in.jump() && !d.wasOnGround) {
            // Landed with the jump key held: hop immediately and skip ground friction (bunny hop).
            Compat.setVelocity(p, new Vec3(d.airVx, JUMP_VELOCITY, d.airVz));
        }
    }
}
