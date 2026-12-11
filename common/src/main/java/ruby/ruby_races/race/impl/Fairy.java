package ruby.ruby_races.race.impl;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Abilities;
import ruby.ruby_races.RaceConfig;
import ruby.ruby_races.race.PlayerData;
import ruby.ruby_races.race.Race;
import ruby.ruby_races.race.RaceStats;

/**
 * Fairy: tiny (x0.125), very fast and very fragile, with wings as an ability.
 *
 * Wings: Companion key 1 (Z) or /races fly toggles them. "On" gives vanilla creative-style flight (the
 * client's own flying physics, double-tap space to start/stop flying) with a faster flying speed. Only
 * actual flying costs anything: hunger exhaustion every tick (FAIRY_FLIGHT_EXHAUSTION), and flight stops
 * by itself once food drops to FAIRY_MIN_FOOD so the fairy can never starve to death by flying.
 *
 * Creative and spectator players keep their own flight: this race never takes it away. A scoreboard tag
 * marks players whose flight we granted, so a crash or restart mid-flight is cleaned up on the next join.
 */
public final class Fairy extends Race {
    public static final String TAG = "ruby_fairy_flight";
    private static final String WINGS = "fairy.wings";
    private static final float VANILLA_FLY_SPEED = 0.05f;

    public Fairy(String id, String name, RaceStats stats) { super(id, name, stats); }

    private static boolean wingsOut(PlayerData d) { return d.extra.containsKey(WINGS); }

    /** Companion key 1 (Z). */
    @Override
    public boolean onAbility(ServerPlayer p, PlayerData d, int slot) {
        if (slot != 1) return false;
        toggleFlight(p, d);
        return true;
    }

    public void toggleFlight(ServerPlayer p, PlayerData d) {
        if (wingsOut(d)) { foldWings(p, d, "Your wings fold away."); return; }

        if (p.isCreative() || p.isSpectator()) {
            say(p, "You can already fly.", ChatFormatting.YELLOW);
            return;
        }
        if (p.getFoodData().getFoodLevel() <= RaceConfig.fairyMinFood) {
            say(p, "You are too hungry to fly.", ChatFormatting.RED);
            return;
        }
        Abilities a = p.getAbilities();
        a.mayfly = true;
        a.flying = true;
        a.setFlyingSpeed((float) RaceConfig.fairyFlySpeed);
        p.onUpdateAbilities();
        p.addTag(TAG);
        d.extra.put(WINGS, Boolean.TRUE);
        say(p, "Wings out. Flying burns through your hunger.", ChatFormatting.LIGHT_PURPLE);
    }

    @Override
    public void onTickEnd(ServerPlayer p, PlayerData d) {
        if (!wingsOut(d)) return;
        Abilities a = p.getAbilities();

        // Something else took over (creative, /gamemode, another mod): stop tracking, touch nothing.
        if (p.isCreative() || p.isSpectator() || !a.mayfly) {
            d.extra.remove(WINGS);
            p.removeTag(TAG);
            return;
        }
        if (!a.flying) return; // wings out but standing on the ground: free

        if (p.getFoodData().getFoodLevel() <= RaceConfig.fairyMinFood) {
            foldWings(p, d, "You are too hungry to keep flying.");
            return;
        }
        p.causeFoodExhaustion((float) RaceConfig.fairyFlightExhaustion);
    }

    @Override public void onRespawn(ServerPlayer p, PlayerData d) { d.extra.remove(WINGS); }

    @Override public void onLeave(ServerPlayer p, PlayerData d) { if (wingsOut(d)) foldWings(p, d, null); }

    private static void foldWings(ServerPlayer p, PlayerData d, String message) {
        d.extra.remove(WINGS);
        restore(p);
        if (message != null) say(p, message, ChatFormatting.YELLOW);
    }

    /** Takes back exactly what this race granted. Creative and spectator flight is left alone. */
    private static void restore(ServerPlayer p) {
        Abilities a = p.getAbilities();
        if (!p.isCreative() && !p.isSpectator()) {
            a.mayfly = false;
            a.flying = false;
        }
        a.setFlyingSpeed(VANILLA_FLY_SPEED);
        p.onUpdateAbilities();
        p.removeTag(TAG);
    }

    /** On join: flight granted before a crash, restart or race switch while offline must not survive. */
    public static void cleanup(ServerPlayer p) {
        if (p.getTags().contains(TAG)) restore(p);
    }

    private static void say(ServerPlayer p, String text, ChatFormatting color) {
        p.displayClientMessage(Component.literal(text).withStyle(color), true);
    }
}
