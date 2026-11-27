package fewizz.canpipe.renderpearl.mixin;

import java.util.Map;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;

@Mixin(PipelineCache.class)
public interface PipelineCacheAccessor {

    @Accessor("shaderSource")
    ShaderSource canpipe_getShaderSource();

    @Accessor("cache")
    Map<PipelineCache.Key, CompiledRenderPipeline> canpipe_getCache();

}
