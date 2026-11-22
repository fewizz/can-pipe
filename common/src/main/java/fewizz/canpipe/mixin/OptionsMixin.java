package fewizz.canpipe.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.sugar.Local;

import fewizz.canpipe.pipeline.Pipelines;
import net.minecraft.client.Options;
import net.minecraft.client.renderer.state.OptionsRenderState;

@Mixin(Options.class)
public class OptionsMixin {

    @Inject(
        method = "extractRenderState",
        at = @At("RETURN")
    )
    void disableImprovedFogAndTransparency(CallbackInfo ci, @Local OptionsRenderState optionsState) {
        if (Pipelines.getCurrent() != null) {
            optionsState.improvedFog = false;
            optionsState.improvedTransparency = false;
        }
    }

}
