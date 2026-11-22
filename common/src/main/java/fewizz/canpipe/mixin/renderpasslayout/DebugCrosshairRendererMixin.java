package fewizz.canpipe.mixin.renderpasslayout;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.mojang.renderpearl.api.pipeline.RenderPassLayout;

import fewizz.canpipe.pipeline.Pipeline;
import fewizz.canpipe.pipeline.Pipelines;
import net.minecraft.client.renderer.DebugCrosshairRenderer;

@Mixin(DebugCrosshairRenderer.class)
public class DebugCrosshairRendererMixin {

    @ModifyArg (
        method = "render",
        at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;createRenderPass"),
        index = 1
    )
    RenderPassLayout render3dHud(RenderPassLayout layout) {
        Pipeline p = Pipelines.getCurrent();
        if (p != null) {
            layout = p.mainLayouts.replacementFor(layout);
        }
        return layout;
    }

}