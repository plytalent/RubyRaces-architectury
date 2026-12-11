package ruby.ruby_races.race.spell;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import ruby.ruby_races.compat.Compat;
import ruby.ruby_races.compat.IronsCompat;
import ruby.ruby_races.race.PlayerData;
import ruby.ruby_races.race.RaceManager;

import java.util.HashMap;
import java.util.Map;

/**
 * Casting bookkeeping for RaceSpell: cast time, cooldown, mana, interruption and feedback.
 *
 * Mana is Iron's own (read/written through IronsCompat; Iron's regen pulse syncs the bar to the client).
 * Cast time and cooldown are scaled with the same formula Iron's uses: base * (2 - softCap(attribute)), so Iron's gear,
 * race bonuses and the Eternal Amethyst (instant casting / x10 backlash) all apply. Cooldowns persist across relogging.
 * A cast is interrupted when the caster takes damage or presses the key again.
 */
public final class SpellCasting {
    private SpellCasting() {}

    private static final String KEY = "race_spell.state";

    private static final class State {
        final Map<String, Integer> cooldown = new HashMap<>(); // spell id -> ticks left
        RaceSpell casting;
        int castLeft, castTotal;
        float lastHealth;
    }

    private static State state(ServerPlayer p, PlayerData d) {
        return d.state(KEY, () -> {
            State s = new State();
            Map<String, Integer> saved = RaceManager.spellCooldowns(p.getUUID());
            if (saved != null) s.cooldown.putAll(saved);
            return s;
        });
    }

    /** Start (or cancel, if already casting) a spell of the player's race. spellId == null means the first one. */
    public static boolean cast(ServerPlayer p, PlayerData d, String spellId) {
        RaceSpell spell = find(d, spellId);
        if (spell == null) {
            say(p, "Your race has no " + (spellId == null ? "spell." : "spell called " + spellId + "."), ChatFormatting.RED);
            return false;
        }
        State s = state(p, d);
        if (s.casting != null) {
            s.casting = null;
            say(p, "Cast cancelled.", ChatFormatting.GRAY);
            return false;
        }
        if (!p.isAlive()) return false;
        boolean free = spell.free(p);
        int cd = s.cooldown.getOrDefault(spell.id(), 0);
        if (cd > 0 && !free) {
            say(p, spell.name() + " is on cooldown: " + fmt(cd), ChatFormatting.RED);
            return false;
        }
        String refusal = spell.check(p);
        if (refusal != null) {
            say(p, refusal, ChatFormatting.RED);
            return false;
        }
        if (!free && !hasMana(p, spell)) {
            say(p, "Not enough mana for " + spell.name() + " (" + spell.manaCost() + ").", ChatFormatting.AQUA);
            return false;
        }
        int total = scaled(spell.castTicks(), IronsCompat.attributeValue(p, "cast_time_reduction"));
        if (total <= 0) {
            finish(p, d, s, spell);
            return true;
        }
        s.casting = spell;
        s.castLeft = s.castTotal = total;
        s.lastHealth = p.getHealth();
        return true;
    }

    public static void tick(ServerPlayer p, PlayerData d) {
        if (d.race.raceSpells.isEmpty() && !d.extra.containsKey(KEY)) return;
        State s = state(p, d);

        if (!s.cooldown.isEmpty()) {
            s.cooldown.replaceAll((k, v) -> v - 1);
            s.cooldown.values().removeIf(v -> v <= 0);
        }
        RaceSpell spell = s.casting;
        if (spell == null) return;

        if (!p.isAlive() || !d.race.raceSpells.contains(spell)) { s.casting = null; return; }
        if (p.getHealth() < s.lastHealth) {
            s.casting = null;
            say(p, spell.name() + " interrupted!", ChatFormatting.RED);
            return;
        }
        s.lastHealth = p.getHealth();

        if (--s.castLeft <= 0) {
            finish(p, d, s, spell);
            return;
        }
        if (p.tickCount % 2 == 0) {
            ServerLevel lvl = Compat.level(p);
            lvl.sendParticles(ParticleTypes.PORTAL, p.getX(), p.getY() + 1.0, p.getZ(), 8, 0.5, 0.9, 0.5, 0.6);
        }
        if (p.tickCount % 5 == 0) {
            p.displayClientMessage(Component.literal(spell.name() + " " + fmt(s.castLeft))
                    .withStyle(ChatFormatting.DARK_PURPLE), true);
        }
    }

    /** Persist cooldowns (they must outlive a relog, or the cooldown could be skipped by reconnecting). */
    public static void onQuit(ServerPlayer p, PlayerData d) {
        Object o = d.extra.get(KEY);
        if (o instanceof State s) RaceManager.putSpellCooldowns(p.getUUID(), s.cooldown.isEmpty() ? null : new HashMap<>(s.cooldown));
    }

    private static void finish(ServerPlayer p, PlayerData d, State s, RaceSpell spell) {
        s.casting = null;
        boolean free = spell.free(p);
        if (!free && !hasMana(p, spell)) {
            say(p, "Not enough mana for " + spell.name() + " (" + spell.manaCost() + ").", ChatFormatting.AQUA);
            return;
        }
        if (!spell.cast(p, d)) return; // the spell explained itself; nothing is spent
        if (!free) IronsCompat.spendMana(p, spell.manaCost());
        s.cooldown.put(spell.id(), Math.max(1, scaled(spell.cooldownTicks(), IronsCompat.attributeValue(p, "cooldown_reduction"))));
    }

    private static boolean hasMana(ServerPlayer p, RaceSpell spell) {
        if (!IronsCompat.loaded() || spell.manaCost() <= 0) return true;
        float mana = IronsCompat.getMana(p);
        return mana < 0 || mana >= spell.manaCost(); // < 0: Iron's mana API unavailable, so do not block the spell
    }

    private static RaceSpell find(PlayerData d, String id) {
        if (d.race.raceSpells.isEmpty()) return null;
        if (id == null) return d.race.raceSpells.get(0);
        for (RaceSpell s : d.race.raceSpells) if (s.id().equalsIgnoreCase(id)) return s;
        return null;
    }

    /** Iron's formula for cooldown / (non-continuous) cast time: base * (2 - softCap(x)). */
    private static int scaled(int baseTicks, double x) {
        double soft = x <= 1.5 ? x : 2.0 - 0.25 / (x - 1.0);
        return (int) Math.max(0, baseTicks * (2.0 - soft));
    }

    public static String fmt(int ticks) {
        int secs = (ticks + 19) / 20;
        return secs >= 60 ? (secs / 60) + "m " + (secs % 60) + "s" : secs + "s";
    }

    private static void say(ServerPlayer p, String text, ChatFormatting color) {
        p.displayClientMessage(Component.literal(text).withStyle(color), true);
    }
}
