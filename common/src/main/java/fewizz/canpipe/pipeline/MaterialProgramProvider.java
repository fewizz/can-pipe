package fewizz.canpipe.pipeline;

import java.io.Closeable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.apache.commons.lang3.tuple.Pair;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;

import fewizz.canpipe.CanPipe;
import fewizz.canpipe.mixin.RenderPipelineBuilderAccessor;
import fewizz.canpipe.renderpearl.RenderPipelineBuilderExtended;
import net.minecraft.resources.Identifier;

public class MaterialProgramProvider implements Closeable {

    @SuppressWarnings("unused") private final Identifier id;
    private final RenderPipeline.Builder pipelineBuilder;
    private final RenderPipeline originalRenderPipeline;
    private final Map<Pair<List<GpuFormat>, GpuFormat>, CompiledRenderPipeline> renderPipelinesPerFormat = new HashMap<>();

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

    public CompiledRenderPipeline getOrCreateCompiledRenderPipeline(Pair<List<GpuFormat>, GpuFormat> formats) {
        return this.renderPipelinesPerFormat.computeIfAbsent(formats, (_formats) -> {

            ((RenderPipelineBuilderExtended) this.pipelineBuilder).canpipe_resetActiveColorTargetStateCount();

            var colorFormats = formats.getLeft();
            var originalBlendFunction = this.originalRenderPipeline.getColorTargetStates().get(0).blendFunction();

            for (int i = 0; i < colorFormats.size(); ++i) {
                var format = colorFormats.get(i);
                if (format != null) {
                    boolean blend = CanPipe.textureFormatSupportsBlend(format);
                    pipelineBuilder.withColorTargetState(
                        i,
                        new ColorTargetState(blend ? originalBlendFunction : Optional.empty(), ColorTargetState.WRITE_ALL)
                    );
                }
                else {
                    pipelineBuilder.withUnusedColorTargetState(i);
                }
            }

            RenderPipeline renderPipeline = pipelineBuilder.build();

            var layoutBuilder = RenderPassLayout.builder("XXXX");
            var subpassBuilder = layoutBuilder.withSubpass("YYYY");
            for (var colorAttachment : formats.getLeft()) { subpassBuilder.withColorAttachment(layoutBuilder.withAttachment(colorAttachment)); }
            if (formats.getRight() != null) { subpassBuilder.withDepthAttachment(layoutBuilder.withAttachment(formats.getRight())); }

            var layout = layoutBuilder.build();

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
                layout.subpass(0)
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
