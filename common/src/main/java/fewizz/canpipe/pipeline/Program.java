package fewizz.canpipe.pipeline;

import java.util.List;

import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;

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