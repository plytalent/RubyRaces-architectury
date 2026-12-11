package ruby.ruby_races.race;

import ruby.ruby_races.RubyRaces;

/**
 * How much of each damage class a race takes (1.0 = normal, 0.5 = half, 2.0 = double).
 *
 * Resistance is a budget: blunt + pierce + slash always add up to 3.0 (1 / 1 / 1 is the baseline).
 * Lowering one class frees points that must go somewhere else, so a race that takes 0.5 blunt gets the
 * extra 0.5 spread over pierce and slash (1.25 each) unless you say otherwise.
 *
 *   DamageProfile.balanced(0.5, null, null)    -> blunt 0.5, pierce 1.25, slash 1.25
 *   DamageProfile.balanced(0.25, 2.0, null)    -> blunt 0.25, pierce 2.0,  slash 0.75
 *   DamageProfile.balanced(0.25, 2.0, 0.75)    -> fully specified, must already add up to 3.0
 *
 * flat(x) is the explicit exception (all three at x, budget ignored): the plugin's Fluffy Neko and Miss Pink
 * Elf took x0.5 from everything. It is flagged as unbalanced everywhere it is shown.
 */
public record DamageProfile(double blunt, double pierce, double slash, boolean balanced) {
    public static final double BUDGET = 3.0;
    private static final double EPS = 1e-6;

    public static final DamageProfile NEUTRAL = new DamageProfile(1, 1, 1, true);

    public static DamageProfile balanced(Double blunt, Double pierce, Double slash) {
        Double[] v = {blunt, pierce, slash};
        double known = 0;
        int open = 0;
        for (Double x : v) {
            if (x == null) open++;
            else {
                if (x < 0) throw new IllegalArgumentException("damage class multiplier can't be negative: " + x);
                known += x;
            }
        }
        if (open > 0) {
            double each = (BUDGET - known) / open;
            if (each < 0) throw new IllegalArgumentException("classes already use " + known + " of the " + BUDGET + " point budget");
            for (int i = 0; i < 3; i++) if (v[i] == null) v[i] = each;
        } else if (Math.abs(known - BUDGET) > EPS) {
            double k = BUDGET / known;
            RubyRaces.LOG.warn("Damage profile {}/{}/{} adds up to {} instead of {}; scaling it", blunt, pierce, slash, known, BUDGET);
            for (int i = 0; i < 3; i++) v[i] = v[i] * k;
        }
        return new DamageProfile(v[0], v[1], v[2], true);
    }

    /** Same multiplier for every class, outside the 3-point budget. */
    public static DamageProfile flat(double x) { return new DamageProfile(x, x, x, false); }

    public double multiplier(DamageClass c) {
        return switch (c) { case BLUNT -> blunt; case PIERCE -> pierce; case SLASH -> slash; };
    }

    public double total() { return blunt + pierce + slash; }
}
