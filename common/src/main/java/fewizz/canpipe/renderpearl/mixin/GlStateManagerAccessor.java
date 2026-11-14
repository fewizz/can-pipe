package fewizz.canpipe.renderpearl.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import com.mojang.renderpearl.backend.opengl.GlStateManager;

@Mixin(value = GlStateManager.class, priority = 1001)
public interface GlStateManagerAccessor {

    @Invoker(value = "canpipe_setTextureTarget")
    void canpipe_setTextureTarget(int id, int target);

    @Invoker(value = "canpipe_getTextureTarget")
    int canpipe_getTextureTarget(int id);

}
