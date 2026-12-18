package ruby.ruby_races.mixin;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ruby.ruby_races.race.impl.Celestial;

@Mixin(Gui.class)
public class GuiMixin
{
    @Shadow
    @Final
    private Minecraft minecraft;

    @Inject(method = "render", at = @At("TAIL"))
    private void rubyraces$renderCelestialIndicator(GuiGraphics guiGraphics, DeltaTracker deltaTracker, CallbackInfo ci)
    {
        Celestial.renderCooldownIndicator(guiGraphics, this.minecraft, deltaTracker);
    }
}
