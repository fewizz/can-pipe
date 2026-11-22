package fewizz.canpipe.mixin;

import org.apache.commons.lang3.tuple.Pair;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;

import fewizz.canpipe.pipeline.MaterialProgramProvider;
import fewizz.canpipe.pipeline.Pipeline;
import fewizz.canpipe.pipeline.Pipelines;
import fewizz.canpipe.renderpearl.mixin.FrontendRenderPassAccessor;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;

@Mixin(PreparedRenderType.class)
public class PreparedRenderTypeMixin {

    // TODO
    @WrapOperation(
        method = "draw",
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/RenderSystem;getCompiledPipeline"
        )
    )
    CompiledRenderPipeline replaceRenderPipeline(
        RenderPipeline pipeline,
        RenderPassLayout.Subpass subpass,
        Operation<CompiledRenderPipeline> operation,
        @Local RenderPass renderPass
    ) {
        Pipeline p = Pipelines.getCurrent();
        if (p != null) {
            MaterialProgramProvider provider = p.getMaterialProgramProvider(pipeline);
            if (provider != null) {
                var attachments = ((FrontendRenderPassAccessor) renderPass).canpipe_getAttachmentTextureViews();
                var colorFormats = subpass.colorAttachments().intStream().mapToObj(idx -> attachments.get(idx).texture().getFormat()).toList();
                var depthFormat = subpass.depthStencilAttachment() != -1 ? attachments.get(subpass.depthStencilAttachment()).texture().getFormat() : null;
                return provider.getOrCreateCompiledRenderPipeline(Pair.of(colorFormats, depthFormat));
            }
        }
        return operation.call(pipeline, subpass);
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
                Pipeline.bindSpritesExtentsSampler(renderPass, p.targets.solid().getColorTextureView());
                p.bindUniforms(renderPass, p.targets.solid(), true);
            }
        }
    }

}
