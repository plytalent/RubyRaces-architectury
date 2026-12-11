package ruby.ruby_races.race.impl.hsr;

import net.minecraft.server.level.ServerPlayer;
import ruby.ruby_races.compat.Compat;
import ruby.ruby_races.race.PlayerData;
import ruby.ruby_races.race.RaceStats;
import ruby.ruby_races.race.impl.LifestealRace;

public final class Borisin extends LifestealRace {
    public Borisin(String id, String name, RaceStats stats) { super(id, name, stats, 0.5); }

    @Override
    public void onTickEnd(ServerPlayer p, PlayerData d) {
        Compat.addEffect(p, "resistance", 40, 2);
        Compat.addEffect(p, "speed", 40, 0);
        Compat.addEffect(p, "strength", 40, 0);
        Compat.addEffect(p, "regeneration", 40, 1);
    }
}
