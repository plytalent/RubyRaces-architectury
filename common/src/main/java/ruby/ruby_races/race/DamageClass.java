package ruby.ruby_races.race;

/** The three resistance channels. */
public enum DamageClass {
    BLUNT("Blunt"), PIERCE("Pierce"), SLASH("Slash");

    public final String label;
    DamageClass(String label) { this.label = label; }
}
