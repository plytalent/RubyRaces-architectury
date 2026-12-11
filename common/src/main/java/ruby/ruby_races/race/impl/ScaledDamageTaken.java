package ruby.ruby_races.race.impl;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import ruby.ruby_races.race.PlayerData;
import ruby.ruby_races.race.Race;
import ruby.ruby_races.race.RaceStats;

/** Takes a flat fraction of incoming (player) damage: Fluffy Neko x0.5, Miss Pink Elf x0.5. */
public class ScaledDamageTaken extends Race {
    private final float factor;

    public ScaledDamageTaken(String id, String name, RaceStats stats, float factor) {
        super(id, name, stats);
        this.factor = factor;
    }

    @Override
    public float onDamaged(ServerPlayer victim, PlayerData d, DamageSource src, float amount) {
        return amount * factor;
    }
}
