package fewizz.canpipe.renderpearl.mixin;

import java.nio.ByteBuffer;
import java.util.OptionalDouble;

import org.apache.commons.lang3.function.TriConsumer;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL33C;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.backend.opengl.GlDevice;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import fewizz.canpipe.renderpearl.DeviceInfoExtended;
import fewizz.canpipe.renderpearl.GpuDeviceBackendExtended;
import net.minecraft.resources.Identifier;

@Mixin(GlDevice.class)
public abstract class GlDeviceMixin implements GpuDeviceBackendExtended {

    @Shadow @Final private GlStateManager stateManager;

    @Unique private DeviceInfoExtended canpipe_deviceInfo;
    @Unique private TriConsumer<String, Identifier, String> canpipe_onCompilationError = null;
    @Unique private String canpipe_compilationLog = null;

    @Unique private int canpipe_pendingTextureViewBaseLayer = -1;
    @Unique private int canpipe_pendingTextureViewLayerCount = -1;

    @Unique private AddressMode canpipe_addressModeW = null;
    @Unique private CompareOp canpipe_compareOp = null;
    @Unique private Boolean canpipe_linearMipmap = null;

    @Override
    public GpuSampler canpipe_createSampler(
        AddressMode u, AddressMode v,
        FilterMode min, FilterMode mag,
        int maxAnisotropy, OptionalDouble maxLod,
        AddressMode w, @Nullable CompareOp compareOp, boolean linearMipmap
    ) {
        try {
            this.canpipe_addressModeW = w;
            this.canpipe_compareOp = compareOp;
            this.canpipe_linearMipmap = linearMipmap;
            return this.createSampler(u, v, min, mag, maxAnisotropy, maxLod);
        } finally {
            this.canpipe_addressModeW = null;
            this.canpipe_compareOp = null;
            this.canpipe_linearMipmap = null;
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
    void onInit(CallbackInfo ci) {
        this.canpipe_deviceInfo = new DeviceInfoExtended(
            new DeviceInfoExtended.DeviceLimitsExtended(
                GL33C.glGetInteger(GL33C.GL_MAX_COLOR_ATTACHMENTS)  // 26.3 uses GL_MAX_DRAW_BUFFERS :thinking:
            )
        );
    }

    @Inject(
        method = "createTexture("+
            "Ljava/lang/String;ILcom/mojang/renderpearl/api/GpuFormat;IIII"+
        ")Lcom/mojang/renderpearl/api/textures/GpuTexture;",
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/renderpearl/backend/opengl/GlStateManager;_bindTexture(I)V"
        )
    )
    void beforeBindingTexture2D(
        CallbackInfoReturnable<Void> ci,
        @Local(argsOnly = true, ordinal = 3) int depthOrLayers,
        @Local(ordinal = 5) int id
    ) {
        if (depthOrLayers > 1) {
            ((GlStateManagerAccessor) this.stateManager).canpipe_callSetTextureTarget(id, GL33C.GL_TEXTURE_2D_ARRAY);
        }
    }

    @ModifyExpressionValue(
        method = "createTexture("+
            "Ljava/lang/String;ILcom/mojang/renderpearl/api/GpuFormat;IIII"+
        ")Lcom/mojang/renderpearl/api/textures/GpuTexture;",
        at = @At(value = "CONSTANT", args = "intValue=3553")  // GL_TEXTURE_2D
    )
    int changeTarget(int target, @Local(argsOnly = true, ordinal = 3) int depthOrLayers) {
        if (depthOrLayers > 1) {
            target = GL33C.GL_TEXTURE_2D_ARRAY;
        }
        return target;
    }

    @ModifyExpressionValue(
        method = "createTexture("+
            "Ljava/lang/String;ILcom/mojang/renderpearl/api/GpuFormat;IIII"+
        ")Lcom/mojang/renderpearl/api/textures/GpuTexture;",
        at = @At(value = "CONSTANT", args = "intValue=34067")  // GL_TEXTURE_CUBE_MAP
    )
    int onGettingCubemapTarget(int target, @Local(ordinal = 5) int id) {
        ((GlStateManagerAccessor) this.stateManager).canpipe_callSetTextureTarget(id, GL33C.GL_TEXTURE_CUBE_MAP);
        return target;
    }

    @WrapWithCondition(
        method = "createTexture("+
            "Ljava/lang/String;ILcom/mojang/renderpearl/api/GpuFormat;IIII"+
        ")Lcom/mojang/renderpearl/api/textures/GpuTexture;",
        at = @At(
            value = "INVOKE",
            target = "Lorg/lwjgl/opengl/GL33C;glTexImage2D(IIIIIIIILjava/nio/ByteBuffer;)V",
            ordinal = 1
        )
    )
    boolean texImage3DIfLayerGreaterThanOne(
        int target, int level, int internalformat, int width, int height, int border, int format, int type, ByteBuffer pixels,
        @Local(argsOnly = true, ordinal = 3) int depthOrLayers
    ) {
        if (depthOrLayers > 1) {
            GL33C.glTexImage3D(GL33C.GL_TEXTURE_2D_ARRAY, level, internalformat, width, height, depthOrLayers, 0, format, type, pixels);
            return false;
        }
        return true;
    }

}
