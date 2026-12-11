package ruby.ruby_races.race.impl.ruby_character;

import net.minecraft.server.level.ServerPlayer;
import ruby.ruby_races.dreamland.Dreamland;
import ruby.ruby_races.race.PlayerData;
import ruby.ruby_races.race.RaceStats;
import ruby.ruby_races.race.impl.LifestealRace;
import ruby.ruby_races.station.Alchemy;
import ruby.ruby_races.station.Armory;
import ruby.ruby_races.station.Cookery;
import ruby.ruby_races.station.Station;
import ruby.ruby_races.station.StationSupport;
import ruby.ruby_races.station.StationSupport.Sync;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Ruby, Grand Alchemical Artificer: lifesteal 0.5, Alchemy/Cookery/Armory stations and the Eternal Amethyst mode. */
public final class CrystalsArtificer extends LifestealRace {
    private final StationSupport stations;
    private final EternalAmethyst amethyst = new EternalAmethyst(this);

    public CrystalsArtificer(String id, String name, RaceStats stats) {
        super(id, name, stats, 0.5);
        Map<String, Supplier<Station>> factories = new LinkedHashMap<>();
        factories.put("alchemy", () -> new Alchemy(1));
        factories.put("cookery", () -> new Cookery(1));
        factories.put("armory", Armory::new);
        // hotbar 1 <- alchemy, 2 <- cookery, 0 <- armory (same slots as the plugin)
        stations = new StationSupport(factories, new Sync(0, "armory", 0), new Sync(1, "alchemy", 0), new Sync(2, "cookery", 0));
    }

    public StationSupport stations() { return stations; }
    public EternalAmethyst amethyst() { return amethyst; }

    /** Companion keys: 1 = Alchemy, 2 = Cookery, 3 = Armory (the same GUIs as /races station), 4 = Eternal Amethyst (sneak + 4 = Dreamland). */
    @Override
    public boolean onAbility(ServerPlayer p, PlayerData d, int slot) {
        if (slot == 4) { // V: the Eternal Amethyst; sneak + V: Dreamland
            if (p.isShiftKeyDown()) Dreamland.toggle(p); else amethyst.toggle(p, d);
            return true;
        }
        String type = switch (slot) { case 1 -> "alchemy"; case 2 -> "cookery"; case 3 -> "armory"; default -> null; };
        if (type == null || !stations.has(type)) return false;
        stations.open(p, d, type);
        return true;
    }

    @Override public boolean ownsStations() { return true; }
    @Override public void onRespawn(ServerPlayer p, PlayerData d) { StationSupport.removeLegacyKeys(p); amethyst.onRespawn(p, d); }
    @Override public void onTickStart(ServerPlayer p, PlayerData d) { stations.syncHotbar(p, d); }
    @Override public void onTickEnd(ServerPlayer p, PlayerData d) { amethyst.tick(p, d); }
    @Override
    public void onLeave(ServerPlayer p, PlayerData d) {
        stations.removeEverything(p);
        amethyst.onLeave(p, d);
        if (Dreamland.isInside(p)) Dreamland.leaveNow(p); // switching race inside the Dreamland sends you home
    }
    @Override public void onQuit(ServerPlayer p, PlayerData d) { amethyst.onQuit(p, d); }
}
