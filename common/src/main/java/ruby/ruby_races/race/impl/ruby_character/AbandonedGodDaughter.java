package ruby.ruby_races.race.impl.ruby_character;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import ruby.ruby_races.compat.Compat;
import ruby.ruby_races.race.PlayerData;
import ruby.ruby_races.race.RaceStats;
import ruby.ruby_races.race.impl.LifestealRace;
import ruby.ruby_races.station.Alchemy;
import ruby.ruby_races.station.Station;
import ruby.ruby_races.station.StationSupport;
import ruby.ruby_races.station.StationSupport.Sync;

import java.util.Map;
import java.util.function.Supplier;

/** Lifesteal + darkness buffs + a 6-row Alchemy station whose first three rows feed hotbar slots 6-8. */
public final class AbandonedGodDaughter extends LifestealRace {
    private final StationSupport stations;

    public AbandonedGodDaughter(String id, String name, RaceStats stats) {
        super(id, name, stats, 0.25);
        Map<String, Supplier<Station>> factories = Map.of("alchemy", () -> new Alchemy(6));
        stations = new StationSupport(factories, new Sync(6, "alchemy", 0), new Sync(7, "alchemy", 1), new Sync(8, "alchemy", 2));
    }

    public StationSupport stations() { return stations; }

    /** Companion key 1 opens the Alchemy station (same GUI as /races station alchemy). */
    @Override
    public boolean onAbility(ServerPlayer p, PlayerData d, int slot) {
        if (slot != 1) return false;
        stations.open(p, d, "alchemy");
        return true;
    }

    @Override public boolean ownsStations() { return true; }
    @Override public void onRespawn(ServerPlayer p, PlayerData d) { StationSupport.removeLegacyKeys(p); }
    @Override public void onLeave(ServerPlayer p, PlayerData d) { stations.removeEverything(p); }

    @Override
    public void onTickStart(ServerPlayer p, PlayerData d) {
        stations.syncHotbar(p, d);
        ServerLevel level = Compat.level(p);
        BlockPos pos = p.blockPosition();
        float light = (Compat.blockLight(level, pos) + Compat.skyLight(level, pos)) / 2f;
        int amp = Math.max(Math.round((1 - (light / 15f)) * 4), 0);
        for (String e : new String[] {"regeneration", "resistance", "strength", "speed", "haste"}) {
            Compat.addEffect(p, e, 40, amp);
        }
        Compat.addEffect(p, "saturation", 40, 1);
    }
}
