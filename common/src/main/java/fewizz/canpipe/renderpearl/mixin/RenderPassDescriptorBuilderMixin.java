package fewizz.canpipe.renderpearl.mixin;

import java.util.function.Supplier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.mojang.renderpearl.api.commands.RenderPassDescriptor;

import fewizz.canpipe.renderpearl.RenderPassDescriptorBuilderExtended;
import fewizz.canpipe.renderpearl.RenderPassDescriptorExtraOptions;
import fewizz.canpipe.util.WrappedStringSupplierWithExtraElement;


@Mixin(RenderPassDescriptor.Builder.class)
public class RenderPassDescriptorBuilderMixin implements RenderPassDescriptorBuilderExtended {

    @Unique boolean canpipe_withoutBarrier = false;

    @Override
    public void canpipe_withoutBarrier() {
        this.canpipe_withoutBarrier = true;
    }

    @ModifyArg(
        method = "build",
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/renderpearl/api/commands/RenderPassDescriptor;<init>"
        ),
        index = 0
    )
    public Supplier<String> onBuild(Supplier<String> label) {
        if (this.canpipe_withoutBarrier) {
            label = new WrappedStringSupplierWithExtraElement<>(label, new RenderPassDescriptorExtraOptions(true));
        }
        return label;
    }

}
