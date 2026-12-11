package ruby.ruby_races.race.impl.hsr.chrysosheirs;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

import ruby.ruby_races.race.PlayerData;
import ruby.ruby_races.race.RaceStats;
import ruby.ruby_races.race.impl.DamageDealRace;

/**
 * Cipher
 * Charge-based active race.
 * ------------------------------------------------------------
 * NORMAL MODE
 * ------------------------------------------------------------
 * Active:
 *   - 25% dodge chance
 *   - Speed II
 *   - 4 charge / second
 * ------------------------------------------------------------
 * OVERCLOCK MODE
 * ------------------------------------------------------------
 * Active + accelerated:
 *   - 99% dodge chance
 *   - Speed V
 *   - 66 charge / second
 *   - Intended to provide the "Perception Speed" effect
 * ------------------------------------------------------------
 * INACTIVE
 * ------------------------------------------------------------
 *   - No dodge
 *   - No speed bonus
 *   - Charge regenerates at 2 / second
 * ------------------------------------------------------------
 * DEACTIVATION
 * ------------------------------------------------------------
 * Normal -> OFF:
 *   - 1 second delay before regeneration
 * Overclock -> Normal:
 *   - 5 second Overclock cooldown
 *   - Normal mode remains active
 * Overclock -> OFF:
 *   - 5 second Overclock cooldown
 *   - 1 second regeneration delay
 * ------------------------------------------------------------
 * EXHAUSTION
 * ------------------------------------------------------------
 * When charge reaches zero:
 *   - Active mode is forcibly disabled
 *   - Overclock is forcibly disabled
 *   - Dodge is disabled
 *   - Speed bonus is removed
 *   - Charge starts regenerating
 *   - Player cannot reactivate Cipher
 * The player remains exhausted until charge reaches 100%.
 * ------------------------------------------------------------
 * DAMAGE
 * ------------------------------------------------------------
 * onDamaged() is intentionally the only place where dodge is
 * handled. The existing damage pipeline can therefore pass every
 * DamageSource through this hook.
 * Inactive Cipher:
 *     return original damage
 * Normal:
 *     25% chance -> 0 damage
 * Overclock:
 *     99% chance -> 0 damage
 * Fall damage can be independently enabled/disabled.
 */
public final class Cipher extends DamageDealRace {

    private static final String KEY = "cipher.state";

    private static final int TICKS_PER_SECOND = 20;

    /*
     * ------------------------------------------------------------
     * CHARGE
     * ------------------------------------------------------------
     */

    private static final double DEFAULT_CHARGE_MAX = 1000.0;

    private static final double DEFAULT_CHARGE_DRAIN_PER_SECOND = 4.0;

    private static final double DEFAULT_ACCELERATED_DRAIN_PER_SECOND = 66.0;

    private static final double DEFAULT_CHARGE_REGEN_PER_SECOND = 2.0;

    /*
     * ------------------------------------------------------------
     * DODGE
     * ------------------------------------------------------------
     */

    /**
     * Normal active mode:
     * 25% chance to completely avoid incoming damage.
     */
    private static final double NORMAL_DODGE_RATE = 0.25;

    /**
     * Overclock:
     * 99% chance to completely avoid incoming damage.
     */
    private static final double OVERCLOCK_DODGE_RATE = 0.99;

    /*
     * ------------------------------------------------------------
     * SPEED
     * ------------------------------------------------------------
     *
     * Minecraft potion amplifiers start at zero:
     *
     * Speed I = amplifier 0
     * Speed II = amplifier 1
     * Speed III = amplifier 2
     * Speed IV = amplifier 3
     * Speed V = amplifier 4
     */

    private static final int NORMAL_SPEED_AMPLIFIER = 1;

    private static final int OVERCLOCK_SPEED_AMPLIFIER = 4;

    /**
     * Duration used for the temporary speed effect.
     * Re-applied every tick while the mode is active.
     */
    private static final int SPEED_EFFECT_DURATION = 5;

    /*
     * ------------------------------------------------------------
     * COOLDOWNS
     * ------------------------------------------------------------
     */

    /**
     * After manually turning Cipher off, regeneration waits
     * one second.
     */
    private static final int REGENERATION_DELAY_TICKS =
            1 * TICKS_PER_SECOND;

    /**
     * After leaving Overclock, Overclock cannot be activated
     * again for five seconds.
     */
    private static final int ACCELERATED_COOLDOWN_TICKS =
            5 * TICKS_PER_SECOND;

    /*
     * ------------------------------------------------------------
     * STATE
     * ------------------------------------------------------------
     */

    private static final class State {

        /**
         * Current charge.
         */
        double chargeLeft = DEFAULT_CHARGE_MAX;

        /**
         * Maximum charge.
         */
        double chargeMax = DEFAULT_CHARGE_MAX;

        /**
         * Normal active-mode drain.
         */
        double chargeDrainPerSecond =
                DEFAULT_CHARGE_DRAIN_PER_SECOND;

        /**
         * Overclock drain.
         */
        double acceleratedDrainPerSecond =
                DEFAULT_ACCELERATED_DRAIN_PER_SECOND;

        /**
         * Regeneration while inactive.
         */
        double chargeRegenerationPerSecond =
                DEFAULT_CHARGE_REGEN_PER_SECOND;

        /**
         * Main Cipher mode.
         * false = inactive
         * true  = active
         */
        boolean active = false;

        /**
         * Overclock mode.
         * Only meaningful while active == true.
         */
        boolean accelerated = false;

        /**
         * Charge has reached zero.
         * While exhausted, Cipher cannot be activated until
         * charge reaches 100%.
         */
        boolean exhausted = false;

        /**
         * Whether Cipher's dodge should also apply to fall damage.
         */
        boolean dodgeFallDamage = true;

        /**
         * Time before charge regeneration starts after
         * manually disabling Cipher.
         */
        int regenerationDelayTicks = 0;

        /**
         * Time before Overclock can be activated again.
         */
        int acceleratedCooldownTicks = 0;

        /**
         * The charge bar shown to this player (a vanilla boss bar, so it works for every client).
         * Runtime only; created on the first tick and dropped with the state.
         */
        ServerBossEvent bar;
    }

    public Cipher(String id, String name, RaceStats stats) {
        super(id, name, stats, 1.0);
    }

    /**
     * Get this player's Cipher state.
     */
    private State state(PlayerData d) {
        return d.state(KEY, State::new);
    }

    /*
     * ============================================================
     * TICK
     * ============================================================
     */

    /**
     * Charge bar: a boss bar with the charge as a percentage, 100% = full. Green when ready or recharging,
     * blue while the Partial Blessing runs (yellow when it is nearly empty), purple for the Full Blessing and
     * red while exhausted. Updated every tick; the bar only sends a packet when the value or text changes
     * (progress is rounded to whole percent for that reason).
     */
    @Override
    public void onTickStart(ServerPlayer p, PlayerData d) {
        State s = state(d);
        if (s.bar == null) {
            s.bar = new ServerBossEvent(Component.literal("Charge 100%"),
                    BossEvent.BossBarColor.GREEN, BossEvent.BossBarOverlay.NOTCHED_10);
        }
        // Respawning creates a new ServerPlayer object, so membership is checked rather than assumed.
        if (!s.bar.getPlayers().contains(p)) {
            s.bar.removeAllPlayers();
            s.bar.addPlayer(p);
        }

        double fraction = getChargePercent(d);
        int percent = (int) Math.round(fraction * 100.0);

        BossEvent.BossBarColor color;
        String label;
        if (s.exhausted) {
            color = BossEvent.BossBarColor.RED;
            label = "Exhausted, recharging to 100%";
        } else if (s.active && s.accelerated) {
            color = BossEvent.BossBarColor.PURPLE;
            label = "Full Blessing";
        } else if (s.active) {
            color = fraction < 0.25 ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.BLUE;
            label = "Partial Blessing";
        } else if (percent < 100) {
            color = BossEvent.BossBarColor.GREEN;
            label = "Recharging";
        } else {
            color = BossEvent.BossBarColor.GREEN;
            label = "Ready";
        }

        s.bar.setProgress(percent / 100f);
        s.bar.setColor(color);
        s.bar.setName(Component.literal("Charge " + percent + "%  -  " + label)
                .withStyle(ChatFormatting.WHITE));
    }

    @Override
    public void onTickEnd(ServerPlayer p, PlayerData d) {
        State s = state(d);

        /*
         * --------------------------------------------------------
         * COUNT DOWN COOLDOWNS
         * --------------------------------------------------------
         */

        if (s.regenerationDelayTicks > 0) {
            s.regenerationDelayTicks--;
        }

        if (s.acceleratedCooldownTicks > 0) {
            s.acceleratedCooldownTicks--;
        }

        /*
         * --------------------------------------------------------
         * EXHAUSTION
         * --------------------------------------------------------
         *
         * Exhaustion completely disables Cipher's active effects.
         *
         * Charge regenerates normally.
         *
         * The player cannot reactivate until charge reaches 100%.
         */

        if (s.exhausted) {

            s.active = false;
            s.accelerated = false;

            removeSpeedEffect(p);

            regenerate(s);

            /*
             * Exhaustion ends only at FULL charge.
             */
            if (s.chargeLeft >= s.chargeMax) {
                s.chargeLeft = s.chargeMax;
                s.exhausted = false;
            }

            return;
        }

        /*
         * --------------------------------------------------------
         * ACTIVE MODE
         * --------------------------------------------------------
         */

        if (s.active) {

            /*
             * Apply the correct speed level.
             */
            applySpeedEffect(p, s);

            /*
             * Overclock drains much faster.
             */
            if (s.accelerated) {

                drain(
                        s,
                        s.acceleratedDrainPerSecond
                                / TICKS_PER_SECOND
                );

            }

            /*
             * Normal active mode.
             */
            else {

                drain(
                        s,
                        s.chargeDrainPerSecond
                                / TICKS_PER_SECOND
                );
            }

            /*
             * drain() may have caused exhaustion.
             */
            return;
        }

        /*
         * --------------------------------------------------------
         * INACTIVE MODE
         * --------------------------------------------------------
         */

        removeSpeedEffect(p);

        /*
         * Regeneration does not start immediately after manual
         * deactivation.
         */
        if (s.regenerationDelayTicks <= 0) {
            regenerate(s);
        }
    }
    /** Cifera keys: 1 = Zagreus's Blessing (Partial), 2 = Zagreus's Blessing (Full). */
    @Override
    public boolean onAbility(ServerPlayer p, PlayerData d, int slot) {
        State s = state(d);

        switch (slot) {
            case 1 -> {
                // Toggle Partial Blessing.
                if (s.active) {
                    deactivate(p, d);
                } else {
                    activate(p, d);
                }
                return true;
            }

            case 2 -> {
                // Toggle Full Blessing / Overclock.
                if (s.accelerated) {
                    disableAccelerated(p, d);
                } else {
                    enableAccelerated(p, d);
                }
                return true;
            }

            default -> {
                return false;
            }
        }
    }

    /*
     * ============================================================
     * CHARGE
     * ============================================================
     */

    /**
     * Drain charge.
     */
    private void drain(State s, double amount) {

        if (amount <= 0.0) {
            return;
        }

        s.chargeLeft -= amount;

        /*
         * Clamp and enter exhaustion.
         */
        if (s.chargeLeft <= 0.0) {

            s.chargeLeft = 0.0;

            s.exhausted = true;

            /*
             * Force all active modes off.
             */
            s.active = false;
            s.accelerated = false;

            /*
             * No regeneration delay after exhaustion.
             */
            s.regenerationDelayTicks = 0;
        }
    }

    /**
     * Regenerate charge.
     */
    private void regenerate(State s) {

        if (s.chargeRegenerationPerSecond <= 0.0) {
            return;
        }

        double amount =
                s.chargeRegenerationPerSecond
                        / TICKS_PER_SECOND;

        s.chargeLeft += amount;

        if (s.chargeLeft >= s.chargeMax) {
            s.chargeLeft = s.chargeMax;
        }
    }

    /*
     * ============================================================
     * SPEED
     * ============================================================
     */

    /**
     * Apply the correct speed level.
     * Normal:
     *     Speed II
     * Overclock:
     *     Speed V
     */
    private void applySpeedEffect(ServerPlayer p, State s) {

        int amplifier = s.accelerated
                ? OVERCLOCK_SPEED_AMPLIFIER
                : NORMAL_SPEED_AMPLIFIER;

        p.addEffect(
                new MobEffectInstance(
                        MobEffects.MOVEMENT_SPEED,
                        SPEED_EFFECT_DURATION,
                        amplifier,
                        false,
                        false,
                        true
                )
        );
    }

    /**
     * Remove Cipher's speed effect.
     * Note:
     * This removes the player's normal Minecraft Speed effect too.
     * If other systems can independently give the player Speed,
     * this should instead use an attribute modifier with a unique
     * UUID. That avoids interfering with other speed sources.
     */
    private void removeSpeedEffect(ServerPlayer p) {
        p.removeEffect(MobEffects.MOVEMENT_SPEED);
    }

    /*
     * ============================================================
     * ACTIVE MODE
     * ============================================================
     */

    /**
     * Activate Cipher's normal mode.
     * Returns false if activation is currently impossible.
     */
    public boolean activate(ServerPlayer p, PlayerData d) {

        State s = state(d);

        /*
         * Exhaustion locks the ability until full recharge.
         */
        if (s.exhausted) {
            return false;
        }

        /*
         * Cannot activate with zero charge.
         */
        if (s.chargeLeft <= 0.0) {
            return false;
        }

        /*
         * Already active.
         */
        if (s.active) {
            return true;
        }

        s.active = true;

        /*
         * Activation cancels the regeneration delay.
         */
        s.regenerationDelayTicks = 0;

        return true;
    }

    /**
     * Deactivate Cipher completely.
     * This also exits Overclock if it is currently active.
     */
    public boolean deactivate(ServerPlayer p, PlayerData d) {

        State s = state(d);

        if (!s.active) {
            return false;
        }

        boolean wasAccelerated = s.accelerated;

        s.active = false;
        s.accelerated = false;

        /*
         * One-second delay before regeneration.
         */
        if (!s.exhausted) {
            s.regenerationDelayTicks =
                    REGENERATION_DELAY_TICKS;
        }

        /*
         * Leaving Overclock always starts the five-second
         * Overclock cooldown.
         */
        if (wasAccelerated) {
            s.acceleratedCooldownTicks =
                    ACCELERATED_COOLDOWN_TICKS;
        }

        return true;
    }

    /*
     * ============================================================
     * OVERCLOCK
     * ============================================================
     */

    /**
     * Enable Overclock.
     * Normal Cipher mode must already be active.
     */
    public boolean enableAccelerated(ServerPlayer p, PlayerData d) {

        State s = state(d);

        /*
         * Exhausted players cannot Overclock.
         */
        if (s.exhausted) {
            return false;
        }

        /*
         * Overclock requires normal Cipher mode.
         */
        if (!s.active) {
            return false;
        }

        /*
         * Already active.
         */
        if (s.accelerated) {
            return true;
        }

        /*
         * Five-second cooldown.
         */
        if (s.acceleratedCooldownTicks > 0) {
            return false;
        }

        /*
         * Need at least some charge.
         */
        if (s.chargeLeft <= 0.0) {
            return false;
        }

        s.accelerated = true;

        return true;
    }

    /**
     * Disable Overclock while keeping normal Cipher active.
     * Charge continues draining at the normal rate.
     */
    public boolean disableAccelerated(ServerPlayer p, PlayerData d) {

        State s = state(d);

        if (!s.accelerated) {
            return false;
        }

        s.accelerated = false;

        /*
         * Five-second Overclock cooldown.
         */
        s.acceleratedCooldownTicks =
                ACCELERATED_COOLDOWN_TICKS;

        return true;
    }

    /*
     * ============================================================
     * DAMAGE / DODGE
     * ============================================================
     */

    /**
     * Universal Cipher dodge hook.
     * The existing damage pipeline can call this for every
     * incoming damage source.
     * Normal:
     *     25% dodge
     * Overclock:
     *     99% dodge
     * Inactive:
     *     original damage
     * Exhausted:
     *     original damage
     * Fall damage:
     *     controlled independently by dodgeFallDamage.
     */
    @Override
    public float onDamaged(
            ServerPlayer victim,
            PlayerData d,
            DamageSource src,
            float amount
    ) {

        State s = state(d);

        /*
         * Cipher isn't active.
         *
         * Do not modify damage.
         */
        if (!s.active) {
            return amount;
        }

        /*
         * Exhaustion disables all defensive effects.
         */
        if (s.exhausted) {
            return amount;
        }

        /*
         * Fall damage is independently toggleable.
         */
        if (
                src.is(DamageTypes.FALL)
                        && !s.dodgeFallDamage
        ) {
            return amount;
        }

        /*
         * Determine current dodge rate.
         */
        double dodgeRate = s.accelerated
                ? OVERCLOCK_DODGE_RATE
                : NORMAL_DODGE_RATE;

        /*
         * Successful dodge completely negates the damage.
         */
        if (victim.getRandom().nextDouble() < dodgeRate) {
            return 0.0F;
        }

        /*
         * Failed dodge.
         */
        return amount;
    }

    /*
     * ============================================================
     * FALL DAMAGE
     * ============================================================
     */

    /**
     * Enable/disable Cipher's ability to dodge fall damage.
     */
    public void setDodgeFallDamage(
            PlayerData d,
            boolean enabled
    ) {
        state(d).dodgeFallDamage = enabled;
    }

    /**
     * Returns whether fall damage can currently be dodged.
     */
    public boolean isDodgeFallDamageEnabled(PlayerData d) {
        return state(d).dodgeFallDamage;
    }

    /*
     * ============================================================
     * STATE QUERIES
     * ============================================================
     */

    public boolean isActive(PlayerData d) {
        return state(d).active;
    }

    public boolean isAccelerated(PlayerData d) {
        return state(d).accelerated;
    }

    public boolean isOverclocked(PlayerData d) {
        return state(d).accelerated;
    }

    public boolean isExhausted(PlayerData d) {
        return state(d).exhausted;
    }

    public double getCharge(PlayerData d) {
        return state(d).chargeLeft;
    }

    public double getMaxCharge(PlayerData d) {
        return state(d).chargeMax;
    }

    /**
     * Returns charge from 0.0 to 1.0.
     */
    public double getChargePercent(PlayerData d) {

        State s = state(d);

        if (s.chargeMax <= 0.0) {
            return 0.0;
        }

        return Math.max(
                0.0,
                Math.min(
                        1.0,
                        s.chargeLeft / s.chargeMax
                )
        );
    }

    /**
     * Returns charge from 0 to 100.
     */
    public double getChargePercent100(PlayerData d) {
        return getChargePercent(d) * 100.0;
    }

    /**
     * Current dodge rate.
     */
    public double getDodgeRate(PlayerData d) {

        State s = state(d);

        if (!s.active || s.exhausted) {
            return 0.0;
        }

        return s.accelerated
                ? OVERCLOCK_DODGE_RATE
                : NORMAL_DODGE_RATE;
    }

    /**
     * Current displayed dodge percentage.
     */
    public double getDodgePercentage(PlayerData d) {
        return getDodgeRate(d) * 100.0;
    }

    /**
     * Current speed level.
     * 0 = vanilla/no Cipher speed
     * 2 = Normal
     * 5 = Overclock
     */
    public int getSpeedLevel(PlayerData d) {

        State s = state(d);

        if (!s.active || s.exhausted) {
            return 0;
        }

        return s.accelerated ? 5 : 2;
    }

    /*
     * ============================================================
     * COOLDOWN QUERIES
     * ============================================================
     */

    public int getRegenerationDelayTicks(PlayerData d) {
        return state(d).regenerationDelayTicks;
    }

    public double getRegenerationDelaySeconds(PlayerData d) {
        return state(d).regenerationDelayTicks
                / (double) TICKS_PER_SECOND;
    }

    public int getAcceleratedCooldownTicks(PlayerData d) {
        return state(d).acceleratedCooldownTicks;
    }

    public double getAcceleratedCooldownSeconds(PlayerData d) {
        return state(d).acceleratedCooldownTicks
                / (double) TICKS_PER_SECOND;
    }

    /*
     * ============================================================
     * ACTIVATION CHECKS
     * ============================================================
     */

    /**
     * Whether normal Cipher can currently be activated.
     */
    public boolean canActivate(PlayerData d) {

        State s = state(d);

        return !s.exhausted
                && s.chargeLeft > 0.0;
    }

    /**
     * Whether Overclock can currently be activated.
     */
    public boolean canEnableAccelerated(PlayerData d) {

        State s = state(d);

        return s.active
                && !s.accelerated
                && !s.exhausted
                && s.acceleratedCooldownTicks <= 0
                && s.chargeLeft > 0.0;
    }

    /*
     * ============================================================
     * MANUAL CHARGE
     * ============================================================
     */

    /**
     * Add charge manually.
     *
     * This does not break exhaustion. Exhaustion intentionally
     * requires normal regeneration to reach 100%.
     */
    public void addCharge(PlayerData d, double amount) {

        if (amount <= 0.0) {
            return;
        }

        State s = state(d);

        if (s.exhausted) {
            return;
        }

        s.chargeLeft = Math.min(
                s.chargeMax,
                s.chargeLeft + amount
        );
    }

    /**
     * Remove charge manually.
     */
    public void removeCharge(PlayerData d, double amount) {

        if (amount <= 0.0) {
            return;
        }

        State s = state(d);

        if (s.exhausted) {
            return;
        }

        drain(s, amount);
    }

    /*
     * ============================================================
     * RESET
     * ============================================================
     */

    /**
     * Remove all Cipher-specific runtime state.
     */
    public void resetState(PlayerData d) {
        Object old = d.extra.remove(KEY);
        if (old instanceof State s && s.bar != null) s.bar.removeAllPlayers();
    }

    /**
     * Clear Cipher state when leaving the race.
     */
    @Override
    public void onLeave(ServerPlayer p, PlayerData d) {

        removeSpeedEffect(p);

        resetState(d);
    }

    /**
     * Clear Cipher state after respawn.
     */
    @Override
    public void onRespawn(ServerPlayer p, PlayerData d) {

        removeSpeedEffect(p);

        resetState(d);
    }
}