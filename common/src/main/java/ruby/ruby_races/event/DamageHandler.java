package ruby.ruby_races.event;

import dev.architectury.event.EventResult;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import ruby.ruby_races.RaceConfig;
import ruby.ruby_races.compat.Compat;
import ruby.ruby_races.race.DamageClass;
import ruby.ruby_races.race.PlayerData;
import ruby.ruby_races.race.RaceManager;

/**
 * Port of Listener.onPlayerDamage + the race on_damage_event / on_attack_landed_event dispatch.
 * Order matches the plugin: the race's own scaling first, then the energy shield (BaseRaces),
 * then the attacker's race. Architectury's LIVING_HURT can cancel but not rewrite the amount,
 * so a changed amount is applied by cancelling and re-hurting once with a re-entrancy guard.
 */
public final class DamageHandler {
    private static boolean reentry = false;

    private DamageHandler() {}

    /** Run damage that must not go back through the race hooks (magic conversion, lifesteal...). */
    public static void unguarded(Runnable action) {
        boolean previous = reentry;
        reentry = true;
        try { action.run(); }
        finally { reentry = previous; }
    }

    public static EventResult onHurt(LivingEntity entity, DamageSource source, float amount) {
        if (reentry || entity.level().isClientSide()) return EventResult.pass();
        if (!RaceConfig.enabledFallDamage) return EventResult.pass();

        float out = amount;
        boolean pvpMelee = source.getDirectEntity() instanceof ServerPlayer;
        boolean hooksRun = RaceConfig.raceHooksAllDamage || pvpMelee;

        // Victim side
        if (entity instanceof ServerPlayer victim) {
            PlayerData d = RaceManager.data(victim);
            if (d != null) {
                if (Compat.isFall(source)) {
                    float dmg = FallModel.damage(d.peakVelocity(), victim.getMaxHealth(),
                            d.race.stats.fall(), victim.getRandom());
                    if (dmg <= 0f) return EventResult.interruptFalse(); // safe landing
                    out = dmg;
                } else if (hooksRun) {
                    DamageClass cls = DamageClassifier.of(source);
                    if (cls != null) out *= (float) d.race.profile.multiplier(cls); // blunt / pierce / slash resistance
                    out = d.race.onDamaged(victim, d, source, out);
                    if (out > 0f && d.energyShield > 0) {
                        double left = d.energyShield - out;
                        double overflow = 0;
                        if (left < 0) { overflow = -left; left = 0; }
                        d.energyShield = left;
                        d.lastDamagedSeconds = System.currentTimeMillis() / 1000d;
                        out = (float) overflow;
                    }
                }
            }
        }

        // Attacker side (the plugin only dispatched this for a Player as the direct entity)
        if (out > 0f && source.getDirectEntity() instanceof ServerPlayer attacker) {
            PlayerData ad = RaceManager.data(attacker);
            if (ad != null) out = ad.race.onAttackLanded(attacker, ad, entity, source, out);
        }

        if (out == amount) return EventResult.pass();
        if (out <= 0f) return EventResult.interruptFalse();

        final float finalAmount = out; // lambdas need an effectively-final value
        unguarded(() -> Compat.hurt(entity, source, finalAmount));
        return EventResult.interruptFalse();
    }
}
