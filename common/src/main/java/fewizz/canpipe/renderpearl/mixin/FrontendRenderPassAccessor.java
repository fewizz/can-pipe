package fewizz.canpipe.renderpearl.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.frontend.FrontendRenderPass;

@Mixin(FrontendRenderPass.class)
public interface FrontendRenderPassAccessor {

    @Accessor("attachmentTextureViews")
    List<GpuTextureView> canpipe_getAttachmentTextureViews();

}
