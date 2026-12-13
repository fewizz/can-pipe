package fewizz.canpipe.renderpearl.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.frontend.FrontendRenderPass;

import fewizz.canpipe.pipeline.Pipelines;

@Mixin(FrontendRenderPass.class)
public class FrontendRenderPassMixin {

    @Unique private boolean canpipe_dontCheckThatTextureIsNotUsedAsAttachment;

    @Inject(method = "<init>", at = @At("RETURN"))
    void onInit(CallbackInfo ci) {
        // Too many corner cases
        // Let's pray to vulkan validator instead :pray:
        this.canpipe_dontCheckThatTextureIsNotUsedAsAttachment = Pipelines.getCurrent() != null;
    }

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
        return throwError && !this.canpipe_dontCheckThatTextureIsNotUsedAsAttachment;
    }

}
