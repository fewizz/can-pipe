package fewizz.canpipe.renderpearl.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.frontend.FrontendRenderPass;

import fewizz.canpipe.renderpearl.GpuTextureViewExtended;

@Mixin(FrontendRenderPass.class)
public class FrontendRenderPassMixin {

    @Shadow @Final List<GpuTextureView> attachmentTextureViews;

    @ModifyExpressionValue(
        method = "setUniform("+
            "Ljava/lang/String;"+
            "Lcom/mojang/renderpearl/api/textures/GpuTextureView;"+
            "Lcom/mojang/renderpearl/api/textures/GpuSampler;"+
        ")V",
        at = @At(
            value = "INVOKE",
            target = "Ljava/util/List;contains(Ljava/lang/Object;)Z"
        )
    )
    boolean onSetUniformAlsoCheckIfSampledTextureViewHasSameLayerAsAnAttachment(boolean throwError, @Local GpuTextureView textureView) {
        if (textureView.mipLevels() > 1) {  // Don't check, shaders can access other mip levels
            throwError = false;
        }
        else {
            throwError &=
                this.attachmentTextureViews.stream().anyMatch(attachment ->  // also check mip and array layer
                    attachment.texture() == textureView.texture() &&
                    attachment.baseMipLevel() == textureView.baseMipLevel() &&
                    ((GpuTextureViewExtended) attachment).canpipe_baseArrayLayer() == ((GpuTextureViewExtended) textureView).canpipe_baseArrayLayer()
                );
        }
        return throwError;
    }

}
