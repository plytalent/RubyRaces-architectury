package ruby.ruby_races.race.impl;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import ruby.ruby_races.race.PlayerData;
import ruby.ruby_races.race.Race;
import ruby.ruby_races.race.RaceStats;

/**
 * Dragon: takes only 10% of fire and lava damage (the plugin's branch for this could never run).
 * Blunt / pierce / slash come from the race's DamageProfile (0.25 / 2.0 / 0.75, the plugin's table).
 */
public final class Dragon extends Race {
    public Dragon(String id, String name, RaceStats stats) { super(id, name, stats); }

    @Override
    public float onDamaged(ServerPlayer victim, PlayerData d, DamageSource src, float amount) {
        return src.is(DamageTypeTags.IS_FIRE) ? amount * 0.1f : amount;
    }
}
