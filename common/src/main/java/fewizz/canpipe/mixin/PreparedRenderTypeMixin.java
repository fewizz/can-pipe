package fewizz.canpipe.mixin;

import java.util.List;

import org.apache.commons.lang3.tuple.Pair;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;

import fewizz.canpipe.mixininterface.LevelRendererExtended;
import fewizz.canpipe.pipeline.MaterialProgramProvider;
import fewizz.canpipe.pipeline.Pipeline;
import fewizz.canpipe.pipeline.Pipelines;
import fewizz.canpipe.renderpearl.mixin.FrontendRenderPassAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.PreparedRenderType.Texture;

@Mixin(PreparedRenderType.class)
public class PreparedRenderTypeMixin {

    @Shadow @Final public List<PreparedRenderType.Texture> textures;

    @Inject(method = "draw", at = @At(value = "HEAD"), cancellable = true)
    void ignoreNonManagedPipelineWhenRenderingShadows(
        CallbackInfo ci, @Local RenderPipeline renderPipeline
    ) {
        Pipeline p = Pipelines.getCurrent();
        boolean renderingShadows = ((LevelRendererExtended) Minecraft.getInstance().levelRenderer).canpipe_getCurrentShadowCascadeIdx() >= 0;

        if (p != null && renderingShadows) {
            MaterialProgramProvider provider = p.getMaterialProgramProvider(renderPipeline);
            if (provider == null) {  // Not managed, skipping
                ci.cancel();
            }
        }
    }

    @WrapOperation(
        method = "draw",
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/RenderSystem;getCompiledPipeline("+
                "Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;"+
            ")Lcom/mojang/renderpearl/api/pipeline/CompiledRenderPipeline;"
        )
    )
    CompiledRenderPipeline replaceRenderPipeline(
        RenderPipeline pipeline,
        Operation<CompiledRenderPipeline> operation,
        @Local RenderPass renderPass
    ) {
        Pipeline p = Pipelines.getCurrent();
        if (p != null) {
            MaterialProgramProvider provider = p.getMaterialProgramProvider(pipeline);
            if (provider != null) {
                var colorAttachments = ((FrontendRenderPassAccessor) renderPass).canpipe_getColorAttachments();
                var colorFormats = colorAttachments.stream().map(cts -> cts.textureView().texture().getFormat()).toList();
                var depthFormat = GpuFormat.D32_FLOAT;
                return provider.getOrCreateCompiledRenderPipeline(Pair.of(colorFormats, depthFormat));
            }
        }
        return operation.call(pipeline);
    }

    @Inject(
        method = "draw",
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/RenderSystem;bindDefaultUniforms(Lcom/mojang/renderpearl/api/commands/RenderPass;)V"
        )
    )
    void bindUniforms(CallbackInfo ci, @Local RenderPipeline renderPipeline, @Local RenderPass renderPass) {
        Pipeline p = Pipelines.getCurrent();
        if (p != null) {
            MaterialProgramProvider provider = p.getMaterialProgramProvider(renderPipeline);
            if (provider != null) {
                var sampler0 = this.textures.stream().filter(t -> t.name().equals("Sampler0")).findFirst().map(Texture::textureView).orElse(null);
                p.bindUniforms(renderPass, p.targets.solid(), sampler0, true);
            }
        }
    }

}
