package fewizz.canpipe.renderpearl.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;

import fewizz.canpipe.renderpearl.GpuDeviceExtended;

@Mixin(RenderPassLayout.Builder.Subpass.class)
public class RenderPassLayoutBuilderSubpassMixin {

    @ModifyConstant(
        method = "withColorAttachment(Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout$Builder$Attachment;I)Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout$Builder$Subpass;",
        constant = @Constant(intValue = 4)
    )
    int actuallyCheckDeviceColorAttachmentsLimit(int maxColorAttachment) {
        var limits = ((GpuDeviceExtended) RenderSystem.getDevice()).canpipe_getDeviceInfoExtended().limits();
        return limits.maxColorAttachments();
    }

    @ModifyArg(
        method = "withColorAttachment(Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout$Builder$Attachment;I)Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout$Builder$Subpass;",
        at = @At(
            value = "INVOKE",
            target = "Ljava/lang/IllegalArgumentException;<init>",
            ordinal = 0
        ),
        index = 0
    )
    String fixExceptionMessage(String msg) {
        if (msg.endsWith("maximum 4")) {
            var limits = ((GpuDeviceExtended) RenderSystem.getDevice()).canpipe_getDeviceInfoExtended().limits();
            msg = msg.substring(0, msg.length()-1) + limits.maxColorAttachments();
        }
        return msg;
    }

}
