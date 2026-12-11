package ruby.ruby_races.race.impl;

import net.minecraft.server.level.ServerPlayer;
import ruby.ruby_races.compat.Compat;
import ruby.ruby_races.race.PlayerData;
import ruby.ruby_races.race.Race;
import ruby.ruby_races.race.RaceStats;

/** Werewolf: at night gains Resistance III, Speed II, Strength II and Regeneration I. */
public final class Wolf extends Race {
    public Wolf(String id, String name, RaceStats stats) { super(id, name, stats); }

    @Override
    public void onTickEnd(ServerPlayer p, PlayerData d) {
        if (!Compat.isNight(Compat.level(p))) return;
        Compat.addEffect(p, "resistance", 40, 2);
        Compat.addEffect(p, "speed", 40, 1);
        Compat.addEffect(p, "strength", 40, 1);
        Compat.addEffect(p, "regeneration", 40, 0);
    }
}
