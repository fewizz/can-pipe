package fewizz.canpipe.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import com.mojang.renderpearl.api.commands.RenderPass;

import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.feature.phase.FeatureRenderPhase;

@Mixin(FeatureRenderDispatcher.PreparedFrame.class)
public interface FeatureRenderDispatcherPreparedFrameAccessor {

    @Invoker("executePhase") void canpipe_invokeExecutePhase(final FeatureRenderPhase<?> phase, final FeatureFrameContext context, final RenderPass renderPass);

    @Accessor("context") FeatureFrameContext canpipe_getContext();

    @Accessor("submitNodeStorage") SubmitNodeStorage canpipe_getSubmitNodeStorage();

}
