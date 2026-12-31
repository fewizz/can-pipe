package fewizz.canpipe;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;

import org.jspecify.annotations.NonNull;
import org.lwjgl.sdl.SDLScancode;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.spvc.Spvc;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import com.mojang.renderpearl.backend.api.SpvModule;

import fewizz.canpipe.compat.hdrmod.HDRModCompat;
import fewizz.canpipe.pipeline.Pipelines;
import fewizz.canpipe.renderpearl.GpuTextureViewExtended;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

public class CanPipe {
    public static final String MOD_ID = "canpipe";

    public static final Logger LOGGER = LoggerFactory.getLogger("can-pipe");

    public static final SystemToast.SystemToastId PIPELINE_LOADING_ERROR_TOAST = new SystemToast.SystemToastId(10000L);

    public static final KeyMapping PIPELINES_RELOAD_KEY = new KeyMapping(
        "canpipe.key.reloadPipelines",
        SDLScancode.SDL_SCANCODE_UNKNOWN,
        new KeyMapping.Category(Identifier.parse("canpipe:canpipe"))
    );

    private static GpuBuffer quadVertexUvBuffer;
    private static GpuBuffer halfByteStatesUBOBuffer;
    private static GpuBuffer fullTextureAtlasExtents;
    private static GpuTexture whitePixelTexture;
    private static GpuTextureView whitePixelTextureView;

    public static Path getGlslToSpvCompilationErrorsDirPath() {
        Minecraft mc = Minecraft.getInstance();
        return mc.gameDirectory.toPath().resolve("can-pipe-compilation-errors");
    }

    public static Path getConfigurationFilePath() {
        Minecraft mc = Minecraft.getInstance();
        return mc.gameDirectory.toPath().resolve("config/can-pipe.json");
    }

    public static void afterRendererInit() {
        GpuDevice device = RenderSystem.getDevice();

        try (ByteBufferBuilder byteBufferBuilder = new ByteBufferBuilder(DefaultVertexFormat.POSITION_TEX.getVertexSize() * 4)) {
            BufferBuilder bufferBuilder = new BufferBuilder(byteBufferBuilder, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX);
            bufferBuilder.addVertex(0.0F, 0.0F, 0.0F).setUv(0.0F, 0.0F);
            bufferBuilder.addVertex(1.0F, 0.0F, 0.0F).setUv(1.0F, 0.0F);
            bufferBuilder.addVertex(1.0F, 1.0F, 0.0F).setUv(1.0F, 1.0F);
            bufferBuilder.addVertex(0.0F, 1.0F, 0.0F).setUv(0.0F, 1.0F);

            try (MeshData meshData = bufferBuilder.buildOrThrow()) {
                CanPipe.quadVertexUvBuffer = device.createBuffer(() -> "can-pipe quad", GpuBuffer.USAGE_VERTEX, meshData.vertexBuffer());
            }
        }

        try (MemoryStack stack = MemoryStack.stackPush()) {
            {
                int paddedSize = Mth.roundToward(Integer.BYTES, device.getDeviceInfo().limits().minUniformOffsetAlignment());
                ByteBuffer bb = stack.malloc(16*paddedSize);
                for (int i = 0; i < 16; ++i ) { bb.putInt(i*paddedSize, i); }

                CanPipe.halfByteStatesUBOBuffer = device.createBuffer(() -> "can-pipe half-byte states", GpuBuffer.USAGE_UNIFORM, bb);
            }

            CanPipe.whitePixelTexture = device.createTexture("can-pipe white pixel", GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST, GpuFormat.RGBA8_UNORM, 1, 1, 1, 1);
            IntBuffer whitePixel = stack.ints(0xFFFFFFFF);
            device.createCommandEncoder().writeToTexture(whitePixelTexture, MemoryUtil.memByteBuffer(whitePixel), 0, 0, 0, 0, 1, 1);

            ShortBuffer fullTextureAtlasExtents = stack.shorts((short) 0, (short) 0, (short) 0xFFFF, (short) 0xFFFF);
            CanPipe.fullTextureAtlasExtents = device.createBuffer(() -> "can-pipe full texture atlas extents", GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER, MemoryUtil.memByteBuffer(fullTextureAtlasExtents));
        }

        CanPipe.whitePixelTextureView = device.createTextureView(whitePixelTexture);

        HDRModCompat.init();
    }

    public static void beforeRendererClose() {
        Pipelines.apply(null);

        CanPipe.quadVertexUvBuffer.close();
        CanPipe.whitePixelTextureView.close();
        CanPipe.whitePixelTexture.close();
        CanPipe.fullTextureAtlasExtents.close();
        CanPipe.halfByteStatesUBOBuffer.close();

        Uniforms.close();
    }

    public static @NonNull GpuBuffer getQuadBuffer() { return CanPipe.quadVertexUvBuffer; }
    public static @NonNull GpuTexture getWhitePixelTexture() { return CanPipe.whitePixelTexture; }
    public static @NonNull GpuTextureView getWhitePixelTextureView() { return CanPipe.whitePixelTextureView; }
    public static @NonNull GpuBuffer getFullTextureAtlasExtents() { return CanPipe.fullTextureAtlasExtents; }

    public static @NonNull GpuBufferSlice halfByteStatesUBOBufferSlice(int value) {
        int paddedSize = Mth.roundToward(Integer.BYTES, RenderSystem.getDevice().getDeviceInfo().limits().minUniformOffsetAlignment());
        return CanPipe.halfByteStatesUBOBuffer.slice(value * paddedSize, Integer.BYTES);
    }

    public static class VertexFormats {

        public static final String
            MATERIAL_FLAGS_ATTRIBUTE_NAME = "in_materialFlags",
            SPRITE_INDEX_ATTRIBUTE_NAME = "in_spriteIndex",
            MATERIAL_INDEX_ATTRIBUTE_NAME = "in_materialIndex",
            TANGENT_ATTRIBUTE_NAME = "in_tangent",
            AO_ATTRIBUTE_NAME = "in_ao";

        private static final GpuFormat
            MATERIAL_FLAGS_FORMAT = GpuFormat.R8_SINT,
            SPRITE_INDEX_FORMAT = GpuFormat.R32_SINT,
            MATERIAL_INDEX_FORMAT = GpuFormat.R16_SINT,
            TANGENT_FORMAT = GpuFormat.RGBA8_SNORM,
            AO_FORMAT = GpuFormat.R8_UNORM;

        /* size % 4 should be == 0, for quads sorting */
        public static final VertexFormat BLOCK = VertexFormat.builder(0)
            /* 0  + 3*4 */.addAttribute(DefaultVertexFormat.POSITION_SEMANTIC_NAME, DefaultVertexFormat.POSITION_FORMAT)
            /* 12 + 1*4 */.addAttribute(DefaultVertexFormat.COLOR_SEMANTIC_NAME, DefaultVertexFormat.COLOR_FORMAT)
            /* 16 + 2*4 */.addAttribute(DefaultVertexFormat.UV0_SEMANTIC_NAME, DefaultVertexFormat.UV0_FORMAT)
            /* 24 + 2*2 */.addAttribute(DefaultVertexFormat.UV2_SEMANTIC_NAME, DefaultVertexFormat.UV2_FORMAT)
            /* 28 + 4*1 */.addAttribute(DefaultVertexFormat.NORMAL_SEMANTIC_NAME, DefaultVertexFormat.NORMAL_FORMAT)

            /* 32 + 1*4 */.addAttribute(SPRITE_INDEX_ATTRIBUTE_NAME, SPRITE_INDEX_FORMAT)
            /* 36 + 4*1 */.addAttribute(TANGENT_ATTRIBUTE_NAME, TANGENT_FORMAT)
            /* 40 + 1*2 */.addAttribute(MATERIAL_INDEX_ATTRIBUTE_NAME, MATERIAL_INDEX_FORMAT)
            /* 42 + 1*1 */.addAttribute(MATERIAL_FLAGS_ATTRIBUTE_NAME, MATERIAL_FLAGS_FORMAT)
            /* 43 + 1*1 */.addAttribute(AO_ATTRIBUTE_NAME, AO_FORMAT)
            .build();

        public static final VertexFormat BLOCK_SHADOW = VertexFormat.builder(0)
            /* 0  + 3*4 */.addAttribute(DefaultVertexFormat.POSITION_SEMANTIC_NAME, DefaultVertexFormat.POSITION_FORMAT)
            /* 12 + 1*4 */.addAttribute(DefaultVertexFormat.COLOR_SEMANTIC_NAME, DefaultVertexFormat.COLOR_FORMAT)
            /* 16 + 2*4 */.addAttribute(DefaultVertexFormat.UV0_SEMANTIC_NAME, 8+4+4, DefaultVertexFormat.UV0_FORMAT)
            /* 24 + 2*2 */
            /* 28 + 4*1 */

            /* 32 + 1*4 */.addAttribute(SPRITE_INDEX_ATTRIBUTE_NAME, 4+4, SPRITE_INDEX_FORMAT)
            /* 36 + 4*1 */
            /* 40 + 1*2 */.addAttribute(MATERIAL_INDEX_ATTRIBUTE_NAME, MATERIAL_INDEX_FORMAT)
            /* 42 + 1*1 */.addAttribute(MATERIAL_FLAGS_ATTRIBUTE_NAME, 1+1, MATERIAL_FLAGS_FORMAT)
            /* 43 + 1*1 */
            .build();

        public static final VertexFormat ENTITY = VertexFormat.builder(0)
            /* 0  + 3*4 */.addAttribute(DefaultVertexFormat.POSITION_SEMANTIC_NAME, DefaultVertexFormat.POSITION_FORMAT)
            /* 12 + 1*4 */.addAttribute(DefaultVertexFormat.COLOR_SEMANTIC_NAME, DefaultVertexFormat.COLOR_FORMAT)
            /* 16 + 2*4 */.addAttribute(DefaultVertexFormat.UV0_SEMANTIC_NAME, DefaultVertexFormat.UV0_FORMAT)
            /* 24 + 2*2 */.addAttribute(DefaultVertexFormat.UV1_SEMANTIC_NAME, DefaultVertexFormat.UV1_FORMAT)
            /* 28 + 2*2 */.addAttribute(DefaultVertexFormat.UV2_SEMANTIC_NAME, DefaultVertexFormat.UV2_FORMAT)
            /* 32 + 4*1 */.addAttribute(DefaultVertexFormat.NORMAL_SEMANTIC_NAME, DefaultVertexFormat.NORMAL_FORMAT)

            /* 36 + 1*4 */.addAttribute(SPRITE_INDEX_ATTRIBUTE_NAME, SPRITE_INDEX_FORMAT)
            /* 40 + 1*4 */.addAttribute(TANGENT_ATTRIBUTE_NAME, TANGENT_FORMAT)
            /* 44 + 1*2 */.addAttribute(MATERIAL_INDEX_ATTRIBUTE_NAME, MATERIAL_INDEX_FORMAT)
            /* 46 + 2*1 */.addAttribute(MATERIAL_FLAGS_ATTRIBUTE_NAME, 2, MATERIAL_FLAGS_FORMAT)  // two bytes, for alignment
            .build();

        /* Used when rendering shadow cascades, not a circular shadow under entities */
        public static final VertexFormat ENTITY_SHADOW = VertexFormat.builder(0)
            /* 0  + 3*4 */.addAttribute(DefaultVertexFormat.POSITION_SEMANTIC_NAME, DefaultVertexFormat.POSITION_FORMAT)
            /* 12 + 1*4 */.addAttribute(DefaultVertexFormat.COLOR_SEMANTIC_NAME, DefaultVertexFormat.COLOR_FORMAT)
            /* 16 + 2*4 */.addAttribute(DefaultVertexFormat.UV0_SEMANTIC_NAME, DefaultVertexFormat.UV0_FORMAT)
            /* 24 + 2*2 */.addAttribute(DefaultVertexFormat.UV1_SEMANTIC_NAME, DefaultVertexFormat.UV1_FORMAT)
            /* 28 + 1*4 */.addAttribute(SPRITE_INDEX_ATTRIBUTE_NAME, SPRITE_INDEX_FORMAT)
            .build();

        public static final VertexFormat PARTICLE = VertexFormat.builder(0)
            /* 0  + 3*4 */.addAttribute(DefaultVertexFormat.POSITION_SEMANTIC_NAME, DefaultVertexFormat.POSITION_FORMAT)
            /* 12 + 2*4 */.addAttribute(DefaultVertexFormat.UV0_SEMANTIC_NAME, DefaultVertexFormat.UV0_FORMAT)
            /* 20 + 4*1 */.addAttribute(DefaultVertexFormat.COLOR_SEMANTIC_NAME, DefaultVertexFormat.COLOR_FORMAT)
            /* 24 + 2*2 */.addAttribute(DefaultVertexFormat.UV2_SEMANTIC_NAME, DefaultVertexFormat.UV2_FORMAT)

            /* 28 + 4*1 */.addAttribute(DefaultVertexFormat.NORMAL_SEMANTIC_NAME, DefaultVertexFormat.NORMAL_FORMAT)
            /* 32 + 1*4 */.addAttribute(SPRITE_INDEX_ATTRIBUTE_NAME, SPRITE_INDEX_FORMAT)
            /* 36 + 4*1 */.addAttribute(TANGENT_ATTRIBUTE_NAME, TANGENT_FORMAT)
            /* 40 + 2*1 */.addAttribute(MATERIAL_INDEX_ATTRIBUTE_NAME, MATERIAL_INDEX_FORMAT)
            /* 42 + 1*1 */.addAttribute(MATERIAL_FLAGS_ATTRIBUTE_NAME, 1+1, MATERIAL_FLAGS_FORMAT)  // two bytes, for alignment
            .build();

        public static final VertexFormat PARTICLE_SHADOW = VertexFormat.builder(0)
            /* 0  + 3*4 */.addAttribute(DefaultVertexFormat.POSITION_SEMANTIC_NAME, DefaultVertexFormat.POSITION_FORMAT)
            /* 12 + 2*4 */.addAttribute(DefaultVertexFormat.UV0_SEMANTIC_NAME, DefaultVertexFormat.UV0_FORMAT)
            /* 20 + 4*1 */.addAttribute(DefaultVertexFormat.COLOR_SEMANTIC_NAME, DefaultVertexFormat.COLOR_FORMAT)
            /* 24 + 2*2 */.addAttribute(DefaultVertexFormat.UV2_SEMANTIC_NAME, DefaultVertexFormat.UV2_FORMAT)
            /* 28 + 1*4 */.addAttribute(SPRITE_INDEX_ATTRIBUTE_NAME, SPRITE_INDEX_FORMAT)
            .build();

    }

    public static Identifier upgradedIdentifier(Identifier id) {
        if (id.getNamespace().equals("minecraft")) {
            String path = id.getPath();
            path = switch (path) {
                case "block/grass" -> "block/short_grass";

                case "textures/models/armor/chainmail_layer_1.png" -> "textures/entity/equipment/humanoid/chainmail.png";
                case "textures/models/armor/chainmail_layer_2.png" -> "textures/entity/equipment/humanoid_leggings/chainmail.png";

                case "textures/models/armor/gold_layer_1.png" -> "textures/entity/equipment/humanoid/gold.png";
                case "textures/models/armor/gold_layer_2.png" -> "textures/entity/equipment/humanoid_leggings/gold.png";

                case "textures/models/armor/iron_layer_1.png" -> "textures/entity/equipment/humanoid/iron.png";
                case "textures/models/armor/iron_layer_2.png" -> "textures/entity/equipment/humanoid_leggings/iron.png";

                case "textures/models/armor/netherite_layer_1.png" -> "textures/entity/equipment/humanoid/netherite.png";
                case "textures/models/armor/netherite_layer_2.png" -> "textures/entity/equipment/humanoid_leggings/netherite.png";

                case "textures/models/armor/leather_layer_1.png" -> "textures/entity/equipment/humanoid/leather.png";
                case "textures/models/armor/leather_layer_2.png" -> "textures/entity/equipment/humanoid_leggings/leather.png";

                case "textures/models/armor/leather_layer_1_overlay.png" -> "textures/entity/equipment/humanoid/leather_overlay.png";
                case "textures/models/armor/leather_layer_2_overlay.png" -> "textures/entity/equipment/humanoid_leggings/leather_overlay.png";

                case "textures/models/armor/diamond_layer_1.png" -> "textures/entity/equipment/humanoid/diamond.png";
                case "textures/models/armor/diamond_layer_2.png" -> "textures/entity/equipment/humanoid_leggings/diamond.png";

                // Was changed in resource pack format v13
                case "textures/misc/enchanted_item_glint.png" -> ItemFeatureRenderer.ENCHANTED_GLINT_ITEM.getPath();
                case "textures/misc/enchanted_glint_entity.png" -> ItemFeatureRenderer.ENCHANTED_GLINT_ARMOR.getPath();

                // Was changed in MC 1.21.11
                case "textures/environment/sun.png" -> "textures/environment/celestial/sun.png";
                // case "textures/environment/moon_phases.png" ->  // Generated manually

                default -> path;
            };
            id = id.withPath(path);
        }
        return id;
    }

    public static CompareOp reverseCompareOp(CompareOp op) {
        if (op == CompareOp.LESS_THAN) {
            return CompareOp.GREATER_THAN;
        } else if (op == CompareOp.GREATER_THAN) {
            return CompareOp.LESS_THAN;
        } else if (op == CompareOp.LESS_THAN_OR_EQUAL) {
            return CompareOp.GREATER_THAN_OR_EQUAL;
        } else if (op == CompareOp.GREATER_THAN_OR_EQUAL) {
            return CompareOp.LESS_THAN_OR_EQUAL;
        }
        return op;
    }

    public static boolean textureFormatSupportsBlend(GpuFormat format) {
        return
            format.componentType() != GpuFormat.ComponentType.SINT_8 &&
            format.componentType() != GpuFormat.ComponentType.UINT_8 &&
            format.componentType() != GpuFormat.ComponentType.SINT_16 &&
            format.componentType() != GpuFormat.ComponentType.UINT_16 &&
            format.componentType() != GpuFormat.ComponentType.SINT_32 &&
            format.componentType() != GpuFormat.ComponentType.UINT_32 &&
            format != GpuFormat.RGB10A2_UINT &&
            format.componentCount() != 3;
    }

    public static boolean textureViewsAreEqual(GpuTextureView a, GpuTextureView b) {
        var ae = (GpuTextureViewExtended) a;
        var be = (GpuTextureViewExtended) b;
        return
            a.texture() == b.texture() &&
            a.baseMipLevel() == b.baseMipLevel() &&
            a.mipLevels() == b.mipLevels() &&
            ae.canpipe_baseArrayLayer() == be.canpipe_baseArrayLayer() &&
            ae.canpipe_layerCount() == be.canpipe_layerCount();
    }

    public static void onSpvCompilationError(String log, Identifier shaderLocation, String src) {
        Path compilationErrorsPath = CanPipe.getGlslToSpvCompilationErrorsDirPath();
        try {
            Files.createDirectories(compilationErrorsPath);
            Files.writeString(
                compilationErrorsPath.resolve(shaderLocation.toString().replace("/", "--").replace(":", "--")),
                src+"\n"+log
            );
        } catch (IOException e) {
            CanPipe.LOGGER.warn("Couldn't save \""+shaderLocation.toString()+"\" compilation error", e);
        }
        throw new RuntimeException("Couldn't compile shader:\n"+log);  // spv log already includes file path
    };

    public static void onUnhandledUniform(Identifier pipelineLocation, String shaderName, SpvModule.Reflection.Descriptor descriptor) {
        var type = descriptor.resourceType() == Spvc.SPVC_RESOURCE_TYPE_SAMPLED_IMAGE ? "Sampler" : "Uniform";
        CanPipe.LOGGER.warn(type+" \""+descriptor.name()+"\" isn't handled by shader \""+shaderName+"\" of pipeline \""+pipelineLocation+"\"");
    }

    public static void deleteGlslToSpvCompilationErrorLogs() {
        Path compilationErrorsPath = CanPipe.getGlslToSpvCompilationErrorsDirPath();
        if (!Files.exists(compilationErrorsPath)) {
            return;
        }
        try {
            Files.walkFileTree(compilationErrorsPath, new SimpleFileVisitor<Path>() {
                @Override
                public @NonNull FileVisitResult visitFile(@NonNull Path file, @NonNull BasicFileAttributes attrs) throws IOException {
                    Files.delete(file);
                    return FileVisitResult.CONTINUE;
                }
                @Override
                public @NonNull FileVisitResult postVisitDirectory(@NonNull Path dir, IOException exc) throws IOException {
                    Files.delete(dir);
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            CanPipe.LOGGER.error("Couldn't delete previous compilation errors", e);
        }
    }

    public static RenderPipeline weatherRenderPipelineWithDepthWrite(RenderPipeline renderPipeline) {
        if (renderPipeline != RenderPipelines.WEATHER) {
            throw new RuntimeException("Unexpected render pipeline: \""+renderPipeline+"\"");
        }
        return new RenderPipeline(
            renderPipeline.getLocation(),
            renderPipeline.getShaders(),
            renderPipeline.getShaderDefines(),
            renderPipeline.getBindGroupLayouts(),
            renderPipeline.getColorTargetStates().toArray(new ColorTargetState[0]),
            new DepthStencilState(renderPipeline.getDepthStencilState().depthTest(), true  /* write depth */),
            renderPipeline.getPolygonMode(),
            renderPipeline.isCull(),
            renderPipeline.getVertexFormatBindings().toArray(new VertexFormat[0]),
            renderPipeline.getPrimitiveTopology(),
            renderPipeline.pushConstantSize(),
            renderPipeline.getSortKey()
        ) {};
    }

}