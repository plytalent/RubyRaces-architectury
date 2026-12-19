
package ruby.ruby_races.race.impl;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.damagesource.DamageSource;
import ruby.ruby_races.race.PlayerData;
import ruby.ruby_races.race.Race;
import ruby.ruby_races.race.RaceStats;

public class DomainRace extends Race {

    // Domain configuration
    public boolean hasDomain = true;

    public double domainRadius = 20.0;
    public int domainDuration = 20 * 30;
    public int domainCooldown = 20 * 60;

    public double domainDamageMultiplier = 1.0;

    public boolean domainFollowsOwner = false;
    public boolean domainBlocksEscape = false;
    public boolean domainAffectsOwner = false;

    public DomainRace(String id, String name, RaceStats stats) {
        super(id, name, stats);
    }

    public DomainRace radius(double radius) {
        this.domainRadius = radius;
        return this;
    }

    public DomainRace duration(int ticks) {
        this.domainDuration = ticks;
        return this;
    }

    public DomainRace cooldown(int ticks) {
        this.domainCooldown = ticks;
        return this;
    }

    public DomainRace damageMultiplier(double multiplier) {
        this.domainDamageMultiplier = multiplier;
        return this;
    }

    public DomainRace followsOwner() {
        this.domainFollowsOwner = true;
        return this;
    }

    public DomainRace blocksEscape() {
        this.domainBlocksEscape = true;
        return this;
    }

    public DomainRace affectsOwner() {
        this.domainAffectsOwner = true;
        return this;
    }

    public DomainRace noDomain() {
        this.hasDomain = false;
        return this;
    }

    /**
     * Called when the player attempts to activate their domain.
     */
    public boolean onDomainActivate(ServerPlayer player, PlayerData data) {
        return false;
    }

    /**
     * Called when the domain is created.
     */
    public void onDomainStart(ServerPlayer player, PlayerData data) {}

    /**
     * Called every tick while the domain is active.
     */
    public void onDomainTick(ServerPlayer player, PlayerData data) {}

    /**
     * Called when the domain expires or is manually ended.
     */
    public void onDomainEnd(ServerPlayer player, PlayerData data) {}

    /**
     * Called when an entity enters the domain.
     */
    public void onEntityEnter(
            ServerPlayer owner,
            PlayerData data,
            LivingEntity entity
    ) {}

    /**
     * Called when an entity leaves the domain.
     */
    public void onEntityLeave(
            ServerPlayer owner,
            PlayerData data,
            LivingEntity entity
    ) {}

    /**
     * Domain-specific damage modification.
     */
    public float onDomainDamage(
            ServerPlayer owner,
            PlayerData data,
            LivingEntity target,
            DamageSource source,
            float amount
    ) {
        return amount * (float) domainDamageMultiplier;
    }
}
