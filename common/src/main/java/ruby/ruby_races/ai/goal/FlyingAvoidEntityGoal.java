
package ruby.ruby_races.ai.goal;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.FlyingMob;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Predicate;

public class FlyingAvoidEntityGoal<T extends LivingEntity> extends Goal {

    private final FlyingMob mob;
    private final Class<T> avoidClass;
    private final Predicate<LivingEntity> avoidPredicate;

    private final float radius;
    private final double walkSpeed;
    private final double sprintSpeed;

    private T target;

    public FlyingAvoidEntityGoal(
            FlyingMob mob,
            Class<T> avoidClass,
            Predicate<LivingEntity> avoidPredicate,
            float radius,
            double walkSpeed,
            double sprintSpeed
    ) {
        this.mob = mob;
        this.avoidClass = avoidClass;
        this.avoidPredicate = avoidPredicate;
        this.radius = radius;
        this.walkSpeed = walkSpeed;
        this.sprintSpeed = sprintSpeed;

        this.setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        List<T> nearby = mob.level().getEntitiesOfClass(
                avoidClass,
                mob.getBoundingBox().inflate(radius),
                entity -> entity.isAlive() && avoidPredicate.test(entity)
        );

        target = nearby.stream()
                .min(Comparator.comparingDouble(mob::distanceToSqr))
                .orElse(null);

        return target != null;
    }

    @Override
    public boolean canContinueToUse() {
        return target != null
                && target.isAlive()
                && avoidPredicate.test(target)
                && mob.distanceToSqr(target) < radius * radius * 4;
    }

    @Override
    public void start() {
        flee();
    }

    @Override
    public void tick() {
        if (target == null) return;

        if (mob.getNavigation().isDone()) {
            flee();
        }
    }

    private void flee() {
        if (target == null || !target.isAlive()) return;

        double dx = mob.getX() - target.getX();
        double dy = mob.getY() - target.getY();
        double dz = mob.getZ() - target.getZ();

        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);

        if (distance < 0.001) return;

        double fleeDistance = radius * 2.0;

        mob.getMoveControl().setWantedPosition(
                mob.getX() + dx / distance * fleeDistance,
                mob.getY() + dy / distance * fleeDistance,
                mob.getZ() + dz / distance * fleeDistance,
                sprintSpeed
        );
    }

    @Override
    public void stop() {
        target = null;
    }
}
