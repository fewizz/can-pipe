package fewizz.canpipe.mixin;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import fewizz.canpipe.mixininterface.LevelRenderStateExtended;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.state.level.ParticlesRenderState;

@Mixin(LevelRenderState.class)
public class LevelRenderStateMixin implements LevelRenderStateExtended {

    @Unique private float canpipe_eyeBlockLight = 0.0F;
    @Unique private float canpipe_eyeSkyLight = 0.0F;
    @Unique private float canpipe_smoothedEyeBlockLight = 0.0F;
    @Unique private float canpipe_smoothedEyeSkyLight = 0.0F;
    @Unique private float canpipe_smoothedRainGradient = 0.0F;
    @Unique private float canpipe_smoothedThunderGradient = 0.0F;

    @Unique private List<EntityRenderState>[] canpipe_entityRenderStates;
    @Unique private List<BlockEntityRenderState>[] canpipe_blockEntityRenderStates;
    @Unique private ParticlesRenderState[] canpipe_particlesRenderStates;

    @SuppressWarnings("unchecked")
    @Inject(method = "<init>", at = @At("RETURN"))
    void onInit(CallbackInfo ci) {
        this.canpipe_entityRenderStates =
            Stream.generate(() -> new ArrayList<EntityRenderState>())
            .limit(4).toArray(List[]::new);
        
        this.canpipe_blockEntityRenderStates =
            Stream.generate(() -> new ArrayList<BlockEntityRenderState>())
            .limit(4).toArray(List[]::new);

        this.canpipe_particlesRenderStates = 
            Stream.generate(() -> new ParticlesRenderState())
            .limit(4).toArray(ParticlesRenderState[]::new);
    }

    @Override public float canpipe_getEyeBlockLight() { return this.canpipe_eyeBlockLight; }
    @Override public float canpipe_getEyeSkyLight() { return this.canpipe_eyeSkyLight; }
    @Override public float canpipe_getSmoothedEyeBlockLight() { return this.canpipe_smoothedEyeBlockLight; }
    @Override public float canpipe_getSmoothedEyeSkyLight() { return this.canpipe_smoothedEyeSkyLight; }
    @Override public float canpipe_getSmoothedRainGradient() { return this.canpipe_smoothedRainGradient; }
    @Override public float canpipe_getSmoothedThunderGradient() { return this.canpipe_smoothedThunderGradient; }

    @Override public void canpipe_setEyeBlockLight(float value) { this.canpipe_eyeBlockLight = value; }
    @Override public void canpipe_setEyeSkyLight(float value) { this.canpipe_eyeSkyLight = value; }
    @Override public void canpipe_setSmoothedEyeBlockLight(float value) { this.canpipe_smoothedEyeBlockLight = value; }
    @Override public void canpipe_setSmoothedEyeSkyLight(float value) { this.canpipe_smoothedEyeSkyLight = value; }
    @Override public void canpipe_setSmoothedRainGradient(float value) { this.canpipe_smoothedRainGradient = value; }
    @Override public void canpipe_setSmoothedThunderGradient(float value) { this.canpipe_smoothedThunderGradient = value; }

    @Override public List<EntityRenderState>[] canpipe_getEntityRenderStates() { return this.canpipe_entityRenderStates; }
    @Override public List<BlockEntityRenderState>[] canpipe_getBlockEntityRenderStates() { return this.canpipe_blockEntityRenderStates; }
    @Override public ParticlesRenderState[] canpipe_getParticlesRenderStates() { return this.canpipe_particlesRenderStates; }

    @Inject(method = "reset", at = @At("RETURN"))
    void onReset(CallbackInfo ci) {
        for (List<EntityRenderState> canpipe_cascadeEntityRenderStates : this.canpipe_entityRenderStates) {
            canpipe_cascadeEntityRenderStates.clear();
        }
        for (List<BlockEntityRenderState> canpipe_cascadeBlockEntityRenderStates : this.canpipe_blockEntityRenderStates) {
            canpipe_cascadeBlockEntityRenderStates.clear();
        }
    }

}
