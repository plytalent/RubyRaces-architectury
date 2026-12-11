package ruby.ruby_races.event;

import net.minecraft.util.RandomSource;
import ruby.ruby_races.RaceConfig;

/**
 * TF2-style fall damage (CTFGameRules::FlPlayerFallDamage):
 *   damage% = 5 * (speed / 300)      speed in Hammer units per second
 *   damage  = damage% * maxHealth / 100, then +-20% spread, nothing at or below 650 u/s.
 * Speeds come in as blocks/tick; 1 block = 1 m and 1 Hammer unit = 0.01905 m.
 */
public final class FallModel {
    /** blocks/tick -> Hammer units/s  (20 ticks/s divided by 0.01905 m/unit). */
    public static final double HU_PER_BLOCK_PER_TICK = 20.0 / 0.01905;

    private FallModel() {}

    /** @return damage in HP, or 0 when the landing is safe or the result is trivial. */
    public static float damage(double blocksPerTick, double maxHealth, double raceMult, RandomSource rng) {
        double speed = blocksPerTick * HU_PER_BLOCK_PER_TICK;
        if (speed <= RaceConfig.fallSafeSpeed) return 0f;

        double percent = RaceConfig.fallCoefficient * (speed / RaceConfig.fallDivisor);
        double dmg = percent * (maxHealth / 100.0) * raceMult;
        if (RaceConfig.fallVariance > 0) dmg *= 1.0 + (rng.nextDouble() * 2.0 - 1.0) * RaceConfig.fallVariance;

        dmg = Math.floor(dmg * 10) / 10;
        return dmg < 0.5 ? 0f : (float) dmg;
    }
}
