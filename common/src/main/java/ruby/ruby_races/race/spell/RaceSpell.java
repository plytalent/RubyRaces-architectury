package ruby.ruby_races.race.spell;

import net.minecraft.server.level.ServerPlayer;
import ruby.ruby_races.race.PlayerData;

/**
 * A spell that belongs to specific races. It lives entirely on the server (no registry entry, no client assets), but
 * costs real Iron's Spells 'n Spellbooks mana and follows Iron's cooldown_reduction and cast_time_reduction attributes
 * when that mod is installed (SpellCasting does the bookkeeping). Add it to a race with Race.addSpell(...).
 */
public abstract class RaceSpell {
    private final String id;
    private final String name;
    private final String school;

    protected RaceSpell(String id, String name, String school) {
        this.id = id;
        this.name = name;
        this.school = school;
    }

    public final String id() { return id; }
    public final String name() { return name; }
    /** Iron's school id, e.g. "eldritch" (used for the school's spell_power attribute). */
    public final String school() { return school; }

    /** Mana cost; 0 when Iron's is not installed. */
    public abstract int manaCost();
    /** Cooldown before Iron's cooldown_reduction is applied. */
    public abstract int cooldownTicks();
    /** Cast time before Iron's cast_time_reduction is applied (0 = instant). */
    public abstract int castTicks();

    /**
     * True when this cast is a free way out (used by Dimensional Travel inside the Dimensional World): it ignores a running
     * cooldown and costs no mana, so a caster can never be stuck without the means to leave. The cooldown still starts after it.
     */
    public boolean free(ServerPlayer p) { return false; }

    /** Cheap validity check before the cast starts. Return a message to refuse (nothing is spent), null to go ahead. */
    public String check(ServerPlayer p) { return null; }

    /**
     * Runs when the cast completes. Return false to abort: no mana is spent and no cooldown starts, so tell the player
     * why. Return true once the effect happened.
     */
    public abstract boolean cast(ServerPlayer p, PlayerData d);
}
