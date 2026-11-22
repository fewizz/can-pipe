package fewizz.canpipe.renderpearl.mixin;

import java.util.OptionalDouble;
import java.util.Set;

import org.apache.commons.lang3.function.TriConsumer;
import org.jspecify.annotations.Nullable;
import org.lwjgl.vulkan.VkPhysicalDeviceLimits;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;

import fewizz.canpipe.renderpearl.DeviceInfoExtended;
import fewizz.canpipe.renderpearl.GpuDeviceBackendExtended;
import net.minecraft.resources.Identifier;

@Mixin(VulkanDevice.class)
public abstract class VkDeviceMixin implements GpuDeviceBackendExtended {

    @Unique private DeviceInfoExtended canpipe_deviceInfo;
    @Unique private TriConsumer<String, Identifier, String> canpipe_onCompilationError = null;
    @Unique private String canpipe_compilationLog = null;

    @Unique private int canpipe_pendingTextureViewBaseLayer = -1;
    @Unique private int canpipe_pendingTextureViewLayerCount = -1;

    @Unique private Set<String> canpipe_expectedInputAttributes;

    @Unique private AddressMode canpipe_addressModeW = null;
    @Unique private Boolean canpipe_linearMipmap = null;
    @Unique private CompareOp canpipe_compareOp = null;

    @Override
    public GpuSampler canpipe_createSampler(
        AddressMode u, AddressMode v,
        FilterMode min, FilterMode mag,
        int maxAnisotropy, OptionalDouble maxLod,
        AddressMode w, @Nullable CompareOp compareOp, boolean linearMipmap
    ) {
        try {
            this.canpipe_addressModeW = w;
            this.canpipe_linearMipmap = linearMipmap;
            this.canpipe_compareOp = compareOp;
            return this.createSampler(u, v, min, mag, maxAnisotropy, maxLod);
        } finally {
            this.canpipe_addressModeW = null;
            this.canpipe_linearMipmap = null;
            this.canpipe_compareOp = null;
        }
    }

    @Override
    public GpuTextureView canpipe_createTextureView(
        GpuTexture gpuTexture, int baseMip, int levelCount,
        int baseLayer, int layerCount // added
    ) {
        try {
            this.canpipe_pendingTextureViewBaseLayer = baseLayer;
            this.canpipe_pendingTextureViewLayerCount = layerCount;
            return this.createTextureView(gpuTexture, baseMip, levelCount);
        }
        finally {
            this.canpipe_pendingTextureViewBaseLayer = -1;
            this.canpipe_pendingTextureViewLayerCount = -1;
        }
    }

    @Override
    public DeviceInfoExtended canpipe_getDeviceInfoExtended() {
        return this.canpipe_deviceInfo;
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    void onInit(CallbackInfo ci, @Local VkPhysicalDeviceLimits limits) {
        this.canpipe_deviceInfo = new DeviceInfoExtended(
            new DeviceInfoExtended.DeviceLimitsExtended(
                limits.maxColorAttachments()
            )
        );
    }

}
