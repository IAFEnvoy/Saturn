package com.iafenvoy.saturn.runtime.task;

import com.iafenvoy.saturn.data.timeline.TimelineRunner;
import com.iafenvoy.saturn.util.formula.FormulaContext;
import net.minecraft.world.entity.LivingEntity;

import java.util.function.Supplier;

/** Runs an existing timeline under the scheduler while leaving its snapshot with the caller. */
public record TimelineTask(TimelineRunner runner, LivingEntity entity, Supplier<FormulaContext> formula,
                           double scale, int budget) implements TaskExecution {
    @Override
    public boolean valid() {
        return this.entity.isAlive() && !this.entity.level().isClientSide();
    }

    @Override
    public Step tick(long gameTime) {
        return switch (this.runner.tick(this.entity, this.formula.get(), gameTime, this.scale, this.budget)) {
            case RUNNING -> Step.RUNNING;
            case COMPLETED -> Step.COMPLETE;
            case PAUSED, FAILED, CANCELLED -> Step.FAILED;
        };
    }

    @Override
    public void started(boolean resuming) {
        if (this.runner.snapshot().status() == TimelineRunner.Status.PAUSED) this.runner.resume();
    }

    @Override
    public void paused() {
        this.runner.pause();
    }

    @Override
    public void stopped(End reason) {
        if (reason != End.COMPLETE) this.runner.cancel();
    }
}
