package fewizz.canpipe.renderpearl;

import java.util.function.Consumer;

import org.apache.commons.lang3.function.TriConsumer;
import org.jspecify.annotations.Nullable;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.api.pipeline.SpvModule;

import net.minecraft.resources.Identifier;

public interface PipelineBuilderExtended {

    CompiledRenderPipeline.Pending canpipe_compilePipeline(
        RenderPipeline pipeline, RenderPassLayout.Subpass subpass, ShaderSource shaderSource,
        @Nullable Consumer<SpvModule.Reflection.Descriptor> onUnhandledUniform,  // added
        boolean computeLocations,
        TriConsumer<String, Identifier, String> spvCompilationErrorListener
    );

    CompiledRenderPipeline.CreateInfo canpipe_generateBackendCreateInfo(
        RenderPipeline pipeline, RenderPassLayout.Subpass subpass, ShaderSource shaderSource,
        boolean computeLocations,  // added
        TriConsumer<String, Identifier, String> spvCompilationErrorListener
    );

}
