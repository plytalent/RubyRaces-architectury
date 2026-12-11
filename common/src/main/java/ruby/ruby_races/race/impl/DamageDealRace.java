package ruby.ruby_races.race.impl;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import ruby.ruby_races.race.PlayerData;
import ruby.ruby_races.race.Race;
import ruby.ruby_races.race.RaceStats;

/** Races that scale their outgoing damage (Foxians, DemiGod line, LifeForm Oven). */
public class DamageDealRace extends Race {
    public DamageDealRace(String id, String name, RaceStats stats, double damageDeal) {
        super(id, name, stats);
        this.damageDeal = damageDeal;
    }

    @Override
    public float onAttackLanded(ServerPlayer attacker, PlayerData d, LivingEntity target, DamageSource src, float amount) {
        return (float) (amount * damageDeal);
    }
}
