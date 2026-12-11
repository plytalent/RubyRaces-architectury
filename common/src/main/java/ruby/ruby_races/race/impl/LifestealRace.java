package ruby.ruby_races.race.impl;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import ruby.ruby_races.compat.Compat;
import ruby.ruby_races.event.DamageHandler;
import ruby.ruby_races.race.PlayerData;
import ruby.ruby_races.race.Race;
import ruby.ruby_races.race.RaceStats;

/**
 * Port of RaceCombatUtils.applyMagicDamageWithLifesteal (Kitsune, Borisin, God Daughter, Artificer):
 * the hit is turned into magic damage and the attacker heals a fraction of it.
 * Change from the plugin: heals from damage actually dealt, not the amount requested.
 */
public class LifestealRace extends Race {
    protected final double lifesteal;

    public LifestealRace(String id, String name, RaceStats stats, double lifesteal) {
        super(id, name, stats);
        this.lifesteal = lifesteal;
    }

    @Override
    public float onAttackLanded(ServerPlayer attacker, PlayerData d, LivingEntity target, DamageSource src, float amount) {
        if (amount <= 0f) return amount;
        float before = target.getHealth() + target.getAbsorptionAmount();
        DamageHandler.unguarded(() -> Compat.hurtWith(target, DamageTypes.MAGIC, attacker, amount));
        float dealt = before - (target.getHealth() + target.getAbsorptionAmount());
        if (dealt > 0f && attacker.isAlive()) attacker.heal((float) (dealt * lifesteal));
        return 0f; // original physical hit is replaced by the magic hit
    }
}
