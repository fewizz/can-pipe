package fewizz.canpipe.pipeline;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.mojang.renderpearl.api.commands.CommandEncoder;

import fewizz.canpipe.renderpearl.CommandEncoderExtended;

public class StagedPasses implements AutoCloseable {

    final List<List<Pass>> stages;

    private StagedPasses(List<List<Pass>> stages) {
        this.stages = stages;
    }

    public void apply(CommandEncoder commandEncoder) {
        for (var stage: this.stages) {
            for (var pass : stage) {
                pass.apply(commandEncoder);
            }
            ((CommandEncoderExtended) commandEncoder).canpipe_memoryBarrier();
        }
    }

    @Override
    public void close() {
        for (var stage: this.stages) {
            for (var pass : stage) {
                pass.close();
            }
        }
    }

    public static class Builder implements AutoCloseable {
        final List<List<Pass>> stages = new ArrayList<>();

        public void addPass(Pass pass) {
            boolean found = false;
            int prevStageIdx = stages.size() - 1;

            for (; prevStageIdx >= 0; --prevStageIdx) {
                List<Pass> prevPasses = stages.get(prevStageIdx);

                for (Pass prevPass : prevPasses) {
                    for (var prevColorAttachment : prevPass.framebuffer.colorAttachments) {
                        if (pass.inputs().contains(prevColorAttachment.texture())) {
                            found = true;
                            break;
                        }
                    }
                    if (found) { break; }

                    if (prevPass.framebuffer.depthAttachment != null && pass.inputs().contains(prevPass.framebuffer.depthAttachment.texture())) {
                        found = true;
                        break;
                    }

                    // other way around
                    for (var colorAttachment : pass.framebuffer.colorAttachments) {
                        if (prevPass.inputs().contains(colorAttachment.texture())) {
                            found = true;
                            break;
                        }
                    }
                    if (found) { break; }

                    if (pass.framebuffer.depthAttachment != null && prevPass.inputs().contains(pass.framebuffer.depthAttachment.texture())) {
                        found = true;
                        break;
                    }

                    // just framebuffers
                    for (var prevColorAttachment : prevPass.framebuffer.colorAttachments) {
                        if (pass.framebuffer.colorAttachments.stream().anyMatch(colorAttachment -> colorAttachment.texture() == prevColorAttachment.texture())) {
                            found = true;
                            break;
                        }
                    }
                    if (found) { break; }

                    if (
                        pass.framebuffer.depthAttachment != null &&
                        prevPass.framebuffer.depthAttachment != null &&
                        pass.framebuffer.depthAttachment.texture() == prevPass.framebuffer.depthAttachment.texture()
                    ) {
                        found = true;
                        break;
                    }
                }

                if (found) { break; }
            }

            int currentStageIdx = prevStageIdx+1;
            List<Pass> stage;

            if (currentStageIdx >= 0 && currentStageIdx < stages.size()) {
                stage = stages.get(currentStageIdx);
            }
            else {
                stage = new ArrayList<>();
                stages.add(stage);
            }

            stage.add(pass);
        }

        public StagedPasses build() {
            var stages = this.stages.stream().map(passes -> Collections.unmodifiableList(passes)).toList();
            this.stages.clear();
            return new StagedPasses(stages);
        }

        @Override
        public void close() {
            this.stages.forEach(passes -> passes.forEach(Pass::close));
        }
    }

}
