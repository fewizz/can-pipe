package fewizz.canpipe.pipeline.load;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.BiFunction;
import java.util.function.Function;

import org.joml.Vector2i;

import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;

import blue.endless.jankson.JsonObject;
import fewizz.canpipe.CanPipe;
import fewizz.canpipe.pipeline.ClearPass;
import fewizz.canpipe.pipeline.Framebuffer;
import fewizz.canpipe.pipeline.Pass;
import fewizz.canpipe.pipeline.ProgramPass;
import fewizz.canpipe.pipeline.Texture;
import fewizz.canpipe.util.JanksonUtils;
import net.minecraft.resources.Identifier;

public class PassLoader {

    public static CompletableFuture<Optional<Pass>> load(
        Identifier pipelineLocation,
        JsonObject json,
        Function<String, Object> optionValueByName,
        Function<String, Optional<Framebuffer>> getOrLoadOptionalFramebuffer,
        BiFunction<String, Framebuffer, CompletableFuture<CompiledRenderPipeline>> getOrLoadProgram,
        Function<String, Optional<Texture>> getOrLoadPipelineOrResourcepackTexture,
        Executor executor
    ) {
        String toggleConfig = json.get(String.class, "toggleConfig");

        // pass is disabled, skipping
        if (toggleConfig != null && !(boolean) optionValueByName.apply(toggleConfig)) {
            return CompletableFuture.completedFuture(Optional.empty());
        }

        String passName = json.get(String.class, "name");
        Objects.requireNonNull(passName);
        String framebufferName = json.get(String.class, "framebuffer");
        Optional<Framebuffer> possibleFramebuffer = getOrLoadOptionalFramebuffer.apply(framebufferName);
        if (possibleFramebuffer.isEmpty()) {
            // canvas behaviour
            CanPipe.LOGGER.warn("Couldn't find framebuffer \""+framebufferName +"\", pass \""+passName+"\" will be skipped");
            return CompletableFuture.completedFuture(Optional.empty());
        }

        Framebuffer framebuffer = possibleFramebuffer.get();

        String programName = json.get(String.class, "program");
        Objects.requireNonNull(programName);
        Identifier id = pipelineLocation.withPath(passName);

        if (programName.equals("frex_clear")) {
            return CompletableFuture.completedFuture(Optional.of(new ClearPass(id, framebuffer)));
        }

        List<Optional<Texture>> samplerTextures = new ArrayList<>();
        for (String s : JanksonUtils.listOfStrings(json, "samplerImages")) {
            samplerTextures.add(getOrLoadPipelineOrResourcepackTexture.apply(s));
        }

        int size = json.getInt("size", 0);
        Vector2i extent = new Vector2i(
            json.getInt("width", size),
            json.getInt("height", size)
        );
        int lod = json.getInt("lod", 0);
        int layer = json.getInt("layer", 0);

        var futureCompiledRenderPipeline = getOrLoadProgram.apply(programName, framebuffer);

        var layoutBuilder = RenderPassLayout.builder(passName);
        var subpass = layoutBuilder.withSubpass("");
        for (var colorAttachment : framebuffer.colorTextures) {
            subpass.withColorAttachment(layoutBuilder.withAttachment(colorAttachment.getFormat()));
        }
        if (framebuffer.getDepthTexture() != null) {
            subpass.withDepthAttachment(layoutBuilder.withAttachment(framebuffer.getDepthTexture().getFormat()));
        }
        var renderPassLayout = layoutBuilder.build();

        return futureCompiledRenderPipeline.thenApplyAsync(
            (CompiledRenderPipeline compiledRenderPipeline) -> {
                return Optional.of(new ProgramPass(id, framebuffer, compiledRenderPipeline, renderPassLayout, samplerTextures, extent, lod, layer));
            },
            executor
        );
    }

}
