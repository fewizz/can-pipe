package fewizz.canpipe.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import fewizz.canpipe.pipeline.Pipelines;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.CardinalLighting;

@Mixin(ClientLevel.class)
public class ClientLevelMixin {

    // Called from many places
    // Forgive me, but I'll patch it right here
    @ModifyReturnValue(
        method = "cardinalLighting",
        at = @At("RETURN")
    )
    CardinalLighting cardinalLighting(CardinalLighting cardinalLighting) {
        if (Pipelines.getCurrent() != null) {
            cardinalLighting = new CardinalLighting(1.0F, 1.0F, 1.0F, 1.0F, 1.0F, 1.0F);
        }
        return cardinalLighting;
    }

}
