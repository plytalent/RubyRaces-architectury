package ruby.ruby_races.race;

import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Phantom;
import ruby.ruby_races.race.impl.ruby_character.AbandonedGodDaughter;
import ruby.ruby_races.race.impl.hsr.Borisin;
import ruby.ruby_races.race.impl.hsr.chrysosheirs.Castorice;
import ruby.ruby_races.race.impl.hsr.chrysosheirs.Cipher;
import ruby.ruby_races.race.impl.Celestial;
import ruby.ruby_races.race.impl.ruby_character.CrystalsArtificer;
import ruby.ruby_races.race.impl.DamageDealRace;
import ruby.ruby_races.race.impl.Dragon;
import ruby.ruby_races.race.impl.Elytrian;
import ruby.ruby_races.race.impl.Fairy;
import ruby.ruby_races.race.impl.hsr.LifeFormOven;
import ruby.ruby_races.race.impl.LifestealRace;
import ruby.ruby_races.race.impl.MissPinkElf;
import ruby.ruby_races.race.impl.SeedEater;
import ruby.ruby_races.race.impl.Siren;
import ruby.ruby_races.race.impl.Wolf;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Race registry. Multipliers are copied from the plugin's static fields
 * (MAX_HP / FALL_DAMAGE / SPEED / SCALE, CAN_GLIDE). Hooks live in race/impl.
 * Still to come: GUIs (phase 3), glide / Quake / scoreboard / companion (phase 4).
 */
public final class Races {
    private static final Map<String, Race> BY_ID = new LinkedHashMap<>();
    public static final String DEFAULT_ID = "human";

    private Races() {}

    public static Race get(String id) { return id == null ? null : BY_ID.get(id); }
    public static Race defaultRace() { return BY_ID.get(DEFAULT_ID); }
    public static Collection<Race> all() { return BY_ID.values(); }

    public static void reg(Race r) {
        if (BY_ID.putIfAbsent(r.id, r) != null) throw new IllegalStateException("Duplicate race id " + r.id);
    }

    private static RaceStats s(double hp, double fall, double speed, double scale) {
        return RaceStats.of(hp, fall, speed, scale);
    }

    private static DamageProfile dp(Double blunt, Double pierce, Double slash) {
        return DamageProfile.balanced(blunt, pierce, slash);
    }

    public static void registerAll() {
        BY_ID.clear();

        // Passive texts are shown on the race info page: keep them in step with the code in race/impl.
        // Damage profiles are blunt / pierce / slash with a 3.0 point budget; null = share what is left.

        // ---- plain / stat-only ------------------------------------------------------------
        reg(new Race("human", "Human", s(1, 1, 1, 1)));
        reg(new Race("bunny", "Bunny", s(1, 1, 1, 1)).quake()
                .passive("Quake movement: air-strafe and bunny-hop (needs key input)."));
        reg(new Fairy("fairy", "Fairy", s(0.15, 0.1, 1.6, 0.125))
                .spells(0.5, 0.1, 0.1)
                .passive("Tiny and fragile: only 3 health (1.5 hearts), but very fast.")
                .passive("Wings: Companion key Z or /races fly toggles flight. Flying burns through your hunger and stops when you are nearly starving."));
        reg(new Race("neko", "Neko", s(0.8, 0.1, 1.125, 0.8))
                .passive("Creepers And Phantoms keep their distance from you and never target you.")
                .scareMob(Creeper.class).scareMob(Phantom.class)
        );
        reg(new Elytrian("elytrian", "Elytrian", s(1, 1, 1, 1).glide())
                .passive("Glide: press space in mid-air, no item needed. Fireworks boost you.")
                .passive("Landing, water or riding ends the glide."));
        reg(new Race("ruby_character_the_silent_euphoria_and_sorrow",
                "The One Who Laughs And The Composer of the Night", s(0.5, 0.55, 1.5, 0.4861111789))
                .locked("ruby_character"));

        // ---- with behaviour ------------------------------------------------------------------
        reg(new SeedEater("bird", "Bird", s(0.9, 0.9, 0.95, 0.9))
                .passive("Right-click seeds to eat them (+0.25 saturation each)."));
        reg(new SeedEater("parrot", "Parrot", s(0.9, 0.9, 0.95, 0.35))
                .passive("Right-click seeds to eat them (+0.25 saturation each)."));
        reg(new Dragon("dragon", "Dragon", s(1.2, 1.1, 0.8, 1.2))
                .spells(0.25, 0.15, -0.05)
                .profile(dp(0.25, 2.0, 0.75))
                .passive("Takes only 10% of fire and lava damage."));
        reg(new Celestial("celestial", "Celestial", s(1.1, 0.6, 1.25, 1.0))
                .spells(0.5, 0.15, 0.1)
                .profile(dp(0.5, 1.25, 1.25))
                .passive("Teleports away from incoming projectiles (15 s cooldown).")
                .passive("Takes x2.5 Wither damage."));
        reg(new Siren("siren", "Siren", s(1, 1, 1, 1))
                .spells(0.25, 0.05, 0.05)
                .passive("In water: Dolphin's Grace II, Conduit Power, air refills.")
                .passive("On land: Slowness II, Mining Fatigue II, and you slowly suffocate (Respiration helps)."));
        reg(new Wolf("wolf", "Werewolf", s(1, 1, 1, 1))
                .passive("At night: Resistance III, Speed II, Strength II, Regeneration I."));
        reg(new LifestealRace("kitsune", "Kitsune", s(0.5, 0.9, 1.25, 0.28), 0.25)
                .spells(0.25, 0.15, 0.1)
                .passive("Your hits become magic damage and heal you for 25% of the damage dealt."));
        reg(new Borisin("hybrid_foxian_borisin", "Hybrid Foxian Borisin", s(0.4, 0.8, 1.35, 0.125))
                .passive("Always Resistance III, Speed I, Strength I, Regeneration II.")
                .passive("Your hits become magic damage and heal you for 50% of the damage dealt.")
                .locked("hybrid_foxian_borisin"));
        reg(new Race("fluffy_neko", "Fluffy Neko", s(0.85, 0.05, 1.115, 0.9))
                .profile(DamageProfile.flat(0.5))
                .locked("fluffy_neko"));

        reg(new MissPinkElf("elysian", "Miss Pink Elf", s(0.75, 0.01, 1.125, 1))
                .spells(0.5, 0.1, 0.1)
                .profile(DamageProfile.flat(0.5))
                .passive("Elysian Void Storage: a private 54-slot storage (/races storage).")
                .passive("Companion key Z (ability 1): opens the Void Storage.")
                .locked("elysian"));

        // Foxians: hidden; trade discount is declared by the plugin but never used.
        reg(new DamageDealRace("hsr_foxian_jack_of_all_trade", "Foxian[Jack Of All Trade]", s(0.5, 0.9, 1.1, 1), 1.1)
                .tradeDiscount(0.1).passive("Deals x1.10 damage.").hidden());
        reg(new DamageDealRace("hsr_foxiancombat", "Foxian[Combat]", s(0.5, 0.9, 1.1, 1), 1.25)
                .tradeDiscount(0.01).passive("Deals x1.25 damage.").hidden());
        reg(new DamageDealRace("hsr_foxiantrade", "Foxian[Trade]", s(0.5, 0.9, 1.1, 1), 1.05)
                .tradeDiscount(0.5).passive("Deals x1.05 damage.").hidden());

        // LifeForm Oven: the base class has no id in the plugin, only these two are real races.
        reg(new LifeFormOven("hsr_lifeformoven_luckysnack", "LifeForm Oven[Lucky Snack]", s(2, 1.25, 0.1, 0.5))
                .profile(dp(0.75, 0.25, 2.0))
                .passive("Deals only 10% damage."));
        reg(new LifeFormOven("hsr_lifeformoven_troublemaker", "LifeForm Oven[Troublemaker]", s(1.9, 1.15, 0.1, 0.5))
                .profile(dp(0.75, 0.25, 2.0))
                .passive("Deals only 10% damage."));

        reg(new Castorice("hsr_chrysosheirs_castorice", "Castorice", s(1.25, 0.5, 0.9, 0.9))
                .spells(0.5, 0.2, 0.05)
                .passive("Hand of Shadow: Everything within 2.5 blocks takes damage equal to 10% of its maximum health every 8 ticks.")
                .passive("Warns players who come within 3.5 blocks.")
                .passive("[WIP]Sanctuary of Mooncocoon: Upon receiving a killing blow, enters Mooncocoon instead of dying."));

        reg(new Cipher("hsr_chrysosheirs_cipher", "Cifera", s(0.75, 1.0, 1.35, 0.9))
                .passive("Zagreus's Blessing (Partial): Enter a state of heightened speed and evasion.")
                .passive("Zagreus's Blessing (Full): Unleash the Blessing at its fullest.")
                .passive("Exhaustion: When Charge is depleted, the Blessing cannot be restored until fully replenished. [Perception Speed: WIP]")
                .passive("Charge bar: a bar at the top of the screen shows your Charge from 0 to 100% (starts full)."));

        reg(new CrystalsArtificer("ruby_characters_alchemist_and_artificer_fox", "Ruby, Grand Alchemical Artificer",
                s(0.75, 1.5, 1.5, 0.58352))
                .spells(1.0, 0.25, 0.2)
                .passive("Your hits become magic damage and heal you for 50% of the damage dealt.")
                .passive("Alchemy, Cookery and Armory stations (/races station <type>).")
                .addSpell(new ruby.ruby_races.race.spell.DimensionalTravel())
                .passive("Companion keys: Z Alchemy, X Cookery, C Armory station, V The Eternal Amethyst (sneak + V: Dreamland), G your race spell.")
                .passive("Dimensional Travel (eldritch spell, G or /races cast): Overworld -> Dimensional World -> Overworld. Opens a temporary ONE-WAY portal to the flat Dimensional World, where distances are compressed by a random 5:1 to 30:1 ratio (real = dimensional x ratio). Anyone can walk through; the way back is another cast from inside (free: no mana, ignores the cooldown), landing at dimensional position x a fresh random ratio. Costs mana and has a cooldown; both follow your Iron's spell attributes.")
                .passive("Dreamland (sneak + V or /races dreamland): your own tiny pocket dimension (a free 3x3 chunk build area, always noon) that stays loaded and ticking while you are away. A strip of three chunks on its north side: pink = OUTPUT chests (items go to the container you linked with /races dreamland link output <id>, otherwise into your inventory while online), yellow = lobby with the route controller lectern (right-click it to list your routes), green = INPUT chests (filled from the container linked with /races dreamland link input <id>, or by /races dreamland send <id>). Make more channels with /races dreamland add|link input|output <id>.")
                .passive("The Eternal Amethyst (/races amethyst, needs Iron's Spellbooks): instant casting, effectively infinite mana, cooldowns at their cap and +100% spell power while your charge lasts.")
                .passive("Amethyst backlash: when it ends, casting crawls (x10), mana barely regenerates (0.001%) and every cooldown is x10. It lasts 1 minute plus 10 seconds for every second you stayed in the mode, and your charge does not recover until it is gone. Exhausting the charge locks it until 100%.")
                .passive("Wrath: if a party member (same scoreboard team) dies, the Amethyst ignites by itself, ignores the locks and burns until your charge is spent.")
                .hidden().locked("ruby_character"));

        reg(new AbandonedGodDaughter("ruby_character_abandoned_god_daughter", "Abandoned God Daughter",
                s(0.5, 0.55, 1.5, 0.4861111789))
                .spells(1.0, 0.25, 0.2)
                .passive("The darker it is, the stronger you get (Regeneration, Resistance, Strength, Speed, Haste).")
                .passive("Your hits become magic damage and heal you for 25% of the damage dealt.")
                .passive("Six-slot Alchemy station (/races station alchemy).")
                .passive("Companion key Z (ability 1): opens the Alchemy station.")
                .hidden().locked("ruby_character"));
    }
}
