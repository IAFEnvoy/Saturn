package com.iafenvoy.saturn.runtime.task;

import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;

/** Selects at most one execution per channel per game tick. The owner controls ticking and disposal. */
public final class TaskScheduler {
    private static final Logger LOGGER = LogUtils.getLogger();

    private final List<Job> jobs = new ArrayList<>();
    private final Object2LongOpenHashMap<ResourceLocation> cooldowns = new Object2LongOpenHashMap<>();
    private final Set<ResourceLocation> tickedChannels = new HashSet<>();
    private long lastTick = Long.MIN_VALUE;
    private boolean ticking;

    public boolean submit(Task task, TaskExecution execution, long gameTime) {
        Objects.requireNonNull(execution);
        if (this.cooldownEnd(task.id(), gameTime) > gameTime || this.contains(task.id())) return false;
        this.jobs.add(new Job(task, execution, gameTime));
        if (task.cooldownTicks() > 0) this.cooldowns.put(task.id(), gameTime + task.cooldownTicks());
        return true;
    }

    public long cooldownEnd(ResourceLocation id, long gameTime) {
        return Math.max(gameTime, this.cooldowns.getOrDefault(id, gameTime));
    }

    public boolean contains(ResourceLocation id) {
        return this.jobs.stream().anyMatch(job -> job.task.id().equals(id));
    }

    public boolean hasWork() {
        return !this.jobs.isEmpty();
    }

    public Optional<ResourceLocation> running(ResourceLocation channel) {
        return Optional.ofNullable(this.runningJob(channel)).map(job -> job.task.id());
    }

    public void tick(long gameTime) {
        this.advance(gameTime, null);
    }

    /** A host such as a GoalSelector can tick just the channel it currently controls. */
    public void tick(ResourceLocation channel, long gameTime) {
        this.advance(gameTime, Objects.requireNonNull(channel));
    }

    private void advance(long gameTime, @Nullable ResourceLocation channel) {
        if (this.ticking) return;
        this.ticking = true;
        try {
            if (this.lastTick != gameTime) {
                this.lastTick = gameTime;
                this.tickedChannels.clear();
                this.cooldowns.values().removeIf((long deadline) -> deadline <= gameTime);
                for (Job job : List.copyOf(this.jobs)) {
                    if (!this.jobs.contains(job)) continue;
                    if (job.task.timeoutTicks() > 0 && gameTime - job.submitted >= job.task.timeoutTicks())
                        this.finish(job, TaskExecution.End.TIMED_OUT);
                    else if (!this.test(job, job.execution::valid))
                        this.finish(job, TaskExecution.End.INVALID);
                }
            }
            List<ResourceLocation> channels = channel == null
                    ? this.jobs.stream().map(job -> job.task.channel()).distinct().toList() : List.of(channel);
            for (ResourceLocation next : channels)
                if (this.tickedChannels.add(next)) this.tickChannel(next, gameTime);
        } finally {
            this.ticking = false;
        }
    }

    private void tickChannel(ResourceLocation channel, long gameTime) {
        for (Job job : List.copyOf(this.jobs)) {
            if (job.task.channel().equals(channel) && this.jobs.contains(job))
                job.ready = this.test(job, job.execution::ready);
        }
        Job running = this.runningJob(channel);
        Job best = null;
        for (Job job : this.jobs) {
            if (job.ready && job.task.channel().equals(channel)
                    && (best == null || job.task.priority() < best.task.priority())) best = job;
        }
        if (running != null && this.jobs.contains(running)) {
            if (!running.ready) {
                this.pause(running);
            } else if (best == null || running.task.priority() <= best.task.priority()
                    || !running.task.interruptible() || !this.test(running, running.execution::interruptible)) {
                if (this.jobs.contains(running)) best = running;
            } else {
                this.pause(running);
            }
        }
        if (best == null || !this.jobs.contains(best)) return;
        try {
            if (!best.running) {
                boolean resuming = best.started;
                best.running = true;
                best.started = true;
                best.execution.started(resuming);
            }
            if (!this.jobs.contains(best)) return;
            switch (best.execution.tick(gameTime)) {
                case RUNNING -> { }
                case COMPLETE -> this.finish(best, TaskExecution.End.COMPLETE);
                case FAILED -> this.finish(best, TaskExecution.End.FAILED);
            }
        } catch (RuntimeException exception) {
            this.fail(best, exception);
        }
    }

    /** Releases a channel when its host loses control. */
    public void pause(ResourceLocation channel) {
        Job job = this.runningJob(channel);
        if (job != null) this.pause(job);
    }

    private void pause(Job job) {
        if (!job.task.resume()) {
            this.finish(job, TaskExecution.End.INTERRUPTED);
            return;
        }
        job.running = false;
        try {
            job.execution.paused();
        } catch (RuntimeException exception) {
            this.fail(job, exception);
        }
    }

    public boolean cancel(ResourceLocation id) {
        Job job = this.jobs.stream().filter(candidate -> candidate.task.id().equals(id)).findFirst().orElse(null);
        if (job == null) return false;
        this.finish(job, TaskExecution.End.CANCELLED);
        return true;
    }

    public void cancelAll() {
        for (Job job : List.copyOf(this.jobs)) this.finish(job, TaskExecution.End.CANCELLED);
    }

    private @Nullable Job runningJob(ResourceLocation channel) {
        return this.jobs.stream().filter(job -> job.running && job.task.channel().equals(channel)).findFirst().orElse(null);
    }

    private boolean test(Job job, BooleanSupplier check) {
        try {
            return check.getAsBoolean();
        } catch (RuntimeException exception) {
            this.fail(job, exception);
            return false;
        }
    }

    private void fail(Job job, RuntimeException exception) {
        LOGGER.warn("Scheduled task {} failed", job.task.id(), exception);
        this.finish(job, TaskExecution.End.FAILED);
    }

    private void finish(Job job, TaskExecution.End reason) {
        if (!this.jobs.remove(job)) return;
        try {
            job.execution.stopped(reason);
        } catch (RuntimeException exception) {
            LOGGER.warn("Failed to stop scheduled task {}", job.task.id(), exception);
        }
    }

    /** Smaller priority values win. Timeout includes queue and pause time. Cooldown starts at submission. */
    public record Task(ResourceLocation id, ResourceLocation channel, int priority, boolean interruptible, boolean resume,
                       int timeoutTicks, int cooldownTicks) {
        public Task {
            Objects.requireNonNull(id);
            Objects.requireNonNull(channel);
            if (timeoutTicks < 0 || cooldownTicks < 0) throw new IllegalArgumentException("Negative task duration");
        }
    }

    private static final class Job {
        private final Task task;
        private final TaskExecution execution;
        private final long submitted;
        private boolean started;
        private boolean running;
        private boolean ready;

        private Job(Task task, TaskExecution execution, long submitted) {
            this.task = task;
            this.execution = execution;
            this.submitted = submitted;
        }
    }
}
