package ruby.ruby_races.race;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import ruby.ruby_races.RaceConfig;
import ruby.ruby_races.RubyRaces;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Builds the stat and passive lines shown on the race info page and by /races info. */
public final class RaceInfo {
    private RaceInfo() {}

    private static String x(double v) {
        String s = String.format(Locale.ROOT, "%.3f", v);
        s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
        return "x" + s;
    }

    private static String pct(double v) {
        return (v >= 0 ? "+" : "") + String.format(Locale.ROOT, "%.0f", v * 100) + "%";
    }

    /** Green when lower is better for the player, red when worse. */
    private static ChatFormatting taken(double v) {
        return v < 0.999 ? ChatFormatting.GREEN : v > 1.001 ? ChatFormatting.RED : ChatFormatting.GRAY;
    }

    public static List<Component> lines(Race r) {
        List<Component> out = new ArrayList<>();
        RaceStats st = r.stats;

        out.add(line("Health: ", String.format(Locale.ROOT, "%.1f", 20 * st.hp()) + " (" + x(st.hp()) + ")",
                st.hp() >= 1 ? ChatFormatting.GREEN : ChatFormatting.RED));
        out.add(line("Speed: ", x(st.speed()), st.speed() >= 1 ? ChatFormatting.GREEN : ChatFormatting.RED));
        out.add(line("Size: ", x(st.scale()), ChatFormatting.AQUA));
        out.add(line("Fall damage: ", x(st.fall()), taken(st.fall())));

        DamageProfile p = r.profile;
        Component profile = Component.literal("Damage taken: ").withStyle(ChatFormatting.GRAY);
        for (DamageClass c : DamageClass.values()) {
            double v = p.multiplier(c);
            profile = profile.copy()
                    .append(Component.literal(c.label + " ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(Component.literal(x(v) + "  ").withStyle(taken(v)));
        }
        out.add(profile);
        out.add(Component.literal(p.balanced()
                        ? "  (resistance budget " + String.format(Locale.ROOT, "%.2f", p.total()) + " / 3)"
                        : "  (flat reduction, outside the 3-point budget)")
                .withStyle(ChatFormatting.DARK_GRAY));

        if (RubyRaces.ironsSpellIntergation && RaceConfig.ironsSpellsEnabled && !r.spells.isNone()) {
            double k = RaceConfig.ironsSpellsScale;
            SpellStats sp = r.spells;
            if (sp.mana() != 0) out.add(line("Max mana: ", pct(sp.mana() * k), sp.mana() > 0 ? ChatFormatting.GREEN : ChatFormatting.RED));
            if (sp.power() != 0) out.add(line("Spell power: ", pct(sp.power() * k), sp.power() > 0 ? ChatFormatting.GREEN : ChatFormatting.RED));
            if (sp.cooldown() != 0) out.add(line("Cooldown reduction: ", pct(sp.cooldown() * k), sp.cooldown() > 0 ? ChatFormatting.GREEN : ChatFormatting.RED));
        }

        if (r.damageDeal != 1.0) out.add(line("Damage dealt: ", x(r.damageDeal), r.damageDeal >= 1 ? ChatFormatting.GREEN : ChatFormatting.RED));
        if (st.canGlide()) out.add(line("Glide: ", "yes", ChatFormatting.GREEN));
        if (r.permissionKey != null) out.add(line("Unlock: ", "needs /races unlock (" + r.permissionKey + ")", ChatFormatting.YELLOW));

        if (!r.passives.isEmpty()) {
            out.add(Component.literal("Passives:").withStyle(ChatFormatting.LIGHT_PURPLE));
            for (String s : r.passives) out.add(Component.literal(" - " + s).withStyle(ChatFormatting.WHITE));
        }
        return out;
    }

    private static Component line(String label, String value, ChatFormatting color) {
        return Component.literal(label).withStyle(ChatFormatting.GRAY)
                .append(Component.literal(value).withStyle(color));
    }
}
