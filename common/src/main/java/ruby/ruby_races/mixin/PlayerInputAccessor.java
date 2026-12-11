package ruby.ruby_races.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Access to the actual server-side player input fields used by Minecraft 1.21.1.
 *
 * ServerPlayer#setPlayerInput writes these inherited LivingEntity fields:
 *   xxa      = strafe (A/D)
 *   zza      = forward/backward (W/S)
 *   jumping  = jump key
 *
 * Sneak is intentionally read through ServerPlayer#isShiftKeyDown(), since that
 * state is stored by Entity and already has a public getter.
 */
@Mixin(LivingEntity.class)
public interface PlayerInputAccessor {
    @Accessor("xxa")
    float ruby_races$getXxa();

    @Accessor("zza")
    float ruby_races$getZza();

    @Accessor("jumping")
    boolean ruby_races$isJumping();
}
