package ruby.ruby_races.mixin;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** goalSelector/targetSelector are protected in Mob; this exposes them to the creeper AI tweak. */
@Mixin(Mob.class)
public interface MobAccessor {
    @Accessor("goalSelector") GoalSelector ruby$goalSelector();
    @Accessor("targetSelector") GoalSelector ruby$targetSelector();
}
