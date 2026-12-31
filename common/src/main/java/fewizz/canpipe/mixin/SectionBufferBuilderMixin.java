package fewizz.canpipe.mixin;

import org.apache.commons.lang3.tuple.Pair;
import org.joml.Vector2f;
import org.joml.Vector2fc;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.SectionBufferBuilder;

import fewizz.canpipe.material.Material;
import fewizz.canpipe.mixininterface.SectionBufferBuilderExtended;
import fewizz.canpipe.mixininterface.TextureAtlasSpriteExtended;
import fewizz.canpipe.mixininterface.VertexConsumerExtended;
import fewizz.canpipe.pipeline.Pipelines;
import fewizz.canpipe.util.NormalAndTangent;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;

@Mixin(value = SectionBufferBuilder.class, priority = 1001)
public class SectionBufferBuilderMixin implements SectionBufferBuilderExtended {

    @Shadow @Final private ChunkSectionLayer layer;

    @Unique private boolean canpipe_extended;
    @Unique private Material canpipe_pendingMaterial;

    @Override public void canpipe_setPendingMaterial(Material material) { this.canpipe_pendingMaterial = material; }

    @Inject(method = "<init>", at = @At("RETURN"))
    void onInit(CallbackInfo ci) {
        this.canpipe_extended = Pipelines.getCurrent() != null;
    }

    @Inject(
        method = "addQuad(Lnet/minecraft/client/resources/model/geometry/BakedQuad;FFFIIJ)V",
        at = @At("TAIL")
    )
    void onAddQuad(CallbackInfo ci, @Local BakedQuad quad, @Local(name = "pointer") long pointer) {
        if (!this.canpipe_extended) { return; }

        this.canpipe_setMaterialAndSpriteIndex(canpipe_pendingMaterial, quad.materialInfo() != null ? quad.materialInfo().sprite() : null, pointer);
        this.canpipe_pendingMaterial = null;
    }

    @Inject(
        method = "writeBakedQuad",
        at = @At("RETURN")
    )
    void onWriteBakedQuad(
        CallbackInfo ci,
        @Local BakedQuad bakedQuad,
        @Local long pointer,
        @Local(name = "vertexBufferBakedFaceCornerSize") int vertexBufferBakedFaceCornerSize
    ) {
        if (!this.canpipe_extended) { return; }

        pointer -= 4*vertexBufferBakedFaceCornerSize;  // rewinding pointer back

        var v0 = bakedQuad.position(0);
        var v1 = bakedQuad.position(1);
        var v2 = bakedQuad.position(2);
        var v3 = bakedQuad.position(3);

        var uv0 = canpipe_unpackUV(bakedQuad.packedUV0());
        var uv1 = canpipe_unpackUV(bakedQuad.packedUV1());
        var uv2 = canpipe_unpackUV(bakedQuad.packedUV2());

        this.canpipe_setNormalAndTangent(v0, v1, v2, v3, uv0, uv1, uv2, pointer, vertexBufferBakedFaceCornerSize);
    }

    @Unique
    private void canpipe_setNormalAndTangent(
        Vector3fc v0, Vector3fc v1, Vector3fc v2, Vector3fc v3,
        Vector2fc uv0, Vector2fc uv1, Vector2fc uv2,
        long pointer, int vertexBufferBakedFaceCornerSize
    ) {
        // Normal
        Vector3f normal0 = NormalAndTangent.computeNormal(v0.x(), v0.y(), v0.z(), v1.x(), v1.y(), v1.z(), v2.x(), v2.y(), v2.z());
        Vector3f normal1 = NormalAndTangent.computeNormal(v2.x(), v2.y(), v2.z(), v3.x(), v3.y(), v3.z(), v0.x(), v0.y(), v0.z());
        Vector3f mid = new Vector3f(normal0).add(normal1).normalize();

        MemoryUtil.memCopy(new byte[] {
            canpipe_normalIntValueWithoutClamp(mid.x),
            canpipe_normalIntValueWithoutClamp(mid.y),
            canpipe_normalIntValueWithoutClamp(mid.z)
        }, pointer + 24 + vertexBufferBakedFaceCornerSize*0);
        // Not pointer + 20, because it can be used by NeoForge's per vertex color
        // https://github.com/neoforged/NeoForge/pull/3748/changes/2a1d9abc737157dcc0ff1611daec0445e8a338f4#diff-1bf260debd76d42ae6e22ea868423ce95cc18df7f8328ef6bf0d79eb429fde8aR17
        // and by Indigo
        // https://github.com/FabricMC/fabric-api/pull/5723/changes#diff-fb1b1d60e9a7beb3841f9ce539126d979584000d901ccd4b4f5c3e1e116adfcaR233

        MemoryUtil.memCopy(new byte[] {
            canpipe_normalIntValueWithoutClamp(normal0.x),
            canpipe_normalIntValueWithoutClamp(normal0.y),
            canpipe_normalIntValueWithoutClamp(normal0.z)
        }, pointer + 24 + vertexBufferBakedFaceCornerSize*1);

        MemoryUtil.memCopy(new byte[] {
            canpipe_normalIntValueWithoutClamp(mid.x),
            canpipe_normalIntValueWithoutClamp(mid.y),
            canpipe_normalIntValueWithoutClamp(mid.z)
        }, pointer + 24 + vertexBufferBakedFaceCornerSize*2);

        MemoryUtil.memCopy(new byte[] {
            canpipe_normalIntValueWithoutClamp(normal1.x),
            canpipe_normalIntValueWithoutClamp(normal1.y),
            canpipe_normalIntValueWithoutClamp(normal1.z)
        }, pointer + 24 + vertexBufferBakedFaceCornerSize*3);

        // Tangent
        Pair<Vector3f, Boolean> tangentPair = NormalAndTangent.computeTangent(
            normal0,
            v0.x(), v0.y(), v0.z(), uv0.x(), uv0.y(),
            v1.x(), v1.y(), v1.z(), uv1.x(), uv1.y(),
            v2.x(), v2.y(), v2.z(), uv2.x(), uv2.y()
        );
        Vector3f tangent = tangentPair.getLeft();
        boolean inverseBitangent = tangentPair.getRight();
        for (int i = 0; i < 4; ++i) {
            MemoryUtil.memCopy(new byte[] {
                canpipe_normalIntValueWithoutClamp(tangent.x),
                canpipe_normalIntValueWithoutClamp(tangent.y),
                canpipe_normalIntValueWithoutClamp(tangent.z),
                canpipe_normalIntValueWithoutClamp(inverseBitangent ? -1.0F : 1.0F)
            }, pointer + 28 + vertexBufferBakedFaceCornerSize*i);
        }
    }

    @Unique
    private void canpipe_setMaterialAndSpriteIndex(Material material, TextureAtlasSprite sprite, long pointer) {
        int materialIndex = material != null ? material.index() : -1;
        int materialIndexAndFlags = (materialIndex << 8) | VertexConsumerExtended.canpipe_getMaterialFlags(material, false, false);
        MemoryUtil.memPutInt(pointer + 24L, materialIndexAndFlags);
        MemoryUtil.memPutInt(pointer + 28L, sprite != null ? ((TextureAtlasSpriteExtended) sprite).canpipe_getIndex() : -1);
    }

    @Unique
    private static byte canpipe_normalIntValueWithoutClamp(float value) {
        return (byte) Math.fma(value, 127.5F, 127.5F);
    }

    @Unique
    private static Vector2f canpipe_unpackUV(long uv) {
        return new Vector2f(UVPair.unpackU(uv), UVPair.unpackV(uv));
    }

}
