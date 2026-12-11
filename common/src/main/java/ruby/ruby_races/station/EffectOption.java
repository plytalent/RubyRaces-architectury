package ruby.ruby_races.station;

import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import ruby.ruby_races.compat.Compat;

import java.util.ArrayList;
import java.util.List;

/**
 * An entry in the effect list: a vanilla status effect, or one of the five custom race concoctions
 * (port of PotionOption + CustomPotion).
 */
public record EffectOption(String name, Holder<MobEffect> vanilla, String customKey) {
    public boolean isCustom() { return customKey != null; }

    private static List<EffectOption> all;

    /** Custom race potions: drinking one calls setRace(key) (hsr_foxian rolls a Foxian variant). */
    private static final String[][] CUSTOM = {
            {"hsr_lifeform_oven", "HSR Race Ruan Mei's Creation (Lifeform Oven) Concoction"},
            {"hsr_iron_cavalry", "HSR Race Iron Cavalry Concoction"},
            {"hsr_vidyadhara", "HSR Race Vidyadhara Concoction"},
            {"hsr_halovian", "HSR Race Halovian Concoction"},
            {"hsr_foxian", "HSR Race Foxian Concoction"},
            {"hsr_chrysosheirs_castorice", "HSR Race Castorice Concoction"},
            {"hsr_chrysosheirs_cipher", "HSR Race Cifera Concoction"},
    };

    public static synchronized List<EffectOption> all() {
        if (all == null) {
            List<EffectOption> list = new ArrayList<>();
            for (Holder<MobEffect> h : Compat.allEffects()) {
                list.add(new EffectOption(Compat.shortName(h).toUpperCase(), h, null));
            }
            for (String[] c : CUSTOM) list.add(new EffectOption(c[1], null, c[0]));
            all = List.copyOf(list);
        }
        return all;
    }

    public static EffectOption regeneration() {
        for (EffectOption o : all()) if (o.vanilla != null && o.vanilla.value() == MobEffects.REGENERATION.value()) return o;
        return all().get(0);
    }
}
