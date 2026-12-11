package ruby.ruby_races.race.impl.hsr;

import ruby.ruby_races.race.RaceStats;
import ruby.ruby_races.race.impl.DamageDealRace;

/**
 * Deals x0.1 damage (the plugin read a misspelled field, _DamageDeal_MULTIPLIER, and got 0).
 * Blunt / pierce / slash (0.75 / 0.25 / 2.0) come from the race's DamageProfile.
 * Not ported: "effects_when_eat" (unreachable in the plugin).
 */
public final class LifeFormOven extends DamageDealRace {
    public LifeFormOven(String id, String name, RaceStats stats) { super(id, name, stats, 0.1); }
}
