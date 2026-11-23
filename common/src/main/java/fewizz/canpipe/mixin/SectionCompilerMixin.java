package fewizz.canpipe.mixin;

import org.apache.commons.lang3.tuple.MutablePair;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.SectionBufferBuilder;

import fewizz.canpipe.material.MaterialMap;
import fewizz.canpipe.material.MaterialMaps;
import fewizz.canpipe.mixininterface.SectionBufferBuilderExtended;
import fewizz.canpipe.mixininterface.TextureAtlasExtended;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.data.AtlasIds;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

@Mixin(SectionCompiler.class)
public class SectionCompilerMixin {

    @Unique ThreadLocal<MutablePair<BlockState, MaterialMap>> canpipe_capturedBlockState = new ThreadLocal<>();
    @Unique ThreadLocal<MutablePair<FluidState, MaterialMap>> canpipe_capturedFluidState = new ThreadLocal<>();

    @Inject(
        method = {
            "compile("+
                "Lnet/minecraft/core/SectionPos;"+
                "Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;"+
                "Lcom/mojang/blaze3d/vertex/VertexSorting;"+
                "Lnet/minecraft/client/renderer/SectionBufferBuilderPack;"+
            ")Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;",
            "compile("+  // NeoForge
                "Lnet/minecraft/core/SectionPos;"+
                "Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;"+
                "Lcom/mojang/blaze3d/vertex/VertexSorting;"+
                "Lnet/minecraft/client/renderer/SectionBufferBuilderPack;"+
                "Ljava/util/List;"+
            ")Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;"
        },
        require = 1,
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/block/ModelBlockRenderer;tesselateBlock("+
                "Lnet/minecraft/client/renderer/block/BlockQuadOutput;"+
                "FFF"+
                "Lnet/minecraft/client/renderer/block/BlockAndTintGetter;"+
                "Lnet/minecraft/core/BlockPos;"+
                "Lnet/minecraft/world/level/block/state/BlockState;"+
                "Lnet/minecraft/client/renderer/block/dispatch/BlockStateModel;"+
                "J"+
            ")V"
        )
    )
    void beforeTessellatingBlock(CallbackInfoReturnable<SectionCompiler.Results> ci, @Local BlockState blockState) {
        this.canpipe_capturedBlockState.set(MutablePair.of(blockState, null));
    }

    @Inject(
        method = {
            "compile("+
                "Lnet/minecraft/core/SectionPos;"+
                "Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;"+
                "Lcom/mojang/blaze3d/vertex/VertexSorting;"+
                "Lnet/minecraft/client/renderer/SectionBufferBuilderPack;"+
            ")Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;",
            "compile("+  // NeoForge
                "Lnet/minecraft/core/SectionPos;"+
                "Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;"+
                "Lcom/mojang/blaze3d/vertex/VertexSorting;"+
                "Lnet/minecraft/client/renderer/SectionBufferBuilderPack;"+
                "Ljava/util/List;"+
            ")Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;"
        },
        require = 1,
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/block/FluidRenderer;tesselate"
        )
    )
    void beforeTessellatingFluid(CallbackInfoReturnable<SectionCompiler.Results> ci, @Local FluidState fluidState) {
        this.canpipe_capturedFluidState.set(MutablePair.of(fluidState, null));
    }

    @Inject(
        method = {"lambda$compile$0", "lambda$compile$1"},
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/SectionBufferBuilder;addQuad("+
                "FFF"+
                "Lnet/minecraft/client/resources/model/geometry/BakedQuad;"+
                "Lcom/mojang/blaze3d/vertex/QuadInstance;"+
            ")V"
        )
    )
    void beforePuttingBlockQuad(CallbackInfo ci, @Local SectionBufferBuilder builder, @Local BakedQuad quad) {
        if (builder instanceof SectionBufferBuilderExtended sbb) {
            var blockStateAndMaterialMap = this.canpipe_capturedBlockState.get();
            if (blockStateAndMaterialMap.right == null) {
                blockStateAndMaterialMap.right = MaterialMaps.getForBlockState(blockStateAndMaterialMap.left);
            }

            if (blockStateAndMaterialMap.right != null) {
                sbb.canpipe_setPendingMaterial(blockStateAndMaterialMap.right.getMaterial(quad.materialInfo().sprite()));
            }
        }
    }

    @Inject(
        method = "lambda$compile$2",
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/SectionBufferBuilder;addFluidQuad"
        )
    )
    void beforePuttingFluidQuad(CallbackInfo ci, @Local SectionBufferBuilder builder, @Local BakedQuad quad) {
        if (builder instanceof SectionBufferBuilderExtended sbb) {
            var fluidStateAndMaterialMap = this.canpipe_capturedFluidState.get();
            if (fluidStateAndMaterialMap.right == null) {
                fluidStateAndMaterialMap.right = MaterialMaps.getForFluidState(fluidStateAndMaterialMap.left);
            }

            if (fluidStateAndMaterialMap.right != null) {
                TextureAtlas atlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS);
                var sprites = ((TextureAtlasExtended) atlas).canpipe_getSprites();

                // TODO. Disgusting. Can't think of other universal way for finding sprite
                float u0 = UVPair.unpackU(quad.packedUV0());
                float v0 = UVPair.unpackV(quad.packedUV0());

                float u1 = UVPair.unpackU(quad.packedUV1());
                float v1 = UVPair.unpackV(quad.packedUV1());

                float u2 = UVPair.unpackU(quad.packedUV2());
                float v2 = UVPair.unpackV(quad.packedUV2());

                TextureAtlasSprite foundSprite = null;

                for (var sprite : sprites.values()) {
                    if (
                        spriteContainsUV(sprite, u0, v0) &&
                        spriteContainsUV(sprite, u1, v1) &&
                        spriteContainsUV(sprite, u2, v2)
                    ) {
                        foundSprite = sprite;
                        break;
                    }
                }

                sbb.canpipe_setPendingMaterial(fluidStateAndMaterialMap.right.getMaterial(foundSprite));
            }
        }
    }

    @Unique
    private static boolean spriteContainsUV(TextureAtlasSprite sprite, float u, float v) {
        return
            sprite.getU0() <= u && u <= sprite.getU1() &&
            sprite.getV0() <= v && v <= sprite.getV1();
    }

}
