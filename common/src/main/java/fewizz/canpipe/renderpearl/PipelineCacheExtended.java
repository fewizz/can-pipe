package fewizz.canpipe.renderpearl;

import org.jspecify.annotations.Nullable;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;

public interface PipelineCacheExtended {

    @Nullable RenderPipeline canpipe_getPipeline(CompiledRenderPipeline id);

}
