package fewizz.canpipe.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;

import fewizz.canpipe.pipeline.Pipeline;
import fewizz.canpipe.pipeline.Pipelines;

@Mixin(RenderSystem.class)
public class RenderSystemMixin {

    @WrapOperation(
        method = "getCompiledPipelineNullable",
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/blaze3d/pipeline/PipelineCache;get",
            ordinal = 0
        )
    )
    private static CompiledRenderPipeline onGetCompiledPipelineNullable(
        PipelineCache cache, RenderPipeline pipeline, RenderPassLayout.Subpass subpass,
        Operation<CompiledRenderPipeline> operation
    ) {
        CompiledRenderPipeline result = null;
        Pipeline p = Pipelines.getCurrent();
        if (p != null) {
            result = p.onRenderPassSetPipeline(pipeline, subpass);
        }
        if (result == null) {
            operation.call(cache, pipeline, subpass);
        }
        return result;
    }

}
