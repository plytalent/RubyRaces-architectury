package ruby.ruby_races.race.impl;

import net.minecraft.server.level.ServerPlayer;
import ruby.ruby_races.gui.VoidStorage;
import ruby.ruby_races.race.PlayerData;
import ruby.ruby_races.race.Race;
import ruby.ruby_races.race.RaceStats;

/** Miss Pink Elf: owns an Elysian Void Storage (/races storage). Damage resistance is her DamageProfile. */
public final class MissPinkElf extends Race {
    public MissPinkElf(String id, String name, RaceStats stats) { super(id, name, stats); }

    public void openStorage(ServerPlayer p, PlayerData d) { VoidStorage.open(p); }

    /** Companion key 1 opens the Void Storage (same as /races storage). */
    @Override
    public boolean onAbility(ServerPlayer p, PlayerData d, int slot) {
        if (slot != 1) return false;
        openStorage(p, d);
        return true;
    }
}
