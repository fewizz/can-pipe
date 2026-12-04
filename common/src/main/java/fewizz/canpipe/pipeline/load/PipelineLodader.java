package fewizz.canpipe.pipeline.load;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.function.BiFunction;
import java.util.function.Function;

import org.apache.commons.io.IOUtils;
import org.apache.commons.lang3.tuple.Pair;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;

import blue.endless.jankson.JsonObject;
import fewizz.canpipe.CanPipe;
import fewizz.canpipe.pipeline.Framebuffer;
import fewizz.canpipe.pipeline.OptionGroup;
import fewizz.canpipe.pipeline.Pass;
import fewizz.canpipe.pipeline.Pipeline;
import fewizz.canpipe.pipeline.Pipeline.MaterialProgram;
import fewizz.canpipe.pipeline.Program;
import fewizz.canpipe.pipeline.RawPipeline;
import fewizz.canpipe.pipeline.StagedPasses;
import fewizz.canpipe.pipeline.Texture;
import fewizz.canpipe.renderpearl.GpuTextureViewExtended;
import fewizz.canpipe.renderpearl.mixin.PipelineCacheAccessor;
import fewizz.canpipe.renderpearl.mixin.RenderSystemAccessor;
import fewizz.canpipe.util.JanksonUtils;
import fewizz.canpipe.util.MoonPhasesTexture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.resources.Identifier;

public class PipelineLodader {


    public static Pipeline load(RawPipeline rawPipeline, Map<OptionGroup.Element<?>, Object> appliedOptions) throws Throwable {
        JsonObject pipelineJson = rawPipeline.getPipelineJson(appliedOptions);
        PipelinesFixes.fix(rawPipeline.location, pipelineJson);

        Pipeline.Settings settings = new Pipeline.Settings(
            pipelineJson.getBoolean("enablePBR", false),
            pipelineJson.getInt("glslVersion", 330),
            (float) Math.toRadians(JanksonUtils.objectOrEmpty(pipelineJson, "sky").getFloat("defaultZenithAngle", 0.0F)),
            pipelineJson.getBoolean("smoothBrightnessBidirectionaly" /* one l is missing :P */, false),
            pipelineJson.getInt("brightnessSmoothingFrames", 20),
            pipelineJson.getInt("rainSmoothingFrames", 500),
            pipelineJson.getInt("thunderSmoothingFrames", 500),
            rawPipeline.awareOfDepthRangeChanges
        );

        Map<String, Texture> textures = new HashMap<>();
        Map<String, Framebuffer> framebuffers = new HashMap<>();
        Map<Pair<String, Pair<List<GpuFormat>, GpuFormat>>, Program> programs = new HashMap<>();

        StagedPasses.Builder onInitPasses = new StagedPasses.Builder();
        StagedPasses.Builder onResizePasses = new StagedPasses.Builder();
        StagedPasses.Builder beforeWorldRenderPasses = new StagedPasses.Builder();
        StagedPasses.Builder fabulousPasses = new StagedPasses.Builder();
        StagedPasses.Builder afterRenderHandPasses = new StagedPasses.Builder();

        Pipeline.Shadows shadows = null;
        Pipeline.Targets targets = null;
        Pipeline.FabulousTargets fabulousTargets = null;
        MaterialProgram materialProgram = null;

        BlockingQueue<Runnable> tasks = new LinkedBlockingQueue<>();
        Executor localExecutor = runnable -> { tasks.add(runnable); };

        Map<Identifier, String> shaderSourceCache = new HashMap<>();

        Function<Identifier, Optional<String>> getShaderSource = (Identifier shaderLocation) -> {
            RenderSystem.assertOnRenderThread();

            String source = shaderSourceCache.computeIfAbsent(shaderLocation, (loc) -> {
                try {
                    Minecraft mc = Minecraft.getInstance();
                    var resource = mc.getResourceManager().getResource(shaderLocation);
                    if (resource.isEmpty()) {
                        return null;
                    }
                    return IOUtils.toString(resource.get().openAsReader());
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
            });
            return Optional.ofNullable(source);
        };

        var currentVanillaPipelineCache = ((PipelineCacheAccessor) RenderSystemAccessor.canpipe_getCurrentPipelineCache()).canpipe_getCache();

        // Not necessary
        // Preloading *some* MaterialProgramProviders, or more specifically, precompiling from glsl to spv
        List<RenderPipeline> renderPipelinesToReplace = currentVanillaPipelineCache.keySet().stream()
            .map(k -> k.pipeline())
            .filter(p ->
                p.getLocation().getNamespace().equals("minecraft") &&
                !p.getLocation().getPath().contains("_glint") && (
                    // p.getLocation().getPath().startsWith("pipeline/terrain_") ||
                    p.getLocation().getPath().startsWith("pipeline/entity_") ||
                    p.getLocation().getPath().startsWith("pipeline/particles_") ||
                    p.getLocation().getPath().startsWith("pipeline/lines_") ||
                    p.getLocation().getPath().startsWith("pipeline/item_")
                ) &&
                p != RenderPipelines.ENTITY_OUTLINE_BLIT
            )
            .toList();

        try {

        // "images"
        Function<String, Optional<Texture>> getOrLoadOptionalTexture = (String name) -> {
            return Optional.ofNullable(textures.computeIfAbsent(name, _name -> {
                List<JsonObject> texturesJsons = JanksonUtils.listOfObjects(pipelineJson, "images");
                Optional<JsonObject> possibleJson = texturesJsons.stream().filter(t -> JanksonUtils.stringOrThrow(t, "name").equals(name)).findFirst();
                if (possibleJson.isEmpty()) {
                    return null;
                }
                try {
                    return TextureLoader.load(possibleJson.get());
                } catch(Exception e) {
                    throw new RuntimeException("Couldn't load texture \""+name+"\"", e);
                }
            }));
        };

        Function<String, Texture> getOrLoadTexture = (String name) -> {
            var result = getOrLoadOptionalTexture.apply(name);
            if (result.isEmpty()) {
                throw new RuntimeException("Couldn't find texture \""+name+"\"");
            }
            return result.get();
        };

        Function<String, Optional<TextureHandle>> getOrLoadPipelineOrResourcepackTexture = (String name) -> {
            TextureHandle textureHandle = null;
            if (name.contains(":")) {
                var id = CanPipe.upgradedIdentifier(Identifier.parse(name));

                if (id.equals(Identifier.withDefaultNamespace("textures/environment/moon_phases.png"))) {
                    textureHandle = textures.computeIfAbsent(id.toString(), k -> new MoonPhasesTexture());
                }
                else {
                    Minecraft mc = Minecraft.getInstance();
                    textureHandle = mc.getTextureManager().getTexture(id);
                }
            }
            else {
                textureHandle = getOrLoadOptionalTexture.apply(name).orElse(null);
            }
            return Optional.ofNullable(textureHandle);
        };

        // "framebuffers"
        Function<String, Optional<Framebuffer>> getOrLoadOptionalFramebuffer = (String name) -> {
            return Optional.ofNullable(framebuffers.computeIfAbsent(name, _name -> {
                try {
                    List<JsonObject> framebuffersJsons = JanksonUtils.listOfObjects(pipelineJson, "framebuffers");
                    Optional<JsonObject> possibleJson = framebuffersJsons.stream().filter(t -> JanksonUtils.stringOrThrow(t, "name").equals(name)).findFirst();
                    if (possibleJson.isEmpty()) {
                        return null;
                    }
                    return FramebufferLoader.load(possibleJson.get(), rawPipeline.location, getOrLoadTexture);
                }
                catch (Exception e) {
                    throw new RuntimeException("Couldn't load framebuffer \""+name+"\"", e);
                }
            }));
        };

        Function<String, Framebuffer> getOrLoadFramebuffer = (String name) -> {
            var result = getOrLoadOptionalFramebuffer.apply(name);
            if (result.isEmpty()) {
                throw new RuntimeException("Couldn't find framebuffer \""+name+"\"");
            }
            return result.get();
        };

        var defaultFramebuffer = getOrLoadFramebuffer.apply(pipelineJson.get(String.class, "defaultFramebuffer"));
        if (defaultFramebuffer.colorTextures.length != 1) {
            throw new RuntimeException("Default framebuffer \""+defaultFramebuffer.name+"\" has "+defaultFramebuffer.colorTextures.length+" color attachments, should have only one");
        }
        if (defaultFramebuffer.getDepthTexture() == null) {
            throw new RuntimeException("Default framebuffer \""+defaultFramebuffer.name+"\" doesn't have depth attachment");
        }

        JsonObject targetsJson = JanksonUtils.objectOrThrow(pipelineJson, "drawTargets");

        targets = new Pipeline.Targets(
            defaultFramebuffer,
            getOrLoadFramebuffer.apply(targetsJson.get(String.class, "solidTerrain")),
            getOrLoadFramebuffer.apply(targetsJson.get(String.class, "translucentTerrain")),
            getOrLoadFramebuffer.apply(targetsJson.get(String.class, "translucentEntity")),
            getOrLoadFramebuffer.apply(targetsJson.get(String.class, "translucentParticles")),
            getOrLoadFramebuffer.apply(targetsJson.get(String.class, "weather")),
            getOrLoadFramebuffer.apply(targetsJson.get(String.class, "clouds"))
        );

        JsonObject fabulousTargetsJson = pipelineJson.getObject("fabulousTargets");
        fabulousTargets = fabulousTargetsJson == null ? null : new Pipeline.FabulousTargets(
            getOrLoadFramebuffer.apply(fabulousTargetsJson.get(String.class, "translucent")),
            getOrLoadFramebuffer.apply(fabulousTargetsJson.get(String.class, "entity")),
            getOrLoadFramebuffer.apply(fabulousTargetsJson.get(String.class, "particles")),
            getOrLoadFramebuffer.apply(fabulousTargetsJson.get(String.class, "weather")),
            getOrLoadFramebuffer.apply(fabulousTargetsJson.get(String.class, "clouds"))
        );
        if (pipelineJson.containsKey("fabulous") && fabulousTargets == null) {
            throw new RuntimeException("To use \"fabulous\" passes, \"fabulousTargets\" should be defined");
        }

        CompletableFuture<Void> materialProgramLoadersAreReady = CompletableFuture.completedFuture(null);

        JsonObject shadowsJson = pipelineJson.getObject("skyShadows");
        if (shadowsJson != null) {
            var shadowsAndFutureMaterialProgram = loadShadowsAndMaterialProgram(
                rawPipeline, pipelineJson, shadowsJson, appliedOptions,
                getShaderSource, getOrLoadFramebuffer, getOrLoadPipelineOrResourcepackTexture,
                framebuffers, settings, renderPipelinesToReplace, localExecutor
            );
            shadows = shadowsAndFutureMaterialProgram.getLeft();
            materialProgramLoadersAreReady = CompletableFuture.allOf(materialProgramLoadersAreReady, shadowsAndFutureMaterialProgram.getRight());
        }

        var finalShadows = shadows;

        // "materialProgram"
        {
            var materialProgramAndFuture = loadMaterialProgram(
                rawPipeline, pipelineJson, appliedOptions,
                getShaderSource, getOrLoadFramebuffer, getOrLoadPipelineOrResourcepackTexture, settings, shadows,
                renderPipelinesToReplace, localExecutor
            );
            materialProgram = materialProgramAndFuture.getLeft();
            materialProgramLoadersAreReady = materialProgramAndFuture.getRight();
        }

        // "programs"

        Map<Pair<String, Pair<List<GpuFormat>, GpuFormat>>, CompletableFuture<Program>> futurePrograms = new HashMap<>();

        BiFunction<String, Framebuffer, CompletableFuture<Program>> getOrLoadProgram = (String name, Framebuffer fb) -> {
            RenderSystem.assertOnRenderThread();

            Pair<List<GpuFormat>, GpuFormat> formats; {
                List<GpuFormat> colorFormats = new ArrayList<>();
                for (var a : fb.colorTextures) { colorFormats.add(a.getFormat()); }
                GpuFormat depthFormat = fb.getDepthTexture() != null ? fb.getDepthTexture().getFormat() : null;
                formats = Pair.of(colorFormats, depthFormat);
            }

            return futurePrograms.computeIfAbsent(Pair.of(name, formats), _ -> {
                List<JsonObject> programsJsons = JanksonUtils.listOfObjects(pipelineJson, "programs");
                Optional<JsonObject> programJson = programsJsons.stream().filter(program -> JanksonUtils.stringOrThrow(program, "name").equals(name)).findFirst();
                if (programJson.isEmpty()) {
                    throw new RuntimeException("Couldn't find program \""+name+"\"");
                }
                try {
                    return ProgramLoader.load(
                        programJson.get(), rawPipeline.location, getShaderSource, settings.glslVersion(),
                        rawPipeline.options, appliedOptions, Optional.ofNullable(finalShadows != null ? finalShadows.shadowMapSize() : null),
                        fb, settings.awareOfDepthRangeChanges(),
                        localExecutor
                    ).thenApplyAsync(
                        compiledRenderPipeline -> {
                            if (compiledRenderPipeline == null) {
                                throw new RuntimeException("Couldn't compile program \""+name+"\"");
                            }
                            return compiledRenderPipeline;
                        },
                        localExecutor
                    );
                } catch (Exception e) {
                    throw new RuntimeException("Couldn't load program \""+name+"\"", e);
                }
            });
        };

        CompletableFuture<Void> passesAreLoaded = loadPasses(
            rawPipeline, pipelineJson, appliedOptions,
            getOrLoadOptionalFramebuffer, getOrLoadPipelineOrResourcepackTexture, getOrLoadProgram,
            onInitPasses, onResizePasses, beforeWorldRenderPasses, fabulousPasses, afterRenderHandPasses,
            localExecutor
        );

        List<Throwable> throwables = new ArrayList<>();

        while (!passesAreLoaded.isDone() || !materialProgramLoadersAreReady.isDone() || !tasks.isEmpty()) {
            try {
                tasks.take().run();
            } catch (Throwable t) {
                CanPipe.LOGGER.error("Exception occured while compiling render pipelines", t);
                throwables.add(t);
            }
        }

        if (materialProgramLoadersAreReady.isCompletedExceptionally()) {
            throwables.add(materialProgramLoadersAreReady.exceptionNow());
        }

        futurePrograms.forEach((formats, futureCompiledProgram) -> {
            if (futureCompiledProgram.isCompletedExceptionally()) {
                throwables.add(futureCompiledProgram.exceptionNow());
            }
            else {
                programs.put(formats, futureCompiledProgram.join());
            }
        });

        if (!throwables.isEmpty()) {
            throw throwables.get(0);
        }

        } catch (Throwable t) {
            onInitPasses.close();
            onResizePasses.close();
            beforeWorldRenderPasses.close();
            fabulousPasses.close();
            afterRenderHandPasses.close();

            framebuffers.values().forEach(Framebuffer::destroyBuffers);
            textures.values().forEach(Texture::close);

            programs.values().stream().forEach(Program::close);

            if (materialProgram != null) {
                materialProgram.close();
            }

            if (shadows != null) {
                shadows.close();
            }

            throw t;
        }

        return new Pipeline(
            rawPipeline.location, rawPipeline.options, appliedOptions,
            settings,
            new Pipeline.Passes(
                onInitPasses.build(), onResizePasses.build(), beforeWorldRenderPasses.build(),
                fabulousPasses.build(), afterRenderHandPasses.build()
            ),
            shadows, targets, fabulousTargets, materialProgram,
            textures, framebuffers, programs, getShaderSource
        );
    }

    static Pair<MaterialProgram, CompletableFuture<Void>> loadMaterialProgram(
        RawPipeline rawPipeline,
        JsonObject pipelineJson,
        Map<OptionGroup.Element<?>, Object> appliedOptions,
        Function<Identifier, Optional<String>> getShaderSource,
        Function<String, Framebuffer> getOrLoadFramebuffer,
        Function<String, Optional<TextureHandle>> getOrLoadPipelineOrResourcepackTexture,
        Pipeline.Settings settings,
        Pipeline.Shadows shadows,
        Collection<RenderPipeline> renderPipelinesToReplace,
        Executor localExecutor
    ) {
        JsonObject materialProgramJson = JanksonUtils.objectOrThrow(pipelineJson, "materialProgram");

        var vertexShaderLocation = Identifier.parse(JanksonUtils.stringOrThrow(materialProgramJson, "vertexSource"));
        var fragmentShaderLocation = Identifier.parse(JanksonUtils.stringOrThrow(materialProgramJson, "fragmentSource"));

        List<String> samplers = new ArrayList<>(JanksonUtils.listOfStrings(materialProgramJson, "samplers"));
        if (shadows != null) {
            samplers.add("frxs_shadowMap");
            samplers.add("frxs_shadowMapTexture");
        }

        try (MaterialProgram materialProgram = new MaterialProgram(new HashMap<>(), samplers, new HashMap<>(), vertexShaderLocation, fragmentShaderLocation)) {

        CompletableFuture<Void> materialProgramLoadersAreReady = CompletableFuture.allOf(
            renderPipelinesToReplace.stream()
            .map(
                renderPipeline -> MaterialProgramLoader.load(
                    renderPipeline, settings, false, shadows,
                    materialProgram, rawPipeline.options, appliedOptions, getShaderSource
                ).whenCompleteAsync(
                    (materialProgramLoader, throwable) -> {
                        if (throwable != null) { throw new RuntimeException(throwable); }
                        materialProgram.providers().put(materialProgramLoader.originalRenderPipeline(), materialProgramLoader);
                    },
                    localExecutor
                )
            ).toArray(CompletableFuture[]::new)
        );

        var samplerImagesNames = JanksonUtils.listOfStrings(materialProgramJson, "samplerImages");
        for (int i = 0; i < Math.min(samplers.size(), samplerImagesNames.size()); ++i) {
            String sampler = samplers.get(i);
            var samplerImage = getOrLoadPipelineOrResourcepackTexture.apply(samplerImagesNames.get(i));
            if (samplerImage.isEmpty()) {
                throw new RuntimeException("Couldn't find material program sampler image \""+samplerImagesNames.get(i)+"\"");
            }
            materialProgram.samplerTextures().put(sampler, samplerImage.get());
        }
        if (shadows != null) {
            String shadowMapTextureName = shadows.framebuffers().get(0).getDepthTexture().getLabel();
            Optional<TextureHandle> shadowMapTexture = getOrLoadPipelineOrResourcepackTexture.apply(shadowMapTextureName);
            if (shadowMapTexture.isEmpty()) {
                throw new RuntimeException("Couldn't find material program shadowmap image \""+shadowMapTextureName+"\"");
            }
            materialProgram.samplerTextures().put("frxs_shadowMap", shadowMapTexture.get());
            materialProgram.samplerTextures().put("frxs_shadowMapTexture", shadowMapTexture.get());
        }

        return Pair.of(
            materialProgram,
            materialProgramLoadersAreReady
        );

        }
    }

    static Pair<Pipeline.Shadows, CompletableFuture<Void>> loadShadowsAndMaterialProgram(
        RawPipeline rawPipeline,
        JsonObject pipelineJson,
        JsonObject shadowsJson,
        Map<OptionGroup.Element<?>, Object> appliedOptions,
        Function<Identifier, Optional<String>> getShaderSource,
        Function<String, Framebuffer> getOrLoadFramebuffer,
        Function<String, Optional<TextureHandle>> getOrLoadPipelineOrResourcepackTexture,
        Map<String, Framebuffer> framebuffers,
        Pipeline.Settings settings,
        Collection<RenderPipeline> renderPipelinesToReplace,
        Executor localExecutor
    ) {
        Framebuffer shadowFramebuffer = getOrLoadFramebuffer.apply(shadowsJson.get(String.class, "framebuffer"));
        Objects.requireNonNull(shadowFramebuffer.getDepthTexture());
        Objects.requireNonNull(shadowFramebuffer.getDepthTextureView());

        // Instead of one shadow framebuffer, we create N (= number of cascades) framebuffers for different layers
        List<Framebuffer> shadowFramebuffers = new ArrayList<>();
        int baseArrayLayer = ((GpuTextureViewExtended) shadowFramebuffer.getDepthTextureView()).canpipe_baseArrayLayer();
        int layerCount = ((GpuTextureViewExtended) shadowFramebuffer.getDepthTextureView()).canpipe_layerCount();
        var cascadeRadii = JanksonUtils.listOfIntegers(shadowsJson, "cascadeRadius");
        for (int i = 0; i < cascadeRadii.size() + 1; ++i) {
            final int cascade = i;
            Framebuffer fb = new Framebuffer(
                shadowFramebuffer.name+"_"+(cascade+1),
                List.of(),
                new Framebuffer.DepthAttachment(
                    shadowFramebuffer.depthAttachment.texture(),
                    shadowFramebuffer.depthAttachment.lod(),
                    baseArrayLayer + layerCount * cascade,
                    layerCount,
                    shadowFramebuffer.depthAttachment.clearDepth()
                )
            );
            shadowFramebuffers.add(fb);
            framebuffers.put(fb.name, fb);
        }

        List<String> samplers = new ArrayList<>(JanksonUtils.listOfStrings(shadowsJson, "samplers"));

        var vertexShaderLocation = Identifier.parse(JanksonUtils.stringOrThrow(shadowsJson, "vertexSource"));
        var fragmentShaderLocation = Identifier.parse(JanksonUtils.stringOrThrow(shadowsJson, "fragmentSource"));

        try (
            Pipeline.Shadows shadows = new Pipeline.Shadows(
                new MaterialProgram(new HashMap<>(), samplers, new HashMap<>(), vertexShaderLocation, fragmentShaderLocation),
                shadowFramebuffers,
                cascadeRadii,
                shadowsJson.getFloat("offsetSlopeFactor", 1.1F),
                shadowsJson.getFloat("offsetBiasUnits", 4.0F),
                shadowsJson.getBoolean("supportForwardRender", true),
                shadowsJson.getBoolean("allowEntities", true),
                shadowsJson.getBoolean("allowParticles", true)
            )
        ) {

        var samplerImagesNames = JanksonUtils.listOfStrings(shadowsJson, "samplerImages");
        for (int i = 0; i < Math.min(samplers.size(), samplerImagesNames.size()); ++i) {
            String sampler = samplers.get(i);
            var samplerImage = getOrLoadPipelineOrResourcepackTexture.apply(samplerImagesNames.get(i));
            if (samplerImage.isEmpty()) {
                throw new RuntimeException("Couldn't find material program sampler image \""+samplerImagesNames.get(i)+"\"");
            }
            shadows.materialProgram().samplerTextures().put(sampler, samplerImage.get());
        }

        return Pair.of(shadows, CompletableFuture.allOf(
            renderPipelinesToReplace.stream()
            .map(
                renderPipeline -> MaterialProgramLoader.load(
                    renderPipeline, settings, true, shadows,
                    shadows.materialProgram(), rawPipeline.options, appliedOptions, getShaderSource
                ).whenCompleteAsync(
                    (materialProgramProvider, throwable) -> {
                        if (materialProgramProvider != null) {
                            shadows.materialProgram().providers().put(materialProgramProvider.originalRenderPipeline(), materialProgramProvider);
                        }
                    },
                    localExecutor
                )
            ).toArray(CompletableFuture[]::new)
        ));

        }
    }

    static CompletableFuture<Void> loadPasses(
        RawPipeline rawPipeline,
        JsonObject pipelineJson,
        Map<OptionGroup.Element<?>, Object> appliedOptions,
        Function<String, Optional<Framebuffer>> getOrLoadOptionalFramebuffer,
        Function<String, Optional<TextureHandle>> getOrLoadPipelineOrResourcepackTexture,
        BiFunction<String, Framebuffer, CompletableFuture<Program>> getOrLoadProgram,
        StagedPasses.Builder onInitPasses, StagedPasses.Builder onResizePasses, StagedPasses.Builder beforeWorldRenderPasses,
        StagedPasses.Builder fabulousPasses, StagedPasses.Builder afterRenderHandPasses,
        Executor localExecutor
    ) {
        // passes

        Function<String, Object> optionValueByName = (String name) -> {
            var element = rawPipeline.optionElementByName(name);
            if (element == null) {
                return null;
            }
            return appliedOptions.getOrDefault(element, element.defaultValue);
        };

        BiFunction<String, StagedPasses.Builder, CompletableFuture<Void>> loadPasses = (name, stagedPasses) -> {
            JsonObject passesJson = pipelineJson.getObject(name);
            if (passesJson == null) { return CompletableFuture.completedFuture(null); }

            List<CompletableFuture<Optional<Pass>>> futures = new ArrayList<>();

            for (var passJson : JanksonUtils.listOfObjects(passesJson, "passes")) {
                var future = PassLoader.load(
                    rawPipeline.location,
                    passJson, optionValueByName,
                    getOrLoadOptionalFramebuffer,
                    getOrLoadProgram,
                    getOrLoadPipelineOrResourcepackTexture,
                    localExecutor
                );
                futures.add(future);
            }

            return CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new)).whenCompleteAsync(
                (_, _) -> {
                    RenderSystem.assertOnRenderThread();
                    futures.stream()
                        .filter(f -> !f.isCompletedExceptionally() && f.join().isPresent())
                        .map(f -> f.join().get())
                        .forEach(pass -> stagedPasses.addPass(pass));
                },
                localExecutor
            );
        };

        return CompletableFuture.allOf(
            loadPasses.apply("onInit", onInitPasses),
            loadPasses.apply("onResize", onResizePasses),
            loadPasses.apply("beforeWorldRender", beforeWorldRenderPasses),
            loadPasses.apply("fabulous", fabulousPasses),
            loadPasses.apply("afterRenderHand", afterRenderHandPasses)
        );
    }

}
