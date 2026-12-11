package ruby.ruby_races.compat;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import ruby.ruby_races.RaceConfig;
import ruby.ruby_races.RubyRaces;
import ruby.ruby_races.race.Race;
import ruby.ruby_races.race.SpellStats;

import java.util.Optional;

/**
 * Iron's Spells 'n Spellbooks integration with no compile-time dependency: its attributes are looked up by id in the
 * attribute registry, so this compiles and runs with or without the mod, on either loader.
 *
 * Attribute ids (all in the irons_spellbooks namespace): max_mana (base 100), spell_power (base 1.0) and
 * cooldown_reduction (base 1.0; Iron's computes cooldown = base * (2 - value), so +0.25 = 25% shorter cooldowns).
 * Race bonuses are ADD_MULTIPLIED_BASE modifiers, the same operation Iron's own armor and curios use, so they stack
 * additively with gear instead of overriding it.
 */
public final class IronsCompat {
    private IronsCompat() {}

    private static final String NS = "irons_spellbooks";
    private static final ResourceLocation MANA_MOD = Compat.id("irons_max_mana");
    private static final ResourceLocation POWER_MOD = Compat.id("irons_spell_power");
    private static final ResourceLocation COOLDOWN_MOD = Compat.id("irons_cooldown_reduction");

    private static Holder<Attribute> attribute(String path) {
        Optional<? extends Holder<Attribute>> h = BuiltInRegistries.ATTRIBUTE.getHolder(ResourceLocation.fromNamespaceAndPath(NS, path));
        return h.orElse(null);
    }

    /** Idempotent: removes our three modifiers, then re-adds them from the race's SpellStats (scaled by config). */
    public static void apply(ServerPlayer p, Race race) {
        if (!RubyRaces.ironsSpellIntergation) return;
        SpellStats st = RaceConfig.ironsSpellsEnabled ? race.spells : SpellStats.NONE;
        double k = RaceConfig.ironsSpellsScale;
        set(p, "max_mana", MANA_MOD, st.mana() * k);
        set(p, "spell_power", POWER_MOD, st.power() * k);
        set(p, "cooldown_reduction", COOLDOWN_MOD, st.cooldown() * k);
    }

    public static boolean loaded() { return RubyRaces.ironsSpellIntergation; }

    /** Current value of an irons_spellbooks attribute on the player; 1.0 (the neutral base) when Iron's is absent. */
    public static double attributeValue(ServerPlayer p, String attrPath) {
        if (!RubyRaces.ironsSpellIntergation) return 1.0;
        Holder<Attribute> attr = attribute(attrPath);
        if (attr == null) return 1.0;
        AttributeInstance inst = p.getAttribute(attr);
        return inst == null ? 1.0 : inst.getValue();
    }

    // MagicData is reached by reflection so there is still no compile dependency on Iron's.
    private static java.lang.reflect.Method GET_MAGIC, GET_MANA, SET_MANA;
    private static boolean magicTried;

    private static Object magic(ServerPlayer p) {
        if (!magicTried) {
            magicTried = true;
            try {
                Class<?> c = Class.forName("io.redspace.ironsspellbooks.api.magic.MagicData");
                GET_MAGIC = c.getMethod("getPlayerMagicData", net.minecraft.world.entity.LivingEntity.class);
                GET_MANA = c.getMethod("getMana");
                SET_MANA = c.getMethod("setMana", float.class);
            } catch (Throwable t) {
                RubyRaces.LOG.warn("Iron's MagicData not reachable, race spells will not use mana: {}", t.toString());
                GET_MAGIC = null;
            }
        }
        try {
            return GET_MAGIC == null ? null : GET_MAGIC.invoke(null, p);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Current Iron's mana, or -1 if unavailable. */
    public static float getMana(ServerPlayer p) {
        Object m = magic(p);
        if (m == null || GET_MANA == null) return -1f;
        try { return (float) GET_MANA.invoke(m); } catch (Throwable t) { return -1f; }
    }

    /** Spends mana (never below 0). The next Iron's regen pulse syncs the bar to the client. */
    public static void spendMana(ServerPlayer p, float amount) {
        if (amount <= 0) return;
        Object m = magic(p);
        if (m == null || SET_MANA == null || GET_MANA == null) return;
        try {
            float now = (float) GET_MANA.invoke(m);
            SET_MANA.invoke(m, Math.max(0f, now - amount));
        } catch (Throwable ignored) {}
    }

    /** Sets (amount != 0) or removes (amount == 0) one ADD_MULTIPLIED_BASE modifier on an irons_spellbooks attribute. */
    public static void modifier(ServerPlayer p, String attrPath, ResourceLocation modId, double amount) {
        if (!RubyRaces.ironsSpellIntergation) return;
        set(p, attrPath, modId, amount);
    }

    private static void set(ServerPlayer p, String attrPath, ResourceLocation modId, double amount) {
        Holder<Attribute> attr = attribute(attrPath);
        if (attr == null) return; // attribute renamed or mod not fully loaded: skip rather than crash
        AttributeInstance inst = p.getAttribute(attr);
        if (inst == null) return;
        inst.removeModifier(modId);
        if (amount != 0) {
            inst.addOrReplacePermanentModifier(new AttributeModifier(modId, amount, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        }
    }
}
