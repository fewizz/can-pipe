package fewizz.canpipe.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;

import fewizz.canpipe.CanPipe;
import fewizz.canpipe.pipeline.Pipeline;
import fewizz.canpipe.pipeline.Pipelines;
import net.minecraft.client.renderer.WeatherEffectRenderer;

@Mixin(WeatherEffectRenderer.class)
public class WeatherEffectRendererMixin {

    @ModifyArg(
        method = "render("+
            "Lnet/minecraft/client/renderer/state/level/WeatherRenderState;"+
            "Lcom/mojang/renderpearl/api/commands/RenderPass;"+
        ")V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/WeatherEffectRenderer;render("+
                "Lnet/minecraft/client/renderer/state/level/WeatherRenderState;"+
                "Lcom/mojang/renderpearl/api/commands/RenderPass;"+
                "Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;"+
            ")V"
        ),
        index = 2
    )
    RenderPipeline renderPipelineWithDepthWrite(RenderPipeline renderPipeline) {
        Pipeline p = Pipelines.getCurrent();
        if (p != null) {
            renderPipeline = CanPipe.weatherRenderPipelineWithDepthWrite(renderPipeline);
        }
        return renderPipeline;
    }

}
