package ruby.ruby_races.race;

import net.minecraft.server.level.ServerPlayer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;

/**
 * A race is now a plain object instead of a class full of static methods found by reflection.
 * Override only the hooks a race needs. Damage hooks return the new damage amount.
 */
public class Race {
    public final String id;
    public final String name;
    public final RaceStats stats;

    /** Not shown in the selector (phase 3) but still settable by command. */
    public boolean hidden = false;
    /** Race may use the companion-assisted Quake movement (phase 4). */
    public boolean quakeMovement = false;
    /** This race is locked unless the player has announced the RubyRaces Companion client. */
    public boolean requiresCompanion = false;
    /** Outgoing-damage multiplier for races that scale it (DamageDeal_MULTIPLIER). */
    public double damageDeal = 1.0;
    /** Villager trade discount. Declared by the plugin's Foxians but never read anywhere. */
    public double tradeDiscount = 0.0;
    public ArrayList<Class< ? extends Mob>> shouldFlee = new ArrayList<>();

    /**
     * Permission group needed to pick this race. The plugin used Bukkit nodes
     * (ruby.Ruby_Races_System.allow_<key>); here an op, or a player unlocked with /races unlock, qualifies.
     */
    public String permissionKey = null;

    /** What this race takes from blunt / pierce / slash hits (3-point budget, see DamageProfile). */
    public DamageProfile profile = DamageProfile.NEUTRAL;

    /** Iron's Spells 'n Spellbooks bonuses (max mana, spell power, cooldown reduction). Only applied if that mod is loaded. */
    public SpellStats spells = SpellStats.NONE;

    /** Server-side spells only this race can cast (see RaceSpell / SpellCasting). */
    public final java.util.List<ruby.ruby_races.race.spell.RaceSpell> raceSpells = new java.util.ArrayList<>();

    /** Player-facing passive descriptions, shown on the race info page. Keep in step with the behaviour. */
    public final List<String> passives = new ArrayList<>();

    public Race profile(DamageProfile p) { this.profile = p; return this; }
    public Race addSpell(ruby.ruby_races.race.spell.RaceSpell spell) { raceSpells.add(spell); return this; }
    /** @param mana +fraction of max mana, @param power +fraction of spell power, @param cooldown fraction of cooldown removed */
    public Race spells(double mana, double power, double cooldown) { this.spells = new SpellStats(mana, power, cooldown); return this; }
    public Race passive(String text) { this.passives.add(text); return this; }
    public Race scareMob(Class<? extends Mob> mob) { this.shouldFlee.add(mob); return this; }

    public Race locked(String key) { this.permissionKey = key; return this; }
    public Race hidden() { this.hidden = true; return this; }
    public Race quake() { this.quakeMovement = true; this.requiresCompanion = true; return this; }
    public Race companionRequired() { this.requiresCompanion = true; return this; }
    public Race damageDeal(double v) { this.damageDeal = v; return this; }
    public Race tradeDiscount(double v) { this.tradeDiscount = v; return this; }
    public boolean shouldMobFlee(Class<? extends Mob> mob){return this.shouldFlee.contains(mob.getClass());}

    public Race(String id, String name, RaceStats stats) {
        this.id = id;
        this.name = name;
        this.stats = stats;
    }

    public void onTickStart(ServerPlayer p, PlayerData d) {}
    public void onTickEnd(ServerPlayer p, PlayerData d) {}
    public void onRespawn(ServerPlayer p, PlayerData d) {}
    public void onSave() {}
    /** The player is disconnecting (state that must outlive the session can be written here). */
    public void onQuit(ServerPlayer p, PlayerData d) {}

    /** True for races that own crafting stations (their hotbar output is cleaned up for everyone else). */
    public boolean ownsStations() { return false; }

    /** Called when the player switches away from this race (remove race-owned items, etc.). */
    public void onLeave(ServerPlayer p, PlayerData d) {}

    /** Victim-side hook, runs only for player-vs-player hits (matches the plugin). */
    public float onDamaged(ServerPlayer victim, PlayerData d, DamageSource src, float amount) { return amount; }

    /** Right-click with an item in the air. Return true if the race consumed the use. */
    public boolean onUseItem(ServerPlayer p, PlayerData d, ItemStack stack) { return false; }

    /**
     * Companion ability key (slot 1 = Z, 2 = X, 3 = C by default). Called on the server thread for players
     * whose client announced the "ability" feature. Return true if the race handled the slot.
     */
    public boolean onAbility(ServerPlayer p, PlayerData d, int slot) { return false; }

    /**
     * A key went down (up == false) or was released (up == true), reported by the Companion on the separate key
     * channel (ruby_races:key; needs feature "keys"). Every key the client detects arrives here, whether or not it is one
     * of the mod's own bindings. The ability channel and the input channel are unchanged and independent of this.
     * A release is only delivered for a key whose press was delivered, and held keys are released automatically on
     * death, race change and disconnect, so a race never sees a stuck key.
     */
    public void onKeyPress(ServerPlayer p, PlayerData d, Key key, boolean up) {}

    /** Attacker-side hook. */
    public float onAttackLanded(ServerPlayer attacker, PlayerData d, LivingEntity target, DamageSource src, float amount) { return amount; }
}
