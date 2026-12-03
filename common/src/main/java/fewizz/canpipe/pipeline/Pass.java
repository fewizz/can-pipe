package fewizz.canpipe.pipeline;

import java.util.List;

import com.mojang.renderpearl.api.commands.CommandEncoder;

import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;

public abstract class Pass implements AutoCloseable {

    public final Identifier id;
    public final Framebuffer framebuffer;

    Pass(Identifier id, Framebuffer framebuffer) {
        this.id = id;
        this.framebuffer = framebuffer;
    }

    public abstract void apply(CommandEncoder commandEncoder);

    @Override
    public abstract void close();

    public List<AbstractTexture> inputs() {
        return List.of();
    }

}
