package fewizz.canpipe.pipeline;

import java.util.function.Supplier;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;

import fewizz.canpipe.renderpearl.GpuDeviceExtended;


public class Texture implements AutoCloseable {
    private final GpuSampler sampler;
    private GpuTexture texture;
    private GpuTextureView textureView;

    private final Supplier<GpuTexture> gpuTextureSupplier;
    private final boolean recreateOnResize;
    private final boolean closeSampler;

    public Texture(String name, GpuSampler sampler, boolean closeSampler, boolean recreateOnResize, Supplier<GpuTexture> gpuTextureUpdater) {
        this.gpuTextureSupplier = gpuTextureUpdater;
        this.recreateOnResize = recreateOnResize;
        this.sampler = sampler;
        this.closeSampler = closeSampler;
        this.texture = this.gpuTextureSupplier.get();
        this.textureView = ((GpuDeviceExtended) RenderSystem.getDevice()).canpipe_createTextureView(
            this.texture, 0, this.texture.getMipLevels(), 0, this.texture.getDepthOrLayers()
        );
    }

    @Override
    public void close() {
        this.texture.close();
        this.textureView.close();
        if (closeSampler) { this.sampler.close(); }
    }

    public GpuSampler getSampler() {
        return this.sampler;
    }

    public GpuTexture getTexture() {
        return this.texture;
    }

    public GpuTextureView getTextureView() {
        return this.textureView;
    }

    void onWindowSizeChanged() {
        if (this.recreateOnResize) {
            this.texture.close();
            this.textureView.close();
            this.texture = this.gpuTextureSupplier.get();
            this.textureView = ((GpuDeviceExtended) RenderSystem.getDevice()).canpipe_createTextureView(
                this.texture, 0, this.texture.getMipLevels(), 0, this.texture.getDepthOrLayers()
            );
        }
    }

}
