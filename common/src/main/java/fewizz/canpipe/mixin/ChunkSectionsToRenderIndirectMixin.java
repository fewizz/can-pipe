package fewizz.canpipe.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.At.Shift;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.api.textures.GpuTextureView;

import fewizz.canpipe.pipeline.Framebuffer;
import fewizz.canpipe.pipeline.MaterialProgramProvider;
import fewizz.canpipe.pipeline.Pipeline;
import fewizz.canpipe.pipeline.Pipelines;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.texture.TextureAtlas;

@Mixin(ChunkSectionsToRender.DrawIndirect.class)
public class ChunkSectionsToRenderIndirectMixin {

    @WrapOperation(
        method = "render",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;getCompiledPipeline")
    )
    CompiledRenderPipeline onGetCompiledPipeline(
        RenderPipeline pipeline,
        RenderPassLayout.Subpass subpass,
        Operation<CompiledRenderPipeline> operation,
        @Share("canpipe_originalRenderPipeline") LocalRef<RenderPipeline> canpipe_originalRenderPipeline,
        @Local ChunkSectionLayer layer
    ) {
        Pipeline p = Pipelines.getCurrent();
        if (p != null) {
            canpipe_originalRenderPipeline.set(pipeline);
            MaterialProgramProvider provider = p.getMaterialProgramProvider(pipeline);
            if (provider != null) {
                Framebuffer fb = p.shadowFramebufferOr(layer.translucent() ? p.targets.translucentTerrain() : p.targets.solid());
                return provider.getOrCreateCompiledRenderPipeline(fb.getFormats());
            }
        }
        return operation.call(pipeline, subpass);
    }

    @Inject(
        method = "render",
        at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/RenderPass;setPipeline", shift = Shift.AFTER)
    )
    void onSetPipeline(
        CallbackInfo ci,
        @Local RenderPass renderPass,
        @Share("canpipe_originalRenderPipeline") LocalRef<RenderPipeline> canpipe_originalRenderPipeline,
        @Local ChunkSectionLayer layer
    ) {
        Pipeline p = Pipelines.getCurrent();
        if (p != null) {
            Framebuffer fb = p.shadowFramebufferOr(layer.translucent() ? p.targets.translucentTerrain() : p.targets.solid());
            Minecraft mc = Minecraft.getInstance();
            @SuppressWarnings("deprecation")
            GpuTextureView blockAtlas = mc.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).textureView();
            Pipeline.bindSpritesExtentsSampler(renderPass, blockAtlas);
            p.bindUniforms(renderPass, fb, false);
        }
    }

}
