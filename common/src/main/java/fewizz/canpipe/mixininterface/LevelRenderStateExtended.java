package fewizz.canpipe.mixininterface;

import java.util.List;

import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.ParticlesRenderState;

public interface LevelRenderStateExtended {

    float canpipe_getEyeBlockLight();
    float canpipe_getEyeSkyLight();
    float canpipe_getSmoothedEyeBlockLight();
    float canpipe_getSmoothedEyeSkyLight();
    float canpipe_getSmoothedRainGradient();
    float canpipe_getSmoothedThunderGradient();

    void canpipe_setEyeBlockLight(float value);
    void canpipe_setEyeSkyLight(float value);
    void canpipe_setSmoothedEyeBlockLight(float value);
    void canpipe_setSmoothedEyeSkyLight(float value);
    void canpipe_setSmoothedRainGradient(float value);
    void canpipe_setSmoothedThunderGradient(float value);

    List<EntityRenderState>[] canpipe_getEntityRenderStates();
    List<BlockEntityRenderState>[] canpipe_getBlockEntityRenderStates();
    ParticlesRenderState[] canpipe_getParticlesRenderStates();

}
