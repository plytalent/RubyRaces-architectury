package ruby.ruby_races;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.architectury.platform.Platform;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/** Replaces config.yml. Stored at config/ruby_races.json. Redis support was dropped. */
public final class RaceConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** TF2 model: damage% of max HP = coefficient * (speed / divisor), speed in Hammer units/s. */
    public static double fallCoefficient = 5d;
    public static double fallDivisor = 300d;
    /** No fall damage at or below this speed (TF2: 650 Hammer units/s, about 12.4 blocks/s). */
    public static double fallSafeSpeed = 650d;
    /** Random spread, 0.2 = +-20% like TF2's default. 0 disables it. */
    public static double fallVariance = 0.2d;
    /** Number of ticks in the rolling fall-velocity window. */
    public static int sampleWindow = 8;
    /** Master toggle for the custom damage pipeline (was Enabled_Fall_Damage). */
    public static boolean enabledFallDamage = true;
    /**
     * The plugin only ran race damage hooks for player-vs-player melee hits (Listener.onPlayerDamage
     * returned early otherwise), which left arrow/wither/fire logic unreachable. false = same as the
     * plugin; true = run race hooks for every damage source.
     */
    public static boolean raceHooksAllDamage = true;
    /**
     * The plugin's permission check was misspelled (check_permmission) and never ran, so "locked" races
     * were open to everyone. true = enforce (ops, or players given /races unlock); false = legacy, open to all.
     */
    public static boolean enforceRacePermissions = true;
    /** Accept the optional companion client mod (adds payload channels; set false for a channel-free server). */
    public static boolean companionEnabled = true;
    /**
     * What to do when a player's client announces the RBRY companion: ALLOW (accept it; Companion-required
     * races become available), FORCE_RACE (move them onto companionFallbackRace) or KICK (reject every
     * Companion client).
     */
    public static String companionAction = "ALLOW";
    /** Race forced when companionAction=FORCE_RACE. */
    public static String companionFallbackRace = "human";
    /** Marker placed in the server MOTD so the companion knows this server wants the RBRY handshake. */
    public static String companionServerMarker = "RBRY";
    /** If true, races marked as Companion-required cannot be selected by vanilla clients. */
    public static boolean lockCompanionRaces = true;
    /**
     * If true, a player whose saved race requires the Companion but whose client never announces it is
     * kicked (instead of being silently reset to the default race). Needs companionEnabled and
     * lockCompanionRaces.
     */
    public static boolean kickMissingCompanion = true;
    /** Ticks to wait for the Companion handshake after join before kicking (20 ticks = 1 second). */
    public static int companionGraceTicks = 200;
    /** Elytrian rockets: false = vanilla boost; true = the plugin's custom 3 blocks/tick push. */
    public static boolean customFireworkBoost = false;
    /** Firework boost speed in blocks/tick. The plugin used 3.0, which is very fast. */
    public static double fireworkBoostSpeed = 3.0;
    /** Quake air-strafe tuning (blocks/tick), used by the server fallback and sent to Companion clients. */
    public static double quakeAccel = 0.045;
    public static double quakeMaxWalk = 0.7;
    public static double quakeMaxSprint = 0.9;
    /** Fairy flight: hunger exhaustion per tick while actually flying (4.0 exhaustion = 1 food point), the food level
     *  at or below which flight stops, and the flying speed (vanilla creative is 0.05). */
    public static double fairyFlightExhaustion = 0.08;
    public static int fairyMinFood = 3;
    public static double fairyFlySpeed = 0.08;

    /** Master switch for the Iron's Spells 'n Spellbooks race bonuses (max mana / spell power / cooldown reduction). */
    public static boolean ironsSpellsEnabled = true;
    /** Scales every race's Iron's bonus at once: 1.0 = as declared in Races, 0.5 = half, 0 = none. */
    public static double ironsSpellsScale = 1.0;

    /** Eternal Amethyst (Ruby, Grand Alchemical Artificer; needs Iron's Spells 'n Spellbooks). */
    public static boolean amethystEnabled = true;
    /** Seconds a full charge lasts while the mode is on. */
    public static int amethystMaxSeconds = 60;
    /** Seconds to refill from 0% to 100% once the backlash is gone. */
    public static int amethystRechargeSeconds = 120;
    /** Backlash = base + perSecond * (seconds spent in the mode). */
    public static int amethystDebuffBaseSeconds = 60;
    public static double amethystDebuffPerSecond = 10.0;
    /** A dead party member (same scoreboard team) sets off Wrath. */
    public static boolean amethystWrathEnabled = true;

    /** Dimensional Travel (Artificer's eldritch race spell): random coordinate ratio between min and max, 1 = same coordinates. */
    public static int dimTravelMana = 100;
    public static int dimTravelCooldownSeconds = 120;
    public static int dimTravelCastSeconds = 3;
    public static double dimTravelRatioMin = 5.0;
    public static double dimTravelRatioMax = 30.0;
    /** Dimension the portal leads to (shipped as a datapack dimension inside this mod: a flat world that is always noon). */
    public static String dimTravelDimension = "ruby_races:dimensional_world";
    /** Only used when that dimension does not exist: destination = position / ratio + offset, in the same Overworld. */
    public static int dimTravelOffset = 100000;
    public static int dimTravelPortalSeconds = 30;
    /** false: the portal only takes you in (arrival has no portal). true: the arrival also gets a portal back. */
    public static boolean dimTravelTwoWay = false;

    /** Dreamland (Artificer pocket dimension, see dreamland/Dreamland). */
    public static boolean dreamlandEnabled = true;
    public static String dreamlandDimension = "ruby_races:dreamland";
    /** true: plots stay loaded and ticking with nobody inside. false: only while their owner is online. */
    public static boolean dreamlandAlwaysLoaded = true;
    /** Export/import runs every this many ticks and moves at most dreamlandTransferItems items per direction. */
    public static int dreamlandTransferTicks = 20;
    public static int dreamlandTransferItems = 64;
    public static int dreamlandCooldownSeconds = 3;
    /** Most input channels and most output channels per plot (a corner chunk fits 20). */
    public static int dreamlandMaxChannels = 10;
    /** Force-load the chunk of every linked overworld container so exchange works with nobody nearby. */
    public static boolean dreamlandForceLinked = true;

    private static final class Data {
        double FALL_COEFFICIENT = fallCoefficient;
        double FALL_DIVISOR = fallDivisor;
        double FALL_SAFE_SPEED = fallSafeSpeed;
        double FALL_VARIANCE = fallVariance;
        int MAX_SAMPLE_FALL_VELOCITY = sampleWindow;
        boolean Enabled_Fall_Damage = enabledFallDamage;
        boolean RACE_HOOKS_ALL_DAMAGE = raceHooksAllDamage;
        boolean ENFORCE_RACE_PERMISSIONS = enforceRacePermissions;
        boolean COMPANION_ENABLED = companionEnabled;
        String COMPANION_ACTION = companionAction;
        String COMPANION_FALLBACK_RACE = companionFallbackRace;
        String COMPANION_SERVER_MARKER = companionServerMarker;
        boolean LOCK_COMPANION_RACES = lockCompanionRaces;
        boolean KICK_MISSING_COMPANION = kickMissingCompanion;
        int COMPANION_GRACE_TICKS = companionGraceTicks;
        boolean CUSTOM_FIREWORK_BOOST = customFireworkBoost;
        double FIREWORK_BOOST_SPEED = fireworkBoostSpeed;
        double QUAKE_ACCEL = quakeAccel;
        double QUAKE_MAX_WALK = quakeMaxWalk;
        double QUAKE_MAX_SPRINT = quakeMaxSprint;
        double FAIRY_FLIGHT_EXHAUSTION = fairyFlightExhaustion;
        int FAIRY_MIN_FOOD = fairyMinFood;
        double FAIRY_FLY_SPEED = fairyFlySpeed;
        boolean IRONS_SPELLS_ENABLED = ironsSpellsEnabled;
        double IRONS_SPELLS_SCALE = ironsSpellsScale;
        boolean AMETHYST_ENABLED = amethystEnabled;
        int AMETHYST_MAX_SECONDS = amethystMaxSeconds;
        int AMETHYST_RECHARGE_SECONDS = amethystRechargeSeconds;
        int AMETHYST_DEBUFF_BASE_SECONDS = amethystDebuffBaseSeconds;
        double AMETHYST_DEBUFF_PER_SECOND = amethystDebuffPerSecond;
        boolean AMETHYST_WRATH_ENABLED = amethystWrathEnabled;
        int DIM_TRAVEL_MANA = dimTravelMana;
        int DIM_TRAVEL_COOLDOWN_SECONDS = dimTravelCooldownSeconds;
        int DIM_TRAVEL_CAST_SECONDS = dimTravelCastSeconds;
        double DIM_TRAVEL_RATIO_MIN = dimTravelRatioMin;
        double DIM_TRAVEL_RATIO_MAX = dimTravelRatioMax;
        String DIM_TRAVEL_DIMENSION = dimTravelDimension;
        int DIM_TRAVEL_OFFSET = dimTravelOffset;
        int DIM_TRAVEL_PORTAL_SECONDS = dimTravelPortalSeconds;
        boolean DIM_TRAVEL_TWO_WAY = dimTravelTwoWay;
        boolean DREAMLAND_ENABLED = dreamlandEnabled;
        String DREAMLAND_DIMENSION = dreamlandDimension;
        boolean DREAMLAND_ALWAYS_LOADED = dreamlandAlwaysLoaded;
        int DREAMLAND_TRANSFER_TICKS = dreamlandTransferTicks;
        int DREAMLAND_TRANSFER_ITEMS = dreamlandTransferItems;
        int DREAMLAND_COOLDOWN_SECONDS = dreamlandCooldownSeconds;
        int DREAMLAND_MAX_CHANNELS = dreamlandMaxChannels;
        boolean DREAMLAND_FORCE_LINKED = dreamlandForceLinked;
    }

    private static Path path() { return Platform.getConfigFolder().resolve("ruby_races.json"); }

    public static void load() {
        Path p = path();
        if (!Files.exists(p)) { save(); return; }
        try (Reader r = Files.newBufferedReader(p)) {
            Data d = GSON.fromJson(r, Data.class);
            if (d == null) return;
            fallCoefficient = d.FALL_COEFFICIENT;
            fallDivisor = d.FALL_DIVISOR > 0 ? d.FALL_DIVISOR : 300d;
            fallSafeSpeed = Math.max(0, d.FALL_SAFE_SPEED);
            fallVariance = Math.max(0, Math.min(1, d.FALL_VARIANCE));
            sampleWindow = Math.max(1, d.MAX_SAMPLE_FALL_VELOCITY);
            enabledFallDamage = d.Enabled_Fall_Damage;
            raceHooksAllDamage = d.RACE_HOOKS_ALL_DAMAGE;
            enforceRacePermissions = d.ENFORCE_RACE_PERMISSIONS;
            companionEnabled = d.COMPANION_ENABLED;
            companionAction = normalizeAction(d.COMPANION_ACTION);
            companionFallbackRace = d.COMPANION_FALLBACK_RACE == null || d.COMPANION_FALLBACK_RACE.isBlank() ? "human" : d.COMPANION_FALLBACK_RACE;
            companionServerMarker = d.COMPANION_SERVER_MARKER == null || d.COMPANION_SERVER_MARKER.isBlank() ? "RBRY" : d.COMPANION_SERVER_MARKER;
            lockCompanionRaces = d.LOCK_COMPANION_RACES;
            kickMissingCompanion = d.KICK_MISSING_COMPANION;
            companionGraceTicks = Math.max(20, d.COMPANION_GRACE_TICKS);
            customFireworkBoost = d.CUSTOM_FIREWORK_BOOST;
            fireworkBoostSpeed = d.FIREWORK_BOOST_SPEED > 0 ? d.FIREWORK_BOOST_SPEED : 3.0;
            // 0 / missing (older config files) falls back to the defaults; values are kept in a sane range.
            quakeAccel = d.QUAKE_ACCEL > 0 ? Math.min(d.QUAKE_ACCEL, 0.5) : 0.045;
            quakeMaxWalk = d.QUAKE_MAX_WALK > 0 ? Math.min(d.QUAKE_MAX_WALK, 3.0) : 0.7;
            quakeMaxSprint = d.QUAKE_MAX_SPRINT > 0 ? Math.min(d.QUAKE_MAX_SPRINT, 3.0) : 0.9;
            fairyFlightExhaustion = d.FAIRY_FLIGHT_EXHAUSTION > 0 ? Math.min(d.FAIRY_FLIGHT_EXHAUSTION, 1.0) : 0.08;
            fairyMinFood = Math.max(0, Math.min(d.FAIRY_MIN_FOOD, 19)); // 0 is allowed: fly until empty
            fairyFlySpeed = d.FAIRY_FLY_SPEED > 0 ? Math.min(d.FAIRY_FLY_SPEED, 0.5) : 0.08;
            ironsSpellsEnabled = d.IRONS_SPELLS_ENABLED;
            ironsSpellsScale = Math.max(0, Math.min(d.IRONS_SPELLS_SCALE, 10));
            amethystEnabled = d.AMETHYST_ENABLED;
            amethystMaxSeconds = Math.max(1, d.AMETHYST_MAX_SECONDS);
            amethystRechargeSeconds = Math.max(1, d.AMETHYST_RECHARGE_SECONDS);
            amethystDebuffBaseSeconds = Math.max(0, d.AMETHYST_DEBUFF_BASE_SECONDS);
            amethystDebuffPerSecond = Math.max(0, d.AMETHYST_DEBUFF_PER_SECOND);
            amethystWrathEnabled = d.AMETHYST_WRATH_ENABLED;
            dimTravelMana = Math.max(0, d.DIM_TRAVEL_MANA);
            dimTravelCooldownSeconds = Math.max(0, d.DIM_TRAVEL_COOLDOWN_SECONDS);
            dimTravelCastSeconds = Math.max(0, d.DIM_TRAVEL_CAST_SECONDS);
            dimTravelRatioMin = Math.max(1.0, d.DIM_TRAVEL_RATIO_MIN);
            dimTravelRatioMax = Math.max(dimTravelRatioMin, d.DIM_TRAVEL_RATIO_MAX);
            dimTravelDimension = d.DIM_TRAVEL_DIMENSION == null ? dimTravelDimension : d.DIM_TRAVEL_DIMENSION;
            dimTravelOffset = Math.max(0, d.DIM_TRAVEL_OFFSET);
            dimTravelPortalSeconds = Math.max(2, d.DIM_TRAVEL_PORTAL_SECONDS);
            dimTravelTwoWay = d.DIM_TRAVEL_TWO_WAY;
            dreamlandEnabled = d.DREAMLAND_ENABLED;
            dreamlandDimension = d.DREAMLAND_DIMENSION == null || d.DREAMLAND_DIMENSION.isBlank() ? dreamlandDimension : d.DREAMLAND_DIMENSION;
            dreamlandAlwaysLoaded = d.DREAMLAND_ALWAYS_LOADED;
            dreamlandTransferTicks = Math.max(1, d.DREAMLAND_TRANSFER_TICKS);
            dreamlandTransferItems = Math.max(1, d.DREAMLAND_TRANSFER_ITEMS);
            dreamlandCooldownSeconds = Math.max(0, d.DREAMLAND_COOLDOWN_SECONDS);
            dreamlandMaxChannels = Math.max(1, Math.min(20, d.DREAMLAND_MAX_CHANNELS));
            dreamlandForceLinked = d.DREAMLAND_FORCE_LINKED;
        } catch (Exception e) {
            RubyRaces.LOG.warn("Could not read {}, using defaults: {}", p, e.toString());
        }
    }

    private static String normalizeAction(String value) {
        if ("FORCE_RACE".equalsIgnoreCase(value)) return "FORCE_RACE";
        if ("KICK".equalsIgnoreCase(value)) return "KICK";
        return "ALLOW";
    }

    public static void save() {
        Data d = new Data();
        d.FALL_COEFFICIENT = fallCoefficient;
        d.FALL_DIVISOR = fallDivisor;
        d.FALL_SAFE_SPEED = fallSafeSpeed;
        d.FALL_VARIANCE = fallVariance;
        d.MAX_SAMPLE_FALL_VELOCITY = sampleWindow;
        d.Enabled_Fall_Damage = enabledFallDamage;
        d.RACE_HOOKS_ALL_DAMAGE = raceHooksAllDamage;
        d.ENFORCE_RACE_PERMISSIONS = enforceRacePermissions;
        d.COMPANION_ENABLED = companionEnabled;
        d.COMPANION_ACTION = normalizeAction(companionAction);
        d.COMPANION_FALLBACK_RACE = companionFallbackRace;
        d.COMPANION_SERVER_MARKER = companionServerMarker;
        d.LOCK_COMPANION_RACES = lockCompanionRaces;
        d.KICK_MISSING_COMPANION = kickMissingCompanion;
        d.COMPANION_GRACE_TICKS = companionGraceTicks;
        d.CUSTOM_FIREWORK_BOOST = customFireworkBoost;
        d.FIREWORK_BOOST_SPEED = fireworkBoostSpeed;
        d.QUAKE_ACCEL = quakeAccel;
        d.QUAKE_MAX_WALK = quakeMaxWalk;
        d.QUAKE_MAX_SPRINT = quakeMaxSprint;
        d.FAIRY_FLIGHT_EXHAUSTION = fairyFlightExhaustion;
        d.FAIRY_MIN_FOOD = fairyMinFood;
        d.FAIRY_FLY_SPEED = fairyFlySpeed;
        d.IRONS_SPELLS_ENABLED = ironsSpellsEnabled;
        d.IRONS_SPELLS_SCALE = ironsSpellsScale;
        d.AMETHYST_ENABLED = amethystEnabled;
        d.AMETHYST_MAX_SECONDS = amethystMaxSeconds;
        d.AMETHYST_RECHARGE_SECONDS = amethystRechargeSeconds;
        d.AMETHYST_DEBUFF_BASE_SECONDS = amethystDebuffBaseSeconds;
        d.AMETHYST_DEBUFF_PER_SECOND = amethystDebuffPerSecond;
        d.AMETHYST_WRATH_ENABLED = amethystWrathEnabled;
        d.DIM_TRAVEL_MANA = dimTravelMana;
        d.DIM_TRAVEL_COOLDOWN_SECONDS = dimTravelCooldownSeconds;
        d.DIM_TRAVEL_CAST_SECONDS = dimTravelCastSeconds;
        d.DIM_TRAVEL_RATIO_MIN = dimTravelRatioMin;
        d.DIM_TRAVEL_RATIO_MAX = dimTravelRatioMax;
        d.DIM_TRAVEL_DIMENSION = dimTravelDimension;
        d.DIM_TRAVEL_OFFSET = dimTravelOffset;
        d.DIM_TRAVEL_PORTAL_SECONDS = dimTravelPortalSeconds;
        d.DIM_TRAVEL_TWO_WAY = dimTravelTwoWay;
        d.DREAMLAND_ENABLED = dreamlandEnabled;
        d.DREAMLAND_DIMENSION = dreamlandDimension;
        d.DREAMLAND_ALWAYS_LOADED = dreamlandAlwaysLoaded;
        d.DREAMLAND_TRANSFER_TICKS = dreamlandTransferTicks;
        d.DREAMLAND_TRANSFER_ITEMS = dreamlandTransferItems;
        d.DREAMLAND_COOLDOWN_SECONDS = dreamlandCooldownSeconds;
        d.DREAMLAND_MAX_CHANNELS = dreamlandMaxChannels;
        d.DREAMLAND_FORCE_LINKED = dreamlandForceLinked;
        try {
            Files.createDirectories(path().getParent());
            try (Writer w = Files.newBufferedWriter(path())) { GSON.toJson(d, w); }
        } catch (IOException e) {
            RubyRaces.LOG.warn("Could not write config: {}", e.toString());
        }
    }
}
