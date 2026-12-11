package ruby.ruby_races.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ruby.ruby_races.race.RaceManager;

/**
 * Architectury has no "finished using item" event, so this one small common mixin tells us when a
 * player finishes drinking (replaces PlayerItemConsumeEvent for the Race Reset and race potions).
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Shadow protected ItemStack useItem;

    /**
     * Vanilla clears the fall-flying flag every tick when there is no elytra, and that clear is synced to the
     * client before any later re-assert could be, so a glide without wings can only work by skipping the clear.
     */
    @Inject(method = "updateFallFlying", at = @At("HEAD"), cancellable = true)
    private void ruby_races$keepGlide(CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayer player && RaceManager.keepsGliding(player)) ci.cancel();
    }

    @Inject(method = "completeUsingItem", at = @At("HEAD"))
    private void ruby_races$finishUsing(CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayer player && !this.useItem.isEmpty()) {
            RaceManager.onFinishUsing(player, this.useItem.copy());
        }
    }
}
