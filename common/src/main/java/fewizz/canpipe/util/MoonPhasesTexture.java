package fewizz.canpipe.util;

import java.util.List;
import java.util.stream.Stream;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;

import fewizz.canpipe.pipeline.Texture;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

public class MoonPhasesTexture extends Texture {
    // In 1.21.11, `textures/environment/moon_phases.png` is divided into
    // moon/full_moon, moon/waning_gibbous, moon/third_quarter, moon/waning_crescent
    // moon/new_moon, moon/waxing_crescent, moon/first_quarter, moon/waxing_gibbous

    public MoonPhasesTexture() {
        super(
            "can-pipe: moon phases",
            RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST),
            false,  // sampler is taken from cache, don't close it
            false,  // don't recreate on resize
            () -> createMoonPhasesTexture()
        );
    }

    private static GpuTexture createMoonPhasesTexture() {
        Minecraft mc = Minecraft.getInstance();

        List<NativeImage> phases = Stream.of(
            "full_moon", "waning_gibbous", "third_quarter", "waning_crescent",
            "new_moon", "waxing_crescent", "first_quarter", "waxing_gibbous"
        ).map(phaseName -> {
            try {
                var resource = mc.getResourceManager().getResourceOrThrow(Identifier.withDefaultNamespace("textures/environment/celestial/moon/"+phaseName+".png"));
                return NativeImage.read(resource.open());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }).toList();

        var gpuDevice = RenderSystem.getDevice();
        var commandEncoder = gpuDevice.createCommandEncoder();

        int w = phases.get(0).getWidth();
        int h = phases.get(0).getHeight();

        var texture = gpuDevice.createTexture(
            "can-pipe: moon phases",
            GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
            GpuFormat.RGBA8_UNORM,
            w * 4, h * 2,
            1, 1
        );

        try (NativeImage nativeImage = new NativeImage(w*4, h*2, false)) {
            for (int y = 0; y < 2; ++y) {
                for (int x = 0; x < 4; ++x) {
                    phases.get(y*4+x).copyRect(
                        nativeImage,
                        0, 0,  // src x/y
                        x*w, y*h,  // dst x/y
                        w, h,
                        false, false  // don't mirror
                    );
                }
            }
            commandEncoder.writeToTexture(texture, nativeImage.getPixelBytes(), 0, 0, 0, 0, nativeImage.getWidth(), nativeImage.getHeight());
        }

        return texture;
    }

}
