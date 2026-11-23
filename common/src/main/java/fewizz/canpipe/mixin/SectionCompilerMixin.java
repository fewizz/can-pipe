package fewizz.canpipe.mixin;

import org.apache.commons.lang3.tuple.MutablePair;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.At.Shift;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.SectionBufferBuilder;
import com.mojang.blaze3d.vertex.VertexFormat;

import fewizz.canpipe.CanPipe;
import fewizz.canpipe.material.MaterialMap;
import fewizz.canpipe.material.MaterialMaps;
import fewizz.canpipe.mixininterface.SectionBufferBuilderExtended;
import fewizz.canpipe.mixininterface.VertexConsumerExtended;
import fewizz.canpipe.pipeline.Pipelines;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(SectionCompiler.class)
public class SectionCompilerMixin {

    @Unique ThreadLocal<MutablePair<BlockState, MaterialMap>> canpipe_capturedBlockState = new ThreadLocal<>();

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
    void beforeTessellating(CallbackInfoReturnable<SectionCompiler.Results> ci, @Local BlockState blockState) {
        this.canpipe_capturedBlockState.set(MutablePair.of(blockState, null));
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
    void beforePuttingQuad(CallbackInfo ci, @Local SectionBufferBuilder builder, @Local BakedQuad quad) {
        if (builder instanceof SectionBufferBuilderExtended sbb) {
            var blockStateAndMaterialMap = this.canpipe_capturedBlockState.get();
            if (blockStateAndMaterialMap.right == null) {
                blockStateAndMaterialMap.right = MaterialMaps.getForBlockState(blockStateAndMaterialMap.left);
            }

            if (blockStateAndMaterialMap.right != null) {
                sbb.canpipe_setPendingMaterial(blockStateAndMaterialMap.right.getMaterial(quad.materialInfo().sprite()));
            }

            // sbc.canpipe_forceNormalRecomputation(true);
        }
    }

    /*@Inject(
        method = {"lambda$compile$0", "lambda$compile$1"},
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/BufferBuilder;putBlockBakedQuad("+
                "FFF"+
                "Lnet/minecraft/client/resources/model/geometry/BakedQuad;"+
                "Lcom/mojang/blaze3d/vertex/QuadInstance;"+
            ")V",
            shift = Shift.AFTER
        )
    )
    void afterPuttingQuad(CallbackInfo ci, @Local SectionBufferBuilder builder) {
        if (builder instanceof SectionBufferBuilderExtended sbb) {
            // sbb.canpipe_setScopedMaterialSupplier(null);
        }
    }*/

    // TODO
    /*@ModifyExpressionValue(
        method = "getOrBeginLayer",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/chunk/ChunkSectionLayer;vertexFormat()Lcom/mojang/blaze3d/vertex/VertexFormat;"
        )
    )
    VertexFormat replaceVertexFormat(VertexFormat vertexFormat) {
        if (Pipelines.getCurrent() != null) {
            vertexFormat = CanPipe.VertexFormats.BLOCK;
        }
        return vertexFormat;
    }*/

}
