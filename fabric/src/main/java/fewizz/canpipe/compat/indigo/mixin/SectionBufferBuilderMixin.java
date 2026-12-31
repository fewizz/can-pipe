package fewizz.canpipe.compat.indigo.mixin;

import java.nio.ByteBuffer;

import org.joml.Vector2f;
import org.joml.Vector2fc;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.SectionBufferBuilder;

import fewizz.canpipe.compat.indigo.QuadViewExtended;
import fewizz.canpipe.material.Material;
import fewizz.canpipe.material.Materials;
import fewizz.canpipe.mixininterface.TextureAtlasExtended;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;

@Mixin(value = SectionBufferBuilder.class, priority = 1002)
public class SectionBufferBuilderMixin {

    @Shadow @Final private ChunkSectionLayer layer;

    @Shadow @Nullable private ByteBuffer bakedQuadData = null;
    @Shadow private int bakedQuadCount = 0;

    @Shadow private boolean canpipe_extended;
    @Shadow private Material canpipe_pendingMaterial;

    @Shadow private void canpipe_setNormalAndTangent(
        Vector3fc v0, Vector3fc v1, Vector3fc v2, Vector3fc v3,
        Vector2fc uv0, Vector2fc uv1, Vector2fc uv2,
        long pointer, int vertexBufferBakedFaceCornerSize
    ) {}

    @Shadow private void canpipe_setMaterialAndSpriteIndex(Material material, TextureAtlasSprite sprite, long pointer) {}

    @Shadow private static Vector2f canpipe_unpackUV(long uv) { return null; }

    @Inject(
        method = "addQuad(Lnet/fabricmc/fabric/api/client/renderer/v1/mesh/QuadView;FFFIIJ)V",
        at = @At("TAIL")
    )
    void onAddQuad(CallbackInfo ci, @Local QuadView quadView, @Local(name = "pointer") long pointer) {
        if (!this.canpipe_extended) { return; }

        var extraData = ((QuadViewExtended) quadView).canpipe_getExtraData();

        Material material = null;
        if (this.canpipe_pendingMaterial != null) {
            material = this.canpipe_pendingMaterial;
            this.canpipe_pendingMaterial = null;
        }
        else if (extraData[1] != -1) {
            int materialIndex = extraData[1];
            material = Materials.get((short) materialIndex);
        }

        int spriteIndex = extraData[0];
        TextureAtlas atlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(quadView.atlas().getId());
        TextureAtlasSprite sprite = ((TextureAtlasExtended) atlas).canpipe_getSpriteById(spriteIndex);

        this.canpipe_setMaterialAndSpriteIndex(material, sprite, pointer);
    }

    @Inject(
        method = "getOrRegisterBakedQuad(Lnet/fabricmc/fabric/api/client/renderer/v1/mesh/QuadView;)I",
        at = @At(value = "INVOKE", target = "nextBakedQuadIndex()I")
    )
    void onWriteQuadView(
        CallbackInfoReturnable<Integer> ci,
        @Local QuadView quadView,
        @Local long pointer
    ) {
        if (!this.canpipe_extended) { return; }

        int vertexBufferBakedFaceCornerSize = this.layer.vertexBufferBakedFaceSize() / 4;

        pointer -= 4*vertexBufferBakedFaceCornerSize;  // rewinding pointer back

        var v0 = quadView.copyPos(0, new Vector3f());
        var v1 = quadView.copyPos(1, new Vector3f());
        var v2 = quadView.copyPos(2, new Vector3f());
        var v3 = quadView.copyPos(3, new Vector3f());

        var uv0 = quadView.copyUv(0, new Vector2f());
        var uv1 = quadView.copyUv(1, new Vector2f());
        var uv2 = quadView.copyUv(2, new Vector2f());

        this.canpipe_setNormalAndTangent(v0, v1, v2, v3, uv0, uv1, uv2, pointer, vertexBufferBakedFaceCornerSize);
    }

    @Inject(
        method = "getOrRegisterBakedQuad(Lnet/minecraft/client/resources/model/geometry/BakedQuad;)I",
        at = @At(value = "INVOKE", target = "nextBakedQuadIndex()I")
    )
    void onWriteBakedQuad(
        CallbackInfoReturnable<Integer> ci,
        @Local BakedQuad quad
    ) {
        if (!this.canpipe_extended) { return; }

        int vertexBufferBakedFaceCornerSize = this.layer.vertexBufferBakedFaceSize() / 4;

        long pointer = MemoryUtil.memAddress(this.bakedQuadData) + (long) bakedQuadCount * layer.vertexBufferBakedFaceSize();

        // pointer -= 4*vertexBufferBakedFaceCornerSize;  // rewinding pointer back

        var v0 = quad.position(0);
        var v1 = quad.position(1);
        var v2 = quad.position(2);
        var v3 = quad.position(3);

        var uv0 = canpipe_unpackUV(quad.packedUV(0));
        var uv1 = canpipe_unpackUV(quad.packedUV(1));
        var uv2 = canpipe_unpackUV(quad.packedUV(2));

        this.canpipe_setNormalAndTangent(v0, v1, v2, v3, uv0, uv1, uv2, pointer, vertexBufferBakedFaceCornerSize);
    }

}
