package fewizz.canpipe.pipeline;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import org.apache.commons.lang3.mutable.MutableObject;
import org.apache.commons.lang3.tuple.Pair;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;

import fewizz.canpipe.CanPipe;
import fewizz.canpipe.Uniforms;
import fewizz.canpipe.mixininterface.GameRendererExtended;
import fewizz.canpipe.mixininterface.LevelRendererExtended;
import fewizz.canpipe.mixininterface.TextureAtlasExtended;
import fewizz.canpipe.pipeline.load.MaterialProgramLoader;
import fewizz.canpipe.renderpearl.mixin.PipelineCacheAccessor;
import fewizz.canpipe.renderpearl.mixin.RenderSystemAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.world.level.Level;


public class Pipeline implements AutoCloseable {

    public static record Targets(
        Framebuffer main,
        Framebuffer solid,
        Framebuffer translucentTerrain,
        Framebuffer translucentItemEntity,
        Framebuffer translucentParticles,
        Framebuffer weather,
        Framebuffer clouds
    ) {}

    public static record MaterialProgram(
        Map<RenderPipeline, MaterialProgramProvider> providers,
        List<String> samplers,
        Map<String, TextureHandle> samplerTextures,
        Identifier vertexShaderLocation,
        Identifier fragmentShaderLocation
    ) implements AutoCloseable {

        @Override
        public void close() {
            this.providers.values().forEach(MaterialProgramProvider::close);
        }

    }

    public static record FabulousTargets(
        Framebuffer translucentTerrain,
        Framebuffer translucentItemEntity,
        Framebuffer translucentParticles,
        Framebuffer weather,
        Framebuffer clouds
    ) {}

    public static record Shadows(
        MaterialProgram materialProgram,
        List<Framebuffer> framebuffers,
        List<Integer> cascadeRadii,  // for cascades 1-3, cascade 0 has max radius (render distance)
        float offsetSlopeFactor,
        float offsetBiasUnits,
        boolean supportForwardRender,  // isn't used in canvas
        boolean allowEntities,
        boolean allowParticles  // isn't used in canvas
    ) implements AutoCloseable {

        public int shadowMapSize() {
            return this.framebuffers.get(0).getDepthTexture().getWidth(0);
        }

        @Override
        public void close() {
            this.materialProgram.close();
        }

    }

    public static record Settings(
        boolean enablePBR,
        int glslVersion,
        float defaultZenithAngle,
        boolean smoothBrightnessBidirectionally,
        int brightnessSmoothingFrames,  // I wonder why smoothing is frame dependent, not time?
        int rainSmoothingFrames,
        int thunderSmoothingFrames,
        boolean awareOfDepthRangeChanges
    ) {}

    public static record Passes(
        List<Pass> onInit,
        List<Pass> beforeWorldRender,
        List<Pass> fabulous,
        List<Pass> afterRenderHand,
        List<Pass> onResize
    ) implements AutoCloseable {

        @Override
        public void close() {
            this.onInit.forEach(Pass::close);
            this.onResize.forEach(Pass::close);
            this.beforeWorldRender.forEach(Pass::close);
            this.fabulous.forEach(Pass::close);
            this.afterRenderHand.forEach(Pass::close);
        }

    }

    public static record MainLayouts(
        RenderPassLayout colorOnly,
        RenderPassLayout depthOnly,
        RenderPassLayout colorDepth
    ) {

        public RenderPassLayout replacementFor(RenderPassLayout layout) {
            if (layout == RenderPassLayouts.COLOR_ONLY) {
                layout = this.colorOnly;
            }
            if (layout == RenderPassLayouts.DEPTH_ONLY) {
                layout = this.depthOnly;
            }
            if (layout == RenderPassLayouts.COLOR_DEPTH) {
                layout = this.colorDepth;
            }
            return layout;
        }

    }

    public final Identifier location;
    public final Map<Identifier, OptionGroup> options;
    public final Map<OptionGroup.Element<?>, Object> appliedOptions;

    public final Settings settings;
    public final Targets targets;
    public final @Nullable FabulousTargets fabulousTargets;
    public final @Nullable Shadows shadows;
    public final MaterialProgram materialProgram;
    public final MainLayouts mainLayouts;

    private final Map<Pair<String, Pair<List<GpuFormat>, GpuFormat>>, Program> programs;
    private final Map<String, Texture> textures;
    private final Map<String, Framebuffer> framebuffers;
    private final Passes passes;
    private final Function<Identifier, Optional<String>> shaderSourceCache;

    public final Map<Pair<List<GpuFormat>, RenderPipeline>, CompiledRenderPipeline> replacedRenderPipelines = new HashMap<>();

    public Pipeline(
        Identifier location,
        Map<Identifier, OptionGroup> options,
        Map<OptionGroup.Element<?>, Object> appliedOptions,
        Pipeline.Settings settings,
        Pipeline.Passes passes,
        Pipeline.Shadows shadows,
        Pipeline.Targets targets,
        Pipeline.FabulousTargets fabulousTargets,
        MaterialProgram materialProgram,
        Map<String, Texture> textures,
        Map<String, Framebuffer> framebuffers,
        Map<Pair<String, Pair<List<GpuFormat>, GpuFormat>>, Program> programs,
        Function<Identifier, Optional<String>> shaderSourceCache
    ) {
        this.location = location;
        this.options = options;
        this.appliedOptions = appliedOptions;
        this.settings = settings;
        this.passes = passes;
        this.shadows = shadows;
        this.targets = targets;
        this.fabulousTargets = fabulousTargets;
        this.materialProgram = materialProgram;

        this.textures = textures;
        this.framebuffers = framebuffers;
        this.programs = programs;
        this.shaderSourceCache = shaderSourceCache;

        this.mainLayouts = new MainLayouts(
            RenderPassLayout.simple(this.targets.main().name + " - Color Only", this.targets.main().getColorTexture().getFormat()),
            RenderPassLayout.simple(this.targets.main().name + " - Depth Only", this.targets.main().getDepthTexture().getFormat()),
            RenderPassLayout.simple(this.targets.main().name + " - Color + Depth", this.targets.main().getColorTexture().getFormat(), this.targets.main().getDepthTexture().getFormat())
        );
    }

    @Override
    public void close() {
        this.passes.close();

        this.framebuffers.values().forEach(Framebuffer::destroyBuffers);
        this.textures.values().forEach(Texture::close);

        this.programs.values().stream().forEach(Program::close);

        this.replacedRenderPipelines.values().forEach(CompiledRenderPipeline::close);
        this.materialProgram.close();

        if (this.shadows != null) {
            this.shadows.close();
        }
    }

    public void onWindowSizeChanged() {
        this.textures.values().forEach(Texture::onWindowSizeChanged);
        this.framebuffers.values().forEach(Framebuffer::onWindowSizeChanged);
    }

    public void onBeforeRenderingLevel(boolean runResizePasses, boolean runInitPasses) {
        Profiler.get().push("can-pipe before world");

        CommandEncoder commandEncoder = RenderSystem.getDevice().createCommandEncoder();

        if (runInitPasses) {
            for (Pass pass : this.passes.onInit) {
                pass.apply(commandEncoder);
            }
        }

        if (runResizePasses) {
            for (Pass pass : this.passes.onResize) {
                pass.apply(commandEncoder);
            }
        }

        for (Pass pass : this.passes.beforeWorldRender) {
            pass.apply(commandEncoder);
        }

        Profiler.get().pop();
    }

    public void onAfterWorldRender() {
        Profiler.get().push("can-pipe after world");

        CommandEncoder commandEncoder = RenderSystem.getDevice().createCommandEncoder();

        for (Pass pass : this.passes.fabulous) {
            pass.apply(commandEncoder);
        }

        Profiler.get().pop();
    }

    public void onAfterRenderHand() {
        Profiler.get().push("can-pipe after hand");

        CommandEncoder commandEncoder = RenderSystem.getDevice().createCommandEncoder();

        for (Pass pass : this.passes.afterRenderHand) {
            pass.apply(commandEncoder);
        }

        Profiler.get().pop();
    }

    public MaterialProgramProvider getMaterialProgramProvider(RenderPipeline renderPipeline) {
        Minecraft mc = Minecraft.getInstance();
        boolean isRenderingShadows = ((LevelRendererExtended) mc.levelRenderer).canpipe_getCurrentShadowCascadeIdx() >= 0;
        var materialProgram = !isRenderingShadows ? this.materialProgram : this.shadows.materialProgram;

        var provider = materialProgram.providers.computeIfAbsent(renderPipeline, k -> {
            return MaterialProgramLoader.load(
                renderPipeline, this.settings, isRenderingShadows, this.shadows, materialProgram, this.options, this.appliedOptions, this.shaderSourceCache
            ).join();
        });
        return provider;
    }

    public static void bindSpritesExtentsSampler(RenderPass renderPass, @Nullable GpuTextureView sampler0) {
        var mc = Minecraft.getInstance();
        MutableObject<TextureAtlas> atlas = new MutableObject<>();

        if (sampler0 != null) {
            mc.getAtlasManager().forEach((loc, possibleAtlas) -> {
                if (atlas.get() == null && possibleAtlas.getTexture().texture() == sampler0.texture()) {
                    atlas.setValue(possibleAtlas);
                }
            });
        }

        if (atlas.get() == null) {  // we just need to bind something
            atlas.setValue(mc.getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS));
        }

        renderPass.setUniform(
            "canpipe_spritesExtents",
            ((TextureAtlasExtended) atlas.get()).canpipe_getSpritesExtentsBuffer()
        );
    }

    public void bindUniforms(RenderPass renderPass, Framebuffer framebuffer, boolean bindVanillaTextures) {
        GameRendererExtended gre = (GameRendererExtended) Minecraft.getInstance().gameRenderer;
        LevelRendererExtended lre = (LevelRendererExtended) Minecraft.getInstance().levelRenderer;

        boolean renderingShadows = lre.canpipe_getCurrentShadowCascadeIdx() >= 0;

        Uniforms.setRenderPassFREXUniforms(renderPass);

        renderPass.setUniform("canpipe_ub_origin_type", CanPipe.get0to3UBOBuffers()[gre.canpipe_getOriginType()]);
        renderPass.setUniform("canpipe_ub_is_rendering_hand", CanPipe.get0to3UBOBuffers()[gre.canpipe_isRenderingHand() ? 1 : 0]);
        if (lre.canpipe_getCurrentShadowCascadeIdx() >= 0) {
            renderPass.setUniform("frxu_ub_cascade", CanPipe.get0to3UBOBuffers()[lre.canpipe_getCurrentShadowCascadeIdx()]);
        }

        int renderTarget = 0;
        if (framebuffer == this.targets.translucentTerrain) {
            renderTarget = 1;
        }
        if (framebuffer == this.targets.translucentItemEntity) {
            renderTarget = 2;
        }
        if (framebuffer == this.targets.translucentParticles) {
            renderTarget = 3;
        }

        renderPass.setUniform("canpipe_ub_render_target", CanPipe.get0to3UBOBuffers()[renderTarget]);

        if (bindVanillaTextures) {
            // We don't know yet which render pipeline will be used
            renderPass.setUniform("Sampler0", CanPipe.getWhitePixelTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            renderPass.setUniform("Sampler1", Minecraft.getInstance().gameRenderer.overlayTexture().getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            renderPass.setUniform("Sampler2", Minecraft.getInstance().gameRenderer.lightmap(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
        }

        for (var e : (!renderingShadows ? this.materialProgram : this.shadows.materialProgram).samplerTextures.entrySet()) {
            TextureHandle textureHandle = e.getValue();
            renderPass.setUniform(e.getKey(), textureHandle.textureView(), textureHandle.sampler());
        }
    }

    public Vector3f getSunOrMoonDir(Level level, Vector3f result) {
        // 0.0 - noon, 0.5 - midnight
        float hourAngle = Minecraft.getInstance().gameRenderer.gameRenderState().levelRenderState.skyRenderState.sunAngle;
        long ticks = level.getDefaultClockTime() % 24000L;

        result.set(
            (float) (-Math.sin(hourAngle)),
            (float) ( Math.cos(hourAngle) *  Math.cos(this.settings.defaultZenithAngle)),
            (float) ( Math.cos(hourAngle) * -Math.sin(this.settings.defaultZenithAngle))
        );

        if (ticks > 13000L && ticks < 23000L) {  // moon
            result.negate();
        }

        return result;
    }

    public Framebuffer shadowFramebufferOr(Framebuffer or) {
        int cascade = ((LevelRendererExtended) Minecraft.getInstance().levelRenderer).canpipe_getCurrentShadowCascadeIdx();
        return cascade >= 0 ? this.shadows.framebuffers.get(cascade) : or;
    }

    public CompiledRenderPipeline onRenderPassSetPipeline(RenderPipeline pipeline, List<GpuTextureView> attachmentTextureViews, RenderPassLayout.Subpass subpass) {
        boolean patchDepth = !this.settings.awareOfDepthRangeChanges;
        boolean patchAttachment = (
            subpass.colorAttachments().size() != pipeline.getColorTargetStates().size() ||
            (!subpass.colorAttachments().isEmpty() && attachmentTextureViews.get(subpass.colorAttachments().getFirst()).texture().getFormat() != GpuFormat.RGBA8_UNORM)
        );

        if (!patchAttachment && !patchDepth) { return null; }

        List<GpuFormat> colorFormats = subpass.colorAttachments().intStream()
            .mapToObj((int colorAttachmentIdx) -> attachmentTextureViews.get(colorAttachmentIdx).texture().getFormat()).toList();

        return this.replacedRenderPipelines.computeIfAbsent(Pair.of(colorFormats, pipeline), _key -> {
            List<ColorTargetState> colorTargets = pipeline.getColorTargetStates();
            if (patchAttachment) {
                colorTargets = new ArrayList<>();
                for (int colorAttachmentIdx = 0; colorAttachmentIdx < subpass.colorAttachments().size(); ++colorAttachmentIdx) {
                    var attachmentIdx = subpass.colorAttachments().getByte(colorAttachmentIdx);

                    var colorAttachmentTextureView  = attachmentTextureViews.get(attachmentIdx);
                    var format = colorAttachmentTextureView.texture().getFormat();
                    boolean blend = CanPipe.textureFormatSupportsBlending(format);
                    var colorTargetState = pipeline.getColorTargetStates().get(
                        colorAttachmentIdx < pipeline.getColorTargetStates().size() ? colorAttachmentIdx : 0  // questionable
                    );
                    colorTargets.add(new ColorTargetState(
                        blend ? colorTargetState.blendFunction() : Optional.empty(),
                        colorTargetState.writeMask()
                    ));
                }
            }

            DepthStencilState depthState = pipeline.getDepthStencilState();
            if (patchDepth && depthState != null) {
                depthState = new DepthStencilState(
                    CanPipe.reverseCompareOp(depthState.depthTest()),
                    depthState.writeDepth(),
                    -depthState.depthBiasScaleFactor(),
                    -depthState.depthBiasConstant()
                );
            }

            var defines = pipeline.getShaderDefines();
            if (patchDepth) {
                defines = defines.withOverrides(ShaderDefines.builder().define("CANPIPE_CLIP_DEPTH_RANGE_PATCH").build());
            }

            var newRenderPipeline = new RenderPipeline(
                pipeline.getLocation(),
                pipeline.getShaders(),
                defines,
                pipeline.getBindGroupLayouts(),
                colorTargets.toArray(new ColorTargetState[0]),
                depthState,
                pipeline.getPolygonMode(),
                pipeline.isCull(),
                pipeline.getVertexFormatBindings().toArray(new VertexFormat[0]),
                pipeline.getPrimitiveTopology(),
                pipeline.pushConstantSize()
            ) {};

            if (colorTargets.size() != subpass.colorAttachments().size()) {
                throw new RuntimeException("size of colorTargets ("+colorTargets.size()+") != size of subpass.colorAttachments ("+subpass.colorAttachments().size()+")");
            }

            // GpuDevice device = RenderSystem.getDevice();
            PipelineCache pipelineCache = RenderSystemAccessor.canpipe_getCurrentPipelineCache();
            ShaderSource shaderSource = ((PipelineCacheAccessor) pipelineCache).canpipe_getShaderSource();

            return RenderSystem.getPipelineBuilder().compilePipeline(
                newRenderPipeline,
                subpass,
                shaderSource,
                Runnable::run
            ).join().finishCompile();
        });
    }

}