package ruby.ruby_races.race;

/**
 * Per-race Iron's Spells 'n Spellbooks bonuses. All three are fractions of the attribute's base value:
 * <ul>
 *   <li>mana: 0.5 = +50% max mana (base 100 -> 150)</li>
 *   <li>power: 0.2 = +20% spell power</li>
 *   <li>cooldown: 0.25 = spells come off cooldown 25% faster (Iron's cooldown_reduction attribute)</li>
 * </ul>
 * Negative values are allowed (a race can be worse at magic). Ignored when Iron's Spellbooks is not installed.
 */
public record SpellStats(double mana, double power, double cooldown) {
    public static final SpellStats NONE = new SpellStats(0, 0, 0);

    public boolean isNone() { return mana == 0 && power == 0 && cooldown == 0; }
}
