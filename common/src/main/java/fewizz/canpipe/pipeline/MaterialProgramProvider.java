package fewizz.canpipe.pipeline;

import java.io.Closeable;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;

import fewizz.canpipe.mixin.RenderPipelineBuilderAccessor;
import fewizz.canpipe.renderpearl.RenderPipelineBuilderExtended;
import net.minecraft.resources.Identifier;

public class MaterialProgramProvider implements Closeable {

    @SuppressWarnings("unused") private final Identifier id;
    private final RenderPipeline.Builder pipelineBuilder;
    private final RenderPipeline originalRenderPipeline;
    private final Map<RenderPassLayout.Subpass, CompiledRenderPipeline> renderPipelinesPerFormat = new HashMap<>();

    private final CompiledRenderPipeline.CreateInfo createInfo;

    public MaterialProgramProvider(
        Identifier id, RenderPipeline.Builder pipelineBuilder, RenderPipeline originalRenderPipeline,
        CompiledRenderPipeline.CreateInfo createInfo
    ) {
        this.id = id;
        this.pipelineBuilder = pipelineBuilder;
        this.originalRenderPipeline = originalRenderPipeline;

        this.createInfo = createInfo;
    }

    public CompiledRenderPipeline getOrCreateCompiledRenderPipeline(RenderPassLayout.Subpass subpass) {
        return this.renderPipelinesPerFormat.computeIfAbsent(subpass, (_formats) -> {

            ((RenderPipelineBuilderExtended) this.pipelineBuilder).canpipe_resetActiveColorTargetStateCount();

            for (int i = 0; i < subpass.colorAttachments().size(); ++i) {
                ColorTargetState originalColorTargetState = null;

                if (i < this.originalRenderPipeline.getColorTargetStates().size()) {
                    originalColorTargetState = this.originalRenderPipeline.getColorTargetStates().get(i);
                }

                if (originalColorTargetState != null) {
                    pipelineBuilder.withColorTargetState(i, originalColorTargetState);
                }
                else {
                    pipelineBuilder.withColorTargetState(i, new ColorTargetState(Optional.empty(), ColorTargetState.WRITE_ALL));
                }
            }

            RenderPipeline renderPipeline = pipelineBuilder.build();

            // Sorry for stutters here
            var pending = RenderSystem.getDevice().compilePipeline(new CompiledRenderPipeline.CreateInfo(
                this.createInfo.name(),
                this.createInfo.shaders(),
                this.createInfo.vertexBuffers(),
                this.createInfo.attribBindings(),
                this.createInfo.uniforms(),
                this.createInfo.pushConstantsSize(),
                this.createInfo.depthStencilState(),
                this.createInfo.polygonMode(),
                this.createInfo.cull(),
                renderPipeline.getColorTargetStates(),
                this.createInfo.primitiveTopology(),
                subpass
            ));

            return pending.finishCompile();  // and here
        });
    }

    public VertexFormat vertexFormat() {
        return ((RenderPipelineBuilderAccessor) this.pipelineBuilder).canpipe_getVertexFormatPerBuffer()[0];
    }

    public RenderPipeline originalRenderPipeline() {
        return this.originalRenderPipeline;
    }

    @Override
    public void close() {
        this.renderPipelinesPerFormat.values().forEach(CompiledRenderPipeline::close);
    }

}
