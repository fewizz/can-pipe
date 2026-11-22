package fewizz.canpipe.pipeline;

import java.util.List;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;

public record Program(
    String name,
    RenderPipeline renderPipeline,
    CompiledRenderPipeline compiledRenderPipeline,
    List<String> samplers
) implements AutoCloseable {

    @Override
    public void close() {
        this.compiledRenderPipeline.close();
    }

}
