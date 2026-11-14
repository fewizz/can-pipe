package fewizz.canpipe.renderpearl.mixin;

import org.lwjgl.opengl.ARBDirectStateAccess;
import org.lwjgl.opengl.GL33C;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.backend.opengl.DirectStateAccess;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

@Mixin(DirectStateAccess.Core.class)
public abstract class GlDirectStateAccessCoreMixin extends DirectStateAccess {

    public GlDirectStateAccessCoreMixin(GlStateManager stateManager) { super(stateManager); }

    @WrapOperation(
        method = "bindFrameBufferTextures",
        at = @At(
            value = "INVOKE",
            target = "Lorg/lwjgl/opengl/ARBDirectStateAccess;glNamedFramebufferTexture(IIII)V"
        )
    )
    void layeredAttachment(
        int framebuffer, int attachment, int texture, int level,
        Operation<Void> operation
    ) {
        int realTextureTarget = ((GlStateManagerAccessor) this.stateManager).canpipe_callGetTextureTarget(texture);
        if (realTextureTarget == GL33C.GL_TEXTURE_2D_ARRAY || realTextureTarget == GL33C.GL_TEXTURE_CUBE_MAP) {
            int layer = level >>> 16;
            level = level & 0xFFFF;
            ARBDirectStateAccess.glNamedFramebufferTextureLayer(framebuffer, attachment, texture, level, layer);
        }
        else {
            operation.call(framebuffer, attachment, texture, level);
        }
    }

}
