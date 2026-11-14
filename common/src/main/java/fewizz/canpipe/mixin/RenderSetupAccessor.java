package fewizz.canpipe.mixin;

import java.util.Map;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.mojang.blaze3d.pipeline.RenderPipeline;

import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.rendertype.RenderSetup;

@Mixin(RenderSetup.class)
public interface RenderSetupAccessor {

    @Accessor("textures") Map<String, RenderSetup.TextureBinding> canpipe_getTextures();

    @Accessor("pipelineProvider") Function<@Nullable OitStage, RenderPipeline> canpipe_getPipelineProvider();

}
