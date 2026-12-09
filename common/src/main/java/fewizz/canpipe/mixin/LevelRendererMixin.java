package fewizz.canpipe.mixin;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Supplier;
import java.util.stream.Stream;

import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.api.vertex.VertexFormat;

import fewizz.canpipe.CanPipe;
import fewizz.canpipe.mixininterface.GameRendererExtended;
import fewizz.canpipe.mixininterface.LevelRenderStateExtended;
import fewizz.canpipe.mixininterface.LevelRendererExtended;
import fewizz.canpipe.pipeline.Framebuffer;
import fewizz.canpipe.pipeline.Pipeline;
import fewizz.canpipe.pipeline.Pipelines;
import fewizz.canpipe.renderpearl.CommandEncoderExtended;
import fewizz.canpipe.renderpearl.GpuTextureViewExtended;
import fewizz.canpipe.renderpearl.RenderPassDescriptorBuilderExtended;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.WorldBorderRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.state.level.ParticlesRenderState;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.client.renderer.state.level.WorldBorderRenderState;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.phys.Vec3;


@Mixin(value = LevelRenderer.class, priority = 1001)
public abstract class LevelRendererMixin implements LevelRendererExtended {

    @Shadow @Final private LevelRenderState levelRenderState;
    @Shadow @Final private SubmitNodeStorage submitNodeStorage;
    @Shadow @Final private FeatureRenderDispatcher featureRenderDispatcher;

    @Shadow @Final private LevelTargetBundle targets;
    @Shadow @Final private RenderBuffers renderBuffers;
    @Shadow private boolean usingMultiDrawIndirectForTerrain;
    @Shadow private @Nullable GpuSampler chunkLayerSampler;
    @Shadow private @Nullable SkyRenderer skyRenderer;

    @Unique private int canpipe_currentShadowCascadeIdx = -1;

    @Shadow private void checkPoseStack(PoseStack poseStack) {}
    @Shadow private void submitEntities(PoseStack poseStack, LevelRenderState levelRenderState, SubmitNodeCollector output) {}
    @Shadow private void submitBlockEntities(PoseStack poseStack, LevelRenderState levelRenderState, SubmitNodeCollector submitNodeCollector) {}
    @Shadow private void submitTransientBlocks(final PoseStack poseStack, final SubmitNodeCollector submitNodeCollector, final LevelRenderState levelRenderState) {}
    @Shadow private void executeClassicTransparency(ChunkSectionsToRender chunkSectionsToRender, FeatureRenderDispatcher.PreparedFrame featureFrame, RenderPass renderPass) {}
    @Shadow public ChunkSectionsToRender prepareChunkRendersIndirect(final Matrix4fc modelViewMatrix, final boolean respectTranslucentOrder) { return null; }
    @Shadow public ChunkSectionsToRender prepareChunkRenders(final Matrix4fc modelViewMatrix, final boolean respectTranslucentOrder) { return null; }

    @SuppressWarnings("unchecked")
    @Unique final private ObjectArrayList<SectionRenderDispatcher.RenderSection>[] canpipe_visibleSections =
        Stream.generate(() -> new ObjectArrayList<SectionRenderDispatcher.RenderSection>(10000))
        .limit(4).toArray(ObjectArrayList[]::new);

    @Unique final private ObjectArrayList<SectionRenderDispatcher.RenderSection> canpipe_nearbyVisibleSectionsSink = new ObjectArrayList<>(50);

    @Override public int canpipe_getCurrentShadowCascadeIdx() { return this.canpipe_currentShadowCascadeIdx; }
    @Override public void canpipe_setCurrentShadowCascadeIdx(int cascade) { this.canpipe_currentShadowCascadeIdx = cascade; }

    @Inject(method = "render", at = @At(value = "HEAD"))
    void renderShadows(
        GraphicsResourceAllocator resourceAllocator,
        boolean renderOutline,
        CameraRenderState cameraState,
        GpuBufferSlice terrainFog,
        Vector4f fogColor,
        boolean shouldRenderSky,
        boolean consistentDepthRequired,
        CallbackInfo ci
    ) throws Exception {
        Pipeline p = Pipelines.getCurrent();
        if (p == null) { return; }

        final Minecraft mc = Minecraft.getInstance();

        if (p == null || p.shadows == null || !mc.level.dimensionType().hasSkyLight()) {
            return;
        }

        final ProfilerFiller profiler = Profiler.get();

        profiler.push("can-pipe shadows");
        profiler.push("preparations");

        GameRendererExtended gre = ((GameRendererExtended) mc.gameRenderer);

        Matrix4f viewMatrix = gre.canpipe_worldViewMatrix();

        Matrix4fStack modelViewMatrixStack = RenderSystem.getModelViewStack();
        modelViewMatrixStack.pushMatrix();
        modelViewMatrixStack.mul(viewMatrix);

        boolean entityShadowsOptionValue = mc.options.entityShadows().get();
        mc.options.entityShadows().set(false);

        PoseStack poseStack = new PoseStack();

        CommandEncoder commandEncoder = RenderSystem.getDevice().createCommandEncoder();
        LevelRenderStateExtended lrse = ((LevelRenderStateExtended) this.levelRenderState);

        @SuppressWarnings("deprecation")
        GpuTextureView blockAtlas = mc.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getTextureView();

        ChunkSectionsToRender[] chunkSectionsToRender = new ChunkSectionsToRender[4];

        for (this.canpipe_currentShadowCascadeIdx = 0; this.canpipe_currentShadowCascadeIdx < p.shadows.cascadeRadii().size()+1; ++this.canpipe_currentShadowCascadeIdx) {
            profiler.popPush("cascade " + this.canpipe_currentShadowCascadeIdx);

            profiler.push("prepare chunk sections to render");

            if (this.usingMultiDrawIndirectForTerrain) {
                chunkSectionsToRender[this.canpipe_currentShadowCascadeIdx] = this.prepareChunkRendersIndirect(viewMatrix, false);
            } else {
                chunkSectionsToRender[this.canpipe_currentShadowCascadeIdx] = this.prepareChunkRenders(viewMatrix, false);
            }
        }

        for (this.canpipe_currentShadowCascadeIdx = 0; this.canpipe_currentShadowCascadeIdx < p.shadows.cascadeRadii().size()+1; ++this.canpipe_currentShadowCascadeIdx) {
            Framebuffer fb = p.shadows.framebuffers().get(this.canpipe_currentShadowCascadeIdx);

            var descriptorBuilder = RenderPassDescriptor.builder(() -> "can-pipe Shadow Cascade #"+this.canpipe_currentShadowCascadeIdx);
            descriptorBuilder.withDepthAttachment(fb.getDepthTextureView(), OptionalDouble.of(1.0));
            descriptorBuilder.withRenderArea(new RenderPass.RenderArea(0, 0, fb.width, fb.height));
            ((RenderPassDescriptorBuilderExtended) descriptorBuilder).canpipe_withoutMemoryBarrier();

            try (RenderPass renderPass = commandEncoder.createRenderPass(descriptorBuilder.build())) {
                RenderSystem.bindDefaultUniforms(renderPass);

                profiler.popPush("render terrain");

                chunkSectionsToRender[this.canpipe_currentShadowCascadeIdx].renderGroup(
                    ChunkSectionLayerGroup.OPAQUE,
                    renderPass,
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST),
                    blockAtlas,
                    false
                );
            }
        }

        for (this.canpipe_currentShadowCascadeIdx = 0; this.canpipe_currentShadowCascadeIdx < p.shadows.cascadeRadii().size()+1; ++this.canpipe_currentShadowCascadeIdx) {
            Framebuffer fb = p.shadows.framebuffers().get(this.canpipe_currentShadowCascadeIdx);
            SubmitNodeStorage submitNodeStorage = new SubmitNodeStorage();

            if (p.shadows.allowEntities()) {
                profiler.popPush("submit entities");

                this.submitEntities(poseStack, this.levelRenderState, submitNodeStorage);
                lrse.canpipe_getEntityRenderStates()[this.canpipe_currentShadowCascadeIdx].clear();

                this.submitBlockEntities(poseStack, this.levelRenderState, submitNodeStorage);
                lrse.canpipe_getBlockEntityRenderStates()[this.canpipe_currentShadowCascadeIdx].clear();

                this.submitTransientBlocks(poseStack, submitNodeStorage, levelRenderState);

                this.checkPoseStack(poseStack);
            }

            if (p.shadows.allowParticles()) {
                profiler.popPush("submit particles");

                ParticlesRenderState state = lrse.canpipe_getParticlesRenderStates()[this.canpipe_currentShadowCascadeIdx];
                state.submit(submitNodeStorage, levelRenderState.cameraRenderState);
                state.particles.clear();
            }

            profiler.popPush("prepare frame");
            FeatureRenderDispatcher.PreparedFrame featureFrame = this.featureRenderDispatcher.prepareFrame(submitNodeStorage);

            var descriptorBuilder = RenderPassDescriptor.builder(() -> "can-pipe Shadow Cascade #"+this.canpipe_currentShadowCascadeIdx);
            descriptorBuilder.withDepthAttachment(fb.getDepthTextureView(), OptionalDouble.empty());
            descriptorBuilder.withRenderArea(new RenderPass.RenderArea(0, 0, fb.width, fb.height));

            try (RenderPass renderPass = commandEncoder.createRenderPass(descriptorBuilder.build())) {
                RenderSystem.bindDefaultUniforms(renderPass);

                profiler.popPush("render features");

                featureFrame.executeSolid(renderPass);
                featureFrame.executeTranslucent(renderPass);
                featureFrame.executeTranslucentAfterTerrain(renderPass);
            }

            featureFrame.close();
            profiler.pop();
        }

        this.canpipe_currentShadowCascadeIdx = -1;
        modelViewMatrixStack.popMatrix();
        mc.options.entityShadows().set(entityShadowsOptionValue);
        profiler.pop();
        profiler.pop();
    }

    @WrapOperation(
        method = "lambda$addMainPass$0",
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;createRenderPass"
        )
    )
    RenderPass onCreateSolidTerrainRenderPass(
        CommandEncoder commandEncoder,
        Supplier<String> label,
        GpuTextureView colorTexture,
        Optional<Vector4fc> clearColor,
        @Nullable GpuTextureView depthTexture,
        OptionalDouble clearDepth,
        Operation<RenderPass> operation
    ) {
        Pipeline p = Pipelines.getCurrent();

        if (p != null) {
            final Framebuffer fb = p.shadowFramebufferOr(p.targets.solid());

            RenderPassDescriptor.Builder descriptor = RenderPassDescriptor.builder(label);
            for (var colorAttachment : fb.colorTextureViews) { descriptor.withColorAttachment(colorAttachment); }
            descriptor.withDepthAttachment(fb.getDepthTextureView());
            descriptor.withRenderArea(new RenderPass.RenderArea(0, 0, fb.width, fb.height));

            return commandEncoder.createRenderPass(descriptor.build());
        }

        return operation.call(commandEncoder, label, colorTexture, clearColor, depthTexture, clearDepth);
    }

    @WrapOperation(
        method = "lambda$addMainPass$0",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;executeClassicTransparency("+
                "Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;"+
                "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;"+
                "Lcom/mojang/renderpearl/api/commands/RenderPass;"+
            ")V"
        )
    )
    void deferTranslucentTerrainRendering(
        LevelRenderer instance, ChunkSectionsToRender chunkSectionsToRender, FeatureRenderDispatcher.PreparedFrame featureFrame, RenderPass renderPass,
        Operation<Void> operation
    ) {
        Pipeline p = Pipelines.getCurrent();
        if (p != null) return;

        operation.call(instance, chunkSectionsToRender, featureFrame, renderPass);
    }

    @Inject(
        method = "lambda$addMainPass$0",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;executeOutline("+
                "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;"+
            ")V"
        )
    )
    void renderTranslucentTerrain(
        CallbackInfo ci,
        @Local ChunkSectionsToRender chunkSectionsToRender,
        @Local FeatureRenderDispatcher.PreparedFrame featureFrame
    ) {
        Pipeline p = Pipelines.getCurrent();
        if (p == null) return;

        var renderArea = new RenderPass.RenderArea(0, 0, p.targets.main().width, p.targets.main().height);
        var commandEncoder = RenderSystem.getDevice().createCommandEncoder();

        if (!CanPipe.textureViewsAreEqual(p.targets.translucentTerrain().getDepthTextureView(), p.targets.solid().getDepthTextureView())) {
            ((CommandEncoderExtended) commandEncoder).canpipe_copyTextureToTexture(
                p.targets.solid().getDepthTexture(), p.targets.translucentTerrain().getDepthTexture(),
                0, 0, 0, 0, 0, renderArea.width(), renderArea.height(),
                ((GpuTextureViewExtended) p.targets.solid().getDepthTextureView()).canpipe_baseArrayLayer(),
                ((GpuTextureViewExtended) p.targets.translucentTerrain().getDepthTextureView()).canpipe_baseArrayLayer()
            );
        }

        if (
            !CanPipe.textureViewsAreEqual(p.targets.translucentItemEntity().getDepthTextureView(), p.targets.solid().getDepthTextureView()) &&
            !CanPipe.textureViewsAreEqual(p.targets.translucentItemEntity().getDepthTextureView(), p.targets.translucentTerrain().getDepthTextureView())
        ) {
            ((CommandEncoderExtended) commandEncoder).canpipe_copyTextureToTexture(
                p.targets.solid().getDepthTexture(), p.targets.translucentItemEntity().getDepthTexture(),
                0, 0, 0, 0, 0, renderArea.width(), renderArea.height(),
                ((GpuTextureViewExtended) p.targets.solid().getDepthTextureView()).canpipe_baseArrayLayer(),
                ((GpuTextureViewExtended) p.targets.translucentItemEntity().getDepthTextureView()).canpipe_baseArrayLayer()
            );
        }

        if (
            !CanPipe.textureViewsAreEqual(p.targets.translucentParticles().getDepthTextureView(), p.targets.solid().getDepthTextureView()) &&
            !CanPipe.textureViewsAreEqual(p.targets.translucentParticles().getDepthTextureView(), p.targets.translucentTerrain().getDepthTextureView()) &&
            !CanPipe.textureViewsAreEqual(p.targets.translucentParticles().getDepthTextureView(), p.targets.translucentItemEntity().getDepthTextureView())
        ) {
            ((CommandEncoderExtended) commandEncoder).canpipe_copyTextureToTexture(
                p.targets.solid().getDepthTexture(), p.targets.translucentParticles().getDepthTexture(),
                0, 0, 0, 0, 0, renderArea.width(), renderArea.height(),
                ((GpuTextureViewExtended) p.targets.solid().getDepthTextureView()).canpipe_baseArrayLayer(),
                ((GpuTextureViewExtended) p.targets.translucentParticles().getDepthTextureView()).canpipe_baseArrayLayer()
            );
        }

        this.executeClassicTransparency(chunkSectionsToRender, featureFrame, null /* no renderpass, see mixins below */);
    }

    @WrapOperation(
        method = "executeClassicTransparency",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;executeTranslucent(Lcom/mojang/renderpearl/api/commands/RenderPass;)V")
    )
    void createRenderPassForTranslucentFeatures(
        FeatureRenderDispatcher.PreparedFrame instance, RenderPass renderPass, Operation<Void> operation
    ) {
        Pipeline p = Pipelines.getCurrent();
        if (p == null) {
            operation.call(instance, renderPass);
            return;
        }

        if (renderPass != null) throw new RuntimeException("Expected renderPass to be null");

        FeatureFrameContext context = Objects.requireNonNull(((FeatureRenderDispatcherPreparedFrameAccessor) instance).canpipe_getContext());
        SubmitNodeStorage submitNodeStorage = Objects.requireNonNull(((FeatureRenderDispatcherPreparedFrameAccessor) instance).canpipe_getSubmitNodeStorage());

        var descriptor = RenderPassDescriptor.builder(() -> "Translucent Features");
        for (var colorAttachment : p.targets.solid().colorTextureViews) { descriptor.withColorAttachment(colorAttachment); }
        descriptor.withDepthAttachment(p.targets.solid().getDepthTextureView());
        descriptor.withRenderArea(new RenderPass.RenderArea(0, 0, p.targets.solid().width, p.targets.solid().height));

        try (RenderPass solidRenderPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(descriptor.build())) {
            RenderSystem.bindDefaultUniforms(solidRenderPass);

            for (SubmitNodeCollection collection : submitNodeStorage.getSubmitsPerOrder().values()) {
                ((FeatureRenderDispatcherPreparedFrameAccessor) instance).canpipe_invokeExecutePhase(collection.shadows, context, solidRenderPass);
                ((FeatureRenderDispatcherPreparedFrameAccessor) instance).canpipe_invokeExecutePhase(collection.translucentModels, context, solidRenderPass);
                ((FeatureRenderDispatcherPreparedFrameAccessor) instance).canpipe_invokeExecutePhase(collection.nameTags, context, solidRenderPass);
                ((FeatureRenderDispatcherPreparedFrameAccessor) instance).canpipe_invokeExecutePhase(collection.texts, context, solidRenderPass);
                ((FeatureRenderDispatcherPreparedFrameAccessor) instance).canpipe_invokeExecutePhase(collection.translucentCustomGeometry, context, solidRenderPass);
            }
            if (p.fabulousTargets == null) {
                for (SubmitNodeCollection collection : submitNodeStorage.getSubmitsPerOrder().values()) {
                    ((FeatureRenderDispatcherPreparedFrameAccessor) instance).canpipe_invokeExecutePhase(collection.shapeOutlines, context, solidRenderPass);
                    ((FeatureRenderDispatcherPreparedFrameAccessor) instance).canpipe_invokeExecutePhase(collection.translucentGizmos, context, solidRenderPass);
                }
            }
            for (SubmitNodeCollection collection : submitNodeStorage.getSubmitsPerOrder().values()) {
                // ((FeatureRenderDispatcherPreparedFrameAccessor) instance).canpipe_invokeExecutePhase(collection.translucentBlocksAndItems, context, solidRenderPass);
                ((FeatureRenderDispatcherPreparedFrameAccessor) instance).canpipe_invokeExecutePhase(collection.breakingOverlay, context, solidRenderPass);
                // ((FeatureRenderDispatcherPreparedFrameAccessor) instance).canpipe_invokeExecutePhase(collection.waterMask, context, solidRenderPass);  // see below
            }
        }

        if (p.fabulousTargets != null) {
            descriptor = RenderPassDescriptor.builder(() -> "Shape Outlines");
            for (var colorAttachment : p.fabulousTargets.translucentItemEntity().colorTextureViews) { descriptor.withColorAttachment(colorAttachment); }
            descriptor.withDepthAttachment(p.fabulousTargets.translucentItemEntity().getDepthTextureView());
            descriptor.withRenderArea(new RenderPass.RenderArea(0, 0, p.fabulousTargets.translucentItemEntity().width, p.fabulousTargets.translucentItemEntity().height));

            try (RenderPass OutlinesRenderPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(descriptor.build())) {
                for (SubmitNodeCollection collection : submitNodeStorage.getSubmitsPerOrder().values()) {
                    ((FeatureRenderDispatcherPreparedFrameAccessor) instance).canpipe_invokeExecutePhase(collection.shapeOutlines, context, OutlinesRenderPass);
                    ((FeatureRenderDispatcherPreparedFrameAccessor) instance).canpipe_invokeExecutePhase(collection.translucentGizmos, context, OutlinesRenderPass);
                }
            }
        }

        descriptor = RenderPassDescriptor.builder(() -> "Translucent Blocks and Items");
        for (var colorAttachment : p.targets.translucentItemEntity().colorTextureViews) { descriptor.withColorAttachment(colorAttachment); }
        descriptor.withDepthAttachment(p.targets.translucentItemEntity().getDepthTextureView());
        descriptor.withRenderArea(new RenderPass.RenderArea(0, 0, p.targets.translucentItemEntity().width, p.targets.translucentItemEntity().height));

        try (RenderPass itemEntityRenderPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(descriptor.build())) {
            RenderSystem.bindDefaultUniforms(itemEntityRenderPass);

            for (SubmitNodeCollection collection : submitNodeStorage.getSubmitsPerOrder().values()) {
                ((FeatureRenderDispatcherPreparedFrameAccessor) instance).canpipe_invokeExecutePhase(collection.translucentBlocksAndItems, context, itemEntityRenderPass);
            }
        }

        descriptor = RenderPassDescriptor.builder(() -> "Water Mask");
        for (var colorAttachment : p.targets.translucentTerrain().colorTextureViews) { descriptor.withColorAttachment(colorAttachment); }
        descriptor.withDepthAttachment(p.targets.translucentTerrain().getDepthTextureView());
        descriptor.withRenderArea(new RenderPass.RenderArea(0, 0, p.targets.translucentTerrain().width, p.targets.translucentTerrain().height));

        if (instance.hasAnyWaterMask()) {
            try (RenderPass translucentTerrainRenderPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(descriptor.build())) {
                RenderSystem.bindDefaultUniforms(translucentTerrainRenderPass);

                for (SubmitNodeCollection collection : submitNodeStorage.getSubmitsPerOrder().values()) {
                    ((FeatureRenderDispatcherPreparedFrameAccessor) instance).canpipe_invokeExecutePhase(collection.waterMask, context, translucentTerrainRenderPass);
                }
            }
        }
    }

    @WrapOperation(
        method = "executeClassicTransparency",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;renderGroup("+
            "Lnet/minecraft/client/renderer/chunk/ChunkSectionLayerGroup;"+
            "Lcom/mojang/renderpearl/api/commands/RenderPass;"+
            "Lcom/mojang/renderpearl/api/textures/GpuSampler;"+
            "Lcom/mojang/renderpearl/api/textures/GpuTextureView;"+
            "Z"+
        ")V")
    )
    void createRenderPassForTranslucentTerrain(
        ChunkSectionsToRender instance, ChunkSectionLayerGroup group, RenderPass renderPass, GpuSampler sampler, GpuTextureView blockAtlas, boolean renderWireframeTerrain,
        Operation<Void> operation
    ) {
        Pipeline p = Pipelines.getCurrent();
        if (p == null) {
            operation.call(instance, group, renderPass, sampler, blockAtlas, renderWireframeTerrain);
            return;
        }

        if (renderPass != null) throw new RuntimeException("Expected renderPass to be null");

        var descriptor = RenderPassDescriptor.builder(() -> "Translucent Terrain");
        for (var colorAttachment : p.targets.translucentTerrain().colorTextureViews) { descriptor.withColorAttachment(colorAttachment); }
        descriptor.withDepthAttachment(p.targets.translucentTerrain().getDepthTextureView());
        descriptor.withRenderArea(new RenderPass.RenderArea(0, 0, p.targets.translucentTerrain().width, p.targets.translucentTerrain().height));

        try (RenderPass newRenderPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(descriptor.build())) {
            RenderSystem.bindDefaultUniforms(newRenderPass);
            operation.call(instance, group, newRenderPass, sampler, blockAtlas, renderWireframeTerrain);
        }
    }

    @WrapOperation(
        method = "executeClassicTransparency",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;executeTranslucentAfterTerrain(Lcom/mojang/renderpearl/api/commands/RenderPass;)V")
    )
    void createRenderPassForAfterTerrainTranslucent(FeatureRenderDispatcher.PreparedFrame instance, RenderPass renderPass, Operation<Void> operation) {
        Pipeline p = Pipelines.getCurrent();
        if (p == null) {
            operation.call(instance, renderPass);
            return;
        }

        if (renderPass != null) throw new RuntimeException("Expected renderPass to be null");

        var descriptor = RenderPassDescriptor.builder(() -> "Translucent Particles");
        for (var colorAttachment : p.targets.translucentParticles().colorTextureViews) { descriptor.withColorAttachment(colorAttachment); }
        descriptor.withDepthAttachment(p.targets.translucentParticles().getDepthTextureView());
        descriptor.withRenderArea(new RenderPass.RenderArea(0, 0, p.targets.translucentParticles().width, p.targets.translucentParticles().height));

        try (RenderPass newRenderPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(descriptor.build())) {
            RenderSystem.bindDefaultUniforms(newRenderPass);
            operation.call(instance, newRenderPass);
        }
    }

    @WrapOperation(
        method = "executeClassicTransparency",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/CloudRenderer;render(Lnet/minecraft/client/CloudStatus;Lcom/mojang/renderpearl/api/commands/RenderPass;)V")
    )
    void createRenderPassForClouds(CloudRenderer instance, CloudStatus cloudStatus, RenderPass renderPass, Operation<Void> operation) {
        Pipeline p = Pipelines.getCurrent();
        if (p == null) {
            operation.call(instance, cloudStatus, renderPass);
            return;
        }

        if (renderPass != null) throw new RuntimeException("Expected renderPass to be null");

        var descriptor = RenderPassDescriptor.builder(() -> "Translucent Particles");
        for (var colorAttachment : p.targets.clouds().colorTextureViews) { descriptor.withColorAttachment(colorAttachment); }
        descriptor.withDepthAttachment(p.targets.clouds().getDepthTextureView());
        descriptor.withRenderArea(new RenderPass.RenderArea(0, 0, p.targets.clouds().width, p.targets.clouds().height));

        try (RenderPass newRenderPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(descriptor.build())) {
            RenderSystem.bindDefaultUniforms(newRenderPass);
            operation.call(instance, cloudStatus, newRenderPass);
        }
    }

    @WrapOperation(
        method = "executeClassicTransparency",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/WeatherEffectRenderer;render("+
            "Lnet/minecraft/client/renderer/state/level/WeatherRenderState;"+
            "Lcom/mojang/renderpearl/api/commands/RenderPass;"+
        ")V")
    )
    void createRenderPassForWeather(WeatherEffectRenderer instance, WeatherRenderState state, RenderPass renderPass, Operation<Void> operation) {
        Pipeline p = Pipelines.getCurrent();
        if (p == null) {
            operation.call(instance, state, renderPass);
            return;
        }

        if (renderPass != null) throw new RuntimeException("Expected renderPass to be null");

        var descriptor = RenderPassDescriptor.builder(() -> "Weather");
        for (var colorAttachment : p.targets.weather().colorTextureViews) { descriptor.withColorAttachment(colorAttachment); }
        descriptor.withDepthAttachment(p.targets.weather().getDepthTextureView());
        descriptor.withRenderArea(new RenderPass.RenderArea(0, 0, p.targets.weather().width, p.targets.weather().height));

        try (RenderPass newRenderPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(descriptor.build())) {
            RenderSystem.bindDefaultUniforms(newRenderPass);
            operation.call(instance, state, newRenderPass);
        }
    }

    @WrapOperation(
        method = "executeClassicTransparency",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/WorldBorderRenderer;render("+
            "Lnet/minecraft/client/renderer/state/level/WorldBorderRenderState;"+
            "Lcom/mojang/renderpearl/api/commands/RenderPass;"+
            "Lnet/minecraft/world/phys/Vec3;"+
            "D"+
        ")V")
    )
    void createRenderPassForWorldBorder(
        WorldBorderRenderer instance, WorldBorderRenderState state, RenderPass renderPass, Vec3 cameraPos, double renderDistance, Operation<Void> operation
    ) {
        Pipeline p = Pipelines.getCurrent();
        if (p == null) {
            operation.call(instance, state, renderPass, cameraPos, renderDistance);
            return;
        }

        if (renderPass != null) throw new RuntimeException("Expected renderPass to be null");

        var descriptor = RenderPassDescriptor.builder(() -> "World Border");
        for (var colorAttachment : p.targets.weather().colorTextureViews) { descriptor.withColorAttachment(colorAttachment); }
        descriptor.withDepthAttachment(p.targets.weather().getDepthTextureView());
        descriptor.withRenderArea(new RenderPass.RenderArea(0, 0, p.targets.weather().width, p.targets.weather().height));

        try (RenderPass newRenderPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(descriptor.build())) {
            RenderSystem.bindDefaultUniforms(newRenderPass);
            operation.call(instance, state, newRenderPass, cameraPos, renderDistance);
        }
    }

    @ModifyExpressionValue(
        method = "extractSectionDrawGroups",
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;getVertexFormatBinding(I)Lcom/mojang/renderpearl/api/vertex/VertexFormat;"
        )
    )
    VertexFormat changeVertexSizeOnExtractSectionDrawGroups(VertexFormat vertexFormat) {
        var p = Pipelines.getCurrent();
        if (p != null) {
            vertexFormat = CanPipe.VertexFormats.BLOCK;  // Used only for vertexFormat.getVertexSize()
        }
        return vertexFormat;
    }

    @WrapOperation(
        method = "lambda$addMainPass$0",
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/renderpearl/api/device/GpuDevice;createSampler("+
                "Lcom/mojang/renderpearl/api/textures/AddressMode;"+
                "Lcom/mojang/renderpearl/api/textures/AddressMode;"+
                "Lcom/mojang/renderpearl/api/textures/FilterMode;"+
                "Lcom/mojang/renderpearl/api/textures/FilterMode;"+
                "I"+
                "Ljava/util/OptionalDouble;"+
            ")Lcom/mojang/renderpearl/api/textures/GpuSampler;"
        )
    )
    GpuSampler onCreateSampler(GpuDevice device, AddressMode u, AddressMode v, FilterMode min, FilterMode mag, int maxAnisotropy, OptionalDouble maxLod, Operation<GpuSampler> operation) {
        Pipeline p = Pipelines.getCurrent();
        if (p != null) {
            min = FilterMode.NEAREST;
            mag = FilterMode.NEAREST;
            maxAnisotropy = 1;
            maxLod = OptionalDouble.empty();
        }
        return operation.call(device, u, v, min, mag, maxAnisotropy, maxLod);
    }

    @ModifyExpressionValue(
        method = {"visibleSections", "clearVisibleSections", "extractSectionDrawGroups", "scheduleTranslucentSectionResort"},
        require = 1+1+1+5,
        at = @At(
            value= "FIELD",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;visibleSections:Lit/unimi/dsi/fastutil/objects/ObjectArrayList;"
        )
    )
    ObjectArrayList<SectionRenderDispatcher.RenderSection> replaceVisibleSections(ObjectArrayList<SectionRenderDispatcher.RenderSection> original) {
        if (this.canpipe_currentShadowCascadeIdx >= 0) {
            return this.canpipe_visibleSections[this.canpipe_currentShadowCascadeIdx];
        }
        return original;
    }

   @ModifyExpressionValue(
        method = {"nearbyVisibleSections", "clearVisibleSections", "scheduleTranslucentSectionResort"},
        require = 1+1+1,
        at = @At(
            value= "FIELD",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;nearbyVisibleSections:Lit/unimi/dsi/fastutil/objects/ObjectArrayList;"
        )
    )
    ObjectArrayList<SectionRenderDispatcher.RenderSection> replaceNearbyVisibleSections(ObjectArrayList<SectionRenderDispatcher.RenderSection> original) {
        if (this.canpipe_currentShadowCascadeIdx >= 0) {
            return this.canpipe_nearbyVisibleSectionsSink;
        }
        return original;
    }

    @ModifyExpressionValue(
        method = "submitEntities",
        at = @At(
            value = "FIELD",
            target = "Lnet/minecraft/client/renderer/state/level/LevelRenderState;entityRenderStates:Ljava/util/List;"
        )
    )
    List<EntityRenderState> replaceEntityRenderStates(List<EntityRenderState> entityRenderStates) {
        int cascade = this.canpipe_currentShadowCascadeIdx;
        if (cascade >= 0) {
            return ((LevelRenderStateExtended) this.levelRenderState).canpipe_getEntityRenderStates()[cascade];
        }
        return entityRenderStates;
    }

}
