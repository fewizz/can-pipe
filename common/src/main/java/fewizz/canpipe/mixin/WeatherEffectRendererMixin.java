package fewizz.canpipe.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;

import fewizz.canpipe.pipeline.Pipeline;
import fewizz.canpipe.pipeline.Pipelines;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.ParticleRenderPipelineVariant;

@Mixin (WeatherEffectRenderer.class)
public class WeatherEffectRendererMixin {

    @ModifyArg(
        method = "render",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;getCompiledPipeline"),
        index = 0
    )
    RenderPipeline renderPipelineWithDepthWrite(RenderPipeline renderPipeline) {
        Pipeline p = Pipelines.getCurrent();
        if (p != null) {
            renderPipeline = RenderPipelines.particle(
                new RenderPipelines.ParticleParameters(
                    new ParticleRenderPipelineVariant(
                        ParticleRenderPipelineVariant.WEATHER.name(),
                        ParticleRenderPipelineVariant.WEATHER.nonOitColorTargetState(),
                        new DepthStencilState(ParticleRenderPipelineVariant.WEATHER.nonOitDepthStencilState().depthTest(), true),
                        false,
                        ParticleRenderPipelineVariant.WEATHER.cull()
                    ),
                    null
                )
            );
        }
        return renderPipeline;
    }

}
