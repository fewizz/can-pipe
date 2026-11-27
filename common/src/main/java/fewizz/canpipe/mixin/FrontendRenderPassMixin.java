package fewizz.canpipe.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.frontend.FrontendRenderPass;

import fewizz.canpipe.pipeline.Pipeline;
import fewizz.canpipe.pipeline.Pipelines;
import fewizz.canpipe.renderpearl.PipelineCacheExtended;
import fewizz.canpipe.renderpearl.mixin.RenderSystemAccessor;

@Mixin(FrontendRenderPass.class)
public class FrontendRenderPassMixin {

    @Shadow @Final private List<GpuTextureView> attachmentTextureViews;

    @Shadow public RenderPassLayout.Subpass activeSubpass() { return null; }

    /*@ModifyVariable(
        method = "setPipeline",
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/renderpearl/backend/api/RenderPassBackend;setPipeline(Lcom/mojang/renderpearl/backend/api/BackendRenderPipeline;)V"
        )
    )
    CompiledRenderPipeline onSetPipeline(CompiledRenderPipeline compiledRenderPipeline) {
        Pipeline p = Pipelines.getCurrent();
        if (p != null) {
            PipelineCache pipelineCache = RenderSystemAccessor.canpipe_getCurrentPipelineCache();
            RenderPipeline renderPipeline = ((PipelineCacheExtended) pipelineCache).canpipe_getPipeline(compiledRenderPipeline);

            if (renderPipeline != null) {
                var newPipeline = p.onRenderPassSetPipeline(renderPipeline, this.attachmentTextureViews, this.activeSubpass());
                if (newPipeline != null) {
                    compiledRenderPipeline = newPipeline;
                }
            }
        }
        return compiledRenderPipeline;
    }*/

}
