package ruby.ruby_races.race.impl;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import ruby.ruby_races.compat.Compat;
import ruby.ruby_races.race.PlayerData;
import ruby.ruby_races.race.Race;
import ruby.ruby_races.race.RaceStats;

/**
 * Celestial: teleport-dodges projectiles (15 s cooldown) and takes x2.5 wither damage.
 * Blunt / pierce / slash (0.5 / 1.25 / 1.25) come from the race's DamageProfile.
 * These hooks run for every damage source (RACE_HOOKS_ALL_DAMAGE, default on); the plugin could never reach them.
 * Not ported: on_potion_effect (healing-effect blocker), which the plugin never dispatched.
 */
public final class Celestial extends Race {
    private static final long DODGE_COOLDOWN_TICKS = 15 * 20;
    private static final double WITHER_MULTIPLIER = 2.5;
    private static final String LAST_DODGE = "celestial.lastDodgeTick";

    public Celestial(String id, String name, RaceStats stats) { super(id, name, stats); }

    @Override
    public void onRespawn(ServerPlayer p, PlayerData d) {
        d.extra.remove(LAST_DODGE);
    }

    /** The plugin ran this on PlayerMoveEvent; every tick is the closest server-side equivalent. */
    @Override
    public void onTickEnd(ServerPlayer p, PlayerData d) {
        ServerLevel level = Compat.level(p);
        AABB box = new AABB(p.position(), p.position()).inflate(3.0);
        for (Projectile projectile : level.getEntitiesOfClass(Projectile.class, box)) {
            if (projectile.getOwner() == p) continue;
            if (tryDodge(p, d, level)) {
                projectile.discard();
                break;
            }
        }
    }

    @Override
    public float onDamaged(ServerPlayer victim, PlayerData d, DamageSource src, float amount) {
        ServerLevel level = Compat.level(victim);

        if (src.getDirectEntity() instanceof AbstractArrow arrow) { // arrows and tridents
            if (shouldDodge(arrow.getOwner(), victim) && tryDodge(victim, d, level)) return 0f;
        }

        if (src.is(DamageTypes.WITHER)) return (float) (amount * WITHER_MULTIPLIER);
        return amount;
    }

    private static boolean shouldDodge(Entity shooter, ServerPlayer victim) {
        if (shooter instanceof Player) return shooter.distanceTo(victim) <= 64.0;
        if (shooter instanceof LivingEntity) return shooter.distanceTo(victim) <= 16.0;
        return false;
    }

    private static boolean tryDodge(ServerPlayer p, PlayerData d, ServerLevel level) {
        long now = level.getGameTime();
        Long last = (Long) d.extra.get(LAST_DODGE);
        if (last != null && now - last < DODGE_COOLDOWN_TICKS) return false;

        Vec3 dest = findDodgeLocation(p, level);
        if (dest == null) return false;

        portalBurst(level, p.position());
        Compat.teleport(p, dest.x, dest.y, dest.z);
        portalBurst(level, dest);
        d.extra.put(LAST_DODGE, now);
        return true;
    }

    private static Vec3 findDodgeLocation(ServerPlayer p, ServerLevel level) {
        RandomSource rng = p.getRandom();
        double range = 3.0 + rng.nextDouble() * 7.0;

        int[] angles = {0, 45, 90, 135, 180, 225, 270, 315};
        for (int i = angles.length - 1; i > 0; i--) { // Fisher-Yates
            int j = rng.nextInt(i + 1);
            int t = angles[i]; angles[i] = angles[j]; angles[j] = t;
        }

        for (int angle : angles) {
            double rad = Math.toRadians(angle);
            double x = p.getX() + Math.cos(rad) * range;
            double z = p.getZ() + Math.sin(rad) * range;
            BlockPos base = BlockPos.containing(x, p.getY(), z);
            for (int dy = -2; dy <= 2; dy++) {
                BlockPos floor = base.offset(0, dy, 0);
                if (Compat.isSolid(level, floor)
                        && !Compat.isSolid(level, floor.above())
                        && !Compat.isSolid(level, floor.above(2))) {
                    return new Vec3(x, floor.getY() + 1, z);
                }
            }
        }
        return null;
    }

    private static void portalBurst(ServerLevel level, Vec3 at) {
        level.sendParticles(ParticleTypes.PORTAL, at.x, at.y + 1, at.z, 30, 0.3, 0.5, 0.3, 0.1);
    }
}
