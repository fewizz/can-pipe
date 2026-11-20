package fewizz.canpipe.renderpearl;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;

public interface PipelineBuilderExtended {

    CompiledRenderPipeline.Pending canpipe_compilePipeline(
        RenderPipeline pipeline, RenderPassLayout.Subpass subpass, ShaderSource shaderSource,
        ExtraPipelineBuilderOptions extraOptions  // added
    );

    CompiledRenderPipeline.CreateInfo canpipe_generateBackendCreateInfo(
        RenderPipeline pipeline, RenderPassLayout.Subpass subpass, ShaderSource shaderSource,
        ExtraPipelineBuilderOptions extraOptions  // added
    );

}
