package fewizz.canpipe.mixininterface;

import java.util.function.Function;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.mojang.blaze3d.vertex.VertexConsumer;

import fewizz.canpipe.material.Material;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

public interface VertexConsumerExtended extends VertexConsumer {

    boolean canpipe_hasMaterialIndex();
    boolean canpipe_hasSpriteIndex();
    boolean canpipe_hasAO();

    /**
     * Will be applied on next <code>addVertex()</code> only
     * (i.e., it should be called before <code>addVertex()</code>)
     * If not provided, <code>1.0F</code> will be used.
     */
    void canpipe_setPendingAO(float ao);

    /**
     * Persistent state. If enabled, <code>addNormal()</code> will be ignored,
     * and normal will be recalculated in <code>endLastVertex()</code>
     */
    void canpipe_forceNormalRecomputation(boolean recompute);

    /**
     * Used if pending sprite index is not set for current primitive by `canpipe_setPendingSpriteIndex`
     */
    void canpipe_setScopedSpriteSupplier(Supplier<TextureAtlasSprite> spriteSupplier);
    void canpipe_setPendingSpriteIndex(int spriteIndex);

    /**
     * Used if pending material index is not set for current primitive by `canpipe_setPendingMaterialIndex`
     */
    void canpipe_setScopedMaterialSupplier(Function<TextureAtlasSprite, Material> materialSupplier);
    void canpipe_setPendingMaterialIndex(short materialIndex);

    void canpipe_setScopedGlint(boolean glint);
    void canpipe_setScopedEntityGlint(boolean glint);

    float canpipe_getU(int vertexOffset);
    float canpipe_getV(int vertexOffset);

    public static byte canpipe_getMaterialFlags(@Nullable Material material, boolean glint, boolean entityGlint) {
        byte materialFlags = (byte) 0;

        materialFlags |= (byte) (glint ? 1 : 0) << 0;
        materialFlags |= (byte) (entityGlint ? 1 : 0) << 1;

        if (material != null) {
            materialFlags |= (byte) (material.disableAO() ? 1 : 0) << 2;
            materialFlags |= (byte) (material.disableDiffuse() ? 1 : 0) << 3;
            materialFlags |= (byte) (material.disableColorIndex() ? 1 : 0) << 4;
            materialFlags |= (byte) (material.emissive() ? 1 : 0) << 5;
        }

        return materialFlags;
    }

}
