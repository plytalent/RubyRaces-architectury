package ruby.ruby_races.race.impl.ruby_character;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import ruby.ruby_races.RaceConfig;
import ruby.ruby_races.RubyRaces;
import ruby.ruby_races.compat.Compat;
import ruby.ruby_races.compat.IronsCompat;
import ruby.ruby_races.race.PlayerData;
import ruby.ruby_races.race.Race;
import ruby.ruby_races.race.RaceManager;

/**
 * The Eternal Amethyst: Ruby's charge-based Iron's Spells 'n Spellbooks mode (Race: Ruby, Grand Alchemical Artificer).
 *
 * ACTIVE (drains charge, 100% -> 0% over AMETHYST_MAX_SECONDS):
 *   instant casting, effectively infinite mana, cooldown reduction at its cap, +100% spell power.
 * BACKLASH (starts when the mode ends, however it ends):
 *   snail casting (x10 cast time), mana regeneration 0.001%, every spell cooldown x10.
 *   Length = AMETHYST_DEBUFF_BASE_SECONDS (60) + AMETHYST_DEBUFF_PER_SECOND (10) seconds for every second spent in the mode.
 * CHARGE: does not start to regenerate until the backlash is completely gone. A charge that hit 0% is "exhausted"
 *   (like Cipher): the mode stays locked until the charge is back to 100%.
 * WRATH: when a party member (same scoreboard team) dies, the mode starts by itself, ignores the backlash and
 *   exhaustion locks (it still needs charge > 0), and cannot be switched off until the charge is spent.
 *
 * How the numbers map onto Iron's formulas (cooldown and non-continuous cast time are both 2 - softCap(x)):
 *   x = 100 (attribute cap)  -> x0.0025 cooldown / cast time;   x = -8 -> x10.
 *   mana_regen = 100 (cap)   -> a full refill every 10 ticks;   mana_regen = 0.00001 -> 0.001%.
 * Everything is attribute modifiers, so there is no compile dependency on Iron's.
 */
public final class EternalAmethyst {
    private static final String KEY = "amethyst.state";
    private static final int TPS = 20;
    private static final int NONE = 0, BOOST = 1, BACKLASH = 2;

    private static final ResourceLocation CAST_ID = Compat.id("amethyst_cast_time");
    private static final ResourceLocation REGEN_ID = Compat.id("amethyst_mana_regen");
    private static final ResourceLocation COOLDOWN_ID = Compat.id("amethyst_cooldown");
    private static final ResourceLocation POWER_ID = Compat.id("amethyst_power");

    /** Attribute caps / targets (see class comment). Modifiers are ADD_MULTIPLIED_BASE on a base of 1.0, hence the "- 1". */
    private static final double BOOST_VALUE = 100.0;
    private static final double SLOW_VALUE = -8.0;
    private static final double REGEN_FLOOR = 0.00001;

    private static final class State {
        double charge = 100.0;        // percent
        boolean active, wrathful, exhausted;
        int activeTicks;              // ticks spent in the current activation
        int debuffTicks, debuffTotal; // backlash left / length it started with
        int applied = -1;             // which attribute set is on the player (-1 = unknown, forces a re-apply)
        int saveTick;
        ServerBossEvent bar;
    }

    private final Race owner;

    public EternalAmethyst(Race owner) { this.owner = owner; }

    private static boolean available() {
        return RubyRaces.ironsSpellIntergation && RaceConfig.amethystEnabled;
    }

    private State state(ServerPlayer p, PlayerData d) {
        return d.state(KEY, () -> load(p));
    }

    // ---- persistence (survives relogging and race switching: a backlash that a relog clears would be pointless) ----

    private static State load(ServerPlayer p) {
        State s = new State();
        RaceManager.AmethystSave a = RaceManager.amethyst(p.getUUID());
        if (a != null) {
            s.charge = Math.max(0, Math.min(100, a.charge));
            s.exhausted = a.exhausted;
            s.debuffTicks = Math.max(0, a.debuffTicks);
            s.debuffTotal = Math.max(s.debuffTicks, a.debuffTotal);
        }
        return s;
    }

    private static void save(ServerPlayer p, State s) {
        if (s.debuffTicks <= 0 && s.charge >= 100.0 && !s.exhausted) {
            RaceManager.putAmethyst(p.getUUID(), null);
            return;
        }
        RaceManager.AmethystSave a = new RaceManager.AmethystSave();
        a.charge = s.charge;
        a.exhausted = s.exhausted;
        a.debuffTicks = s.debuffTicks;
        a.debuffTotal = s.debuffTotal;
        RaceManager.putAmethyst(p.getUUID(), a);
    }

    // ---- hooks ---------------------------------------------------------------------------------------------

    public void tick(ServerPlayer p, PlayerData d) {
        State s = state(p, d);
        if (!available()) {
            if (s.applied != NONE) { clearModifiers(p); s.applied = NONE; }
            if (s.bar != null) { s.bar.removeAllPlayers(); s.bar = null; }
            return;
        }

        if (s.active) {
            s.activeTicks++;
            s.charge -= 100.0 / (Math.max(1, RaceConfig.amethystMaxSeconds) * (double) TPS);
            if (s.charge <= 0.0) {
                s.charge = 0.0;
                s.exhausted = true;
                end(p, s, "Your charge is spent.");
            }
        } else if (s.debuffTicks > 0) {
            s.debuffTicks--;                       // charge stays frozen until the backlash is gone
        } else if (s.charge < 100.0) {
            s.charge = Math.min(100.0, s.charge + 100.0 / (Math.max(1, RaceConfig.amethystRechargeSeconds) * (double) TPS));
            if (s.charge >= 100.0) s.exhausted = false;
        }

        applyModifiers(p, s);
        updateBar(p, s);
        if (++s.saveTick >= TPS) { s.saveTick = 0; save(p, s); }
    }

    /** Toggle from the Companion key / command. */
    public boolean toggle(ServerPlayer p, PlayerData d) {
        if (!available()) {
            say(p, "The Eternal Amethyst needs Iron's Spells 'n Spellbooks (and AMETHYST_ENABLED).", ChatFormatting.RED);
            return false;
        }
        State s = state(p, d);
        if (s.active) {
            if (s.wrathful) {
                say(p, "Wrath burns until your charge is spent.", ChatFormatting.DARK_RED);
                return false;
            }
            end(p, s, "You let the Amethyst go.");
            return true;
        }
        if (s.exhausted) {
            say(p, "Exhausted: the Amethyst stays dark until the charge is back to 100%.", ChatFormatting.YELLOW);
            return false;
        }
        if (s.debuffTicks > 0) {
            say(p, "The backlash has " + fmt(s.debuffTicks) + " left.", ChatFormatting.RED);
            return false;
        }
        if (s.charge <= 0.0) return false;
        start(p, s, false);
        return true;
    }

    /** A party member died. Ignores the backlash/exhaustion locks but needs some charge left. */
    public void wrath(ServerPlayer p, PlayerData d) {
        if (!available() || !RaceConfig.amethystWrathEnabled) return;
        State s = state(p, d);
        if (s.active) { s.wrathful = true; return; }
        if (s.charge <= 0.0) {
            say(p, "A friend has fallen, but the Amethyst has nothing left to burn.", ChatFormatting.DARK_PURPLE);
            return;
        }
        s.exhausted = false;
        start(p, s, true);
    }

    public void onRespawn(ServerPlayer p, PlayerData d) {
        State s = state(p, d);
        s.applied = -1; // new player entity: its modifiers are gone
        if (s.active) end(p, s, "You fell.");
        applyModifiers(p, s);
    }

    public void onLeave(ServerPlayer p, PlayerData d) {
        Object o = d.extra.remove(KEY);
        if (!(o instanceof State s)) return;
        if (s.active) end(p, s, "");
        save(p, s);
        clearModifiers(p);
        if (s.bar != null) s.bar.removeAllPlayers();
    }

    public void onQuit(ServerPlayer p, PlayerData d) {
        Object o = d.extra.get(KEY);
        if (!(o instanceof State s)) return;
        if (s.active) end(p, s, "");
        save(p, s);
        if (s.bar != null) s.bar.removeAllPlayers();
    }

    /** Player died: wrath for every Amethyst-wielding player on the same scoreboard team. */
    public static void onPlayerDeath(ServerPlayer dead) {
        if (!RaceConfig.amethystWrathEnabled || !RubyRaces.ironsSpellIntergation) return;
        MinecraftServer server = dead.getServer();
        if (server == null) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p == dead || !p.isAlive()) continue;
            PlayerData d = RaceManager.data(p);
            if (d == null || !(d.race instanceof CrystalsArtificer a)) continue;
            if (!Compat.sameTeam(dead, p)) continue;
            a.amethyst().wrath(p, d);
        }
    }

    // ---- mode changes --------------------------------------------------------------------------------------

    private static void start(ServerPlayer p, State s, boolean wrath) {
        s.active = true;
        s.wrathful = wrath;
        s.activeTicks = 0;
        say(p, wrath ? "A friend has fallen. The Eternal Amethyst burns in wrath!"
                     : "The Eternal Amethyst awakens.",
                wrath ? ChatFormatting.DARK_RED : ChatFormatting.LIGHT_PURPLE);
    }

    /** Ends the mode (manual, charge spent, death) and starts the backlash proportional to the time spent in it. */
    private static void end(ServerPlayer p, State s, String why) {
        int add = (int) Math.min(Integer.MAX_VALUE / 4.0,
                RaceConfig.amethystDebuffBaseSeconds * (double) TPS + s.activeTicks * RaceConfig.amethystDebuffPerSecond);
        s.debuffTicks += add;
        s.debuffTotal = s.debuffTicks;
        s.active = false;
        s.wrathful = false;
        s.activeTicks = 0;
        if (!why.isEmpty()) {
            say(p, why + " Backlash: " + fmt(s.debuffTicks) + " of crippled casting, no mana and no charge recovery.",
                    ChatFormatting.RED);
        }
    }

    // ---- Iron's attributes -----------------------------------------------------------------------------------

    private void applyModifiers(ServerPlayer p, State s) {
        int phase = s.active ? BOOST : s.debuffTicks > 0 ? BACKLASH : NONE;
        if (phase == s.applied) return;
        s.applied = phase;
        // The race's own cooldown bonus is another additive modifier on the same attribute; subtract it so the
        // total lands exactly on the target value.
        double raceCd = RaceConfig.ironsSpellsEnabled ? owner.spells.cooldown() * RaceConfig.ironsSpellsScale : 0.0;
        switch (phase) {
            case BOOST -> {
                IronsCompat.modifier(p, "cast_time_reduction", CAST_ID, BOOST_VALUE - 1.0);
                IronsCompat.modifier(p, "mana_regen", REGEN_ID, BOOST_VALUE - 1.0);
                IronsCompat.modifier(p, "cooldown_reduction", COOLDOWN_ID, BOOST_VALUE - 1.0 - raceCd);
                IronsCompat.modifier(p, "spell_power", POWER_ID, 1.0);
            }
            case BACKLASH -> {
                IronsCompat.modifier(p, "cast_time_reduction", CAST_ID, SLOW_VALUE - 1.0);
                IronsCompat.modifier(p, "mana_regen", REGEN_ID, REGEN_FLOOR - 1.0);
                IronsCompat.modifier(p, "cooldown_reduction", COOLDOWN_ID, SLOW_VALUE - 1.0 - raceCd);
                IronsCompat.modifier(p, "spell_power", POWER_ID, 0.0);
            }
            default -> clearModifiers(p);
        }
    }

    private static void clearModifiers(ServerPlayer p) {
        IronsCompat.modifier(p, "cast_time_reduction", CAST_ID, 0);
        IronsCompat.modifier(p, "mana_regen", REGEN_ID, 0);
        IronsCompat.modifier(p, "cooldown_reduction", COOLDOWN_ID, 0);
        IronsCompat.modifier(p, "spell_power", POWER_ID, 0);
    }

    // ---- HUD -----------------------------------------------------------------------------------------------------

    private static void updateBar(ServerPlayer p, State s) {
        if (s.bar == null) {
            s.bar = new ServerBossEvent(Component.literal("Eternal Amethyst"),
                    BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.NOTCHED_10);
        }
        if (!s.bar.getPlayers().contains(p)) { // respawning makes a new ServerPlayer
            s.bar.removeAllPlayers();
            s.bar.addPlayer(p);
        }

        int charge = (int) Math.round(s.charge);
        double progress = s.charge / 100.0;
        BossEvent.BossBarColor color;
        String label;
        if (s.active) {
            int pending = (int) (RaceConfig.amethystDebuffBaseSeconds * TPS + s.activeTicks * RaceConfig.amethystDebuffPerSecond);
            color = s.wrathful ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.PURPLE;
            label = (s.wrathful ? "Wrathful Amethyst" : "Eternal Amethyst") + " - Charge " + charge + "% - backlash would be " + fmt(pending);
        } else if (s.debuffTicks > 0) {
            progress = s.debuffTotal > 0 ? s.debuffTicks / (double) s.debuffTotal : 0.0;
            color = BossEvent.BossBarColor.RED;
            label = "Amethyst Backlash - " + fmt(s.debuffTicks) + " left, charge frozen at " + charge + "%";
        } else if (s.exhausted) {
            color = BossEvent.BossBarColor.YELLOW;
            label = "Amethyst exhausted - Charge " + charge + "%, recharging to 100%";
        } else if (charge < 100) {
            color = BossEvent.BossBarColor.GREEN;
            label = "Amethyst - Charge " + charge + "% - Recharging";
        } else {
            color = BossEvent.BossBarColor.GREEN;
            label = "Amethyst - Charge 100% - Ready";
        }
        s.bar.setProgress((float) (Math.round(Math.max(0, Math.min(1, progress)) * 100.0) / 100.0));
        s.bar.setColor(color);
        s.bar.setName(Component.literal(label).withStyle(ChatFormatting.WHITE));
    }

    private static String fmt(int ticks) {
        int secs = (ticks + TPS - 1) / TPS;
        return (secs / 60) + ":" + String.format("%02d", secs % 60);
    }

    private static void say(ServerPlayer p, String text, ChatFormatting color) {
        p.sendSystemMessage(Component.literal(text).withStyle(color));
    }
}
