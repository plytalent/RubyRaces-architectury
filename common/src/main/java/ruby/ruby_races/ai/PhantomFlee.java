package ruby.ruby_races.ai;

import dev.architectury.event.EventResult;
import dev.architectury.event.events.common.EntityEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Phantom;
import ruby.ruby_races.compat.Compat;
import ruby.ruby_races.race.PlayerData;
import ruby.ruby_races.race.RaceManager;

import java.util.function.Predicate;

/** Phantom flee from Neko players and stop targeting them (port of CreeperFleeGoal, no reflection). */
public final class PhantomFlee {
    public static final float FLEE_RADIUS = 6.0f;
    public static final double WALK_SPEED = 1.0;
    public static final double SPRINT_SPEED = 1.2;
    public static final int GOAL_PRIORITY = 2;

    private static final Predicate<LivingEntity> IS_SCARE = e -> {
        if (!(e instanceof ServerPlayer p)) return false;
        PlayerData d = RaceManager.data(p);
        if (d != null){
            return d.race.shouldMobFlee(Phantom.class);
        }
        return false;
    };

    private PhantomFlee() {}

    public static void init() {
        EntityEvent.ADD.register((entity, level) -> {
            if (entity instanceof Phantom phantom && !level.isClientSide()) {
                Compat.ignorePlayersMatching(phantom, IS_SCARE);
                Compat.avoidPlayersMatching(phantom, IS_SCARE, FLEE_RADIUS, WALK_SPEED, SPRINT_SPEED, GOAL_PRIORITY);
            }
            return EventResult.pass();
        });
    }
}
