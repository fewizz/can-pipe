package fewizz.canpipe.mixin.renderpasslayout;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;

import fewizz.canpipe.pipeline.Pipeline;
import fewizz.canpipe.pipeline.Pipelines;
import net.minecraft.client.renderer.PostPass;

@Mixin(PostPass.class)
public class PostPassMixin {

    @ModifyArg (
        method = "lambda$addToFrame$1",
        at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;createRenderPass"),
        index = 1
    )
    private static RenderPassLayout addToFrame(
        RenderPassLayout layout,
        @Local RenderTarget outputTarget
    ) {
        Pipeline p = Pipelines.getCurrent();
        if (p != null && outputTarget == p.targets.main()) {
            layout = p.mainLayouts.replacementFor(layout);
        }
        return layout;
    }

}
