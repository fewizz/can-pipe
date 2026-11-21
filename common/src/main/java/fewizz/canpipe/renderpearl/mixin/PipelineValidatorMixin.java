package fewizz.canpipe.renderpearl.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.renderpearl.api.pipeline.SpvModule;
import com.mojang.renderpearl.frontend.shaders.PipelineValidator;

@Mixin(PipelineValidator.class)
public class PipelineValidatorMixin {

    @ModifyExpressionValue(
        method = "validatePipelineCreateInfo",
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/renderpearl/api/pipeline/SpvModule$Reflection;descriptors()Ljava/util/List;"
        )
    )
    private static List<SpvModule.Reflection.Descriptor> handleUndefinedUniforms(
        List<SpvModule.Reflection.Descriptor> result
    ) {
        return result.stream().filter(d -> d.binding() != -1).toList();
    }

}
