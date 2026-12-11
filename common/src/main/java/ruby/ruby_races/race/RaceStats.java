package ruby.ruby_races.race;

/** Immutable per-race multipliers. Replaces the reflection-read static fields. */
public record RaceStats(double hp, double fall, double speed, double scale, boolean canGlide) {
    public static RaceStats of(double hp, double fall, double speed, double scale) {
        return new RaceStats(hp, fall, speed, scale, false);
    }
    public RaceStats glide() { return new RaceStats(hp, fall, speed, scale, true); }
}
