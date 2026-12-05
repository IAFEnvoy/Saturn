package com.iafenvoy.saturn.data.timeline;

import com.iafenvoy.saturn.data.storage.DataStorage;
import com.iafenvoy.saturn.util.formula.FormulaContext;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * A timeline driven by its owner on the server thread. The owner saves {@link #snapshot()}
 * with its definition and restores it against the same entries.
 */
public final class TimelineRunner {
    private final List<TimelineEntry> entries;
    private Snapshot state;
    private boolean ticking;

    public TimelineRunner(List<TimelineEntry> entries) {
        this(entries, new Snapshot(0, false, Optional.empty(), Status.RUNNING, -1L));
    }

    public TimelineRunner(List<TimelineEntry> entries, Snapshot state) {
        this.entries = List.copyOf(entries);
        if (this.entries.isEmpty() || state.cursor() > this.entries.size()
                || (state.status().mutable() && state.cursor() == this.entries.size()))
            throw new IllegalArgumentException("Timeline cursor does not belong to this definition");
        this.state = state.copy();
    }

    public Snapshot snapshot() {
        return this.state.copy();
    }

    /**
     * Advances at most one running entry and up to {@code budget} immediate entries per tick.
     * A bad entry returns FAILED. An exception from an extension marks the run failed and reaches its owner.
     */
    public Status tick(LivingEntity entity, FormulaContext formula, long gameTime, double scale, int budget) {
        if (budget < 1) throw new IllegalArgumentException("Timeline budget must be positive");
        if (this.ticking || entity.level().isClientSide() || this.state.status() != Status.RUNNING || this.state.lastTick() == gameTime)
            return this.state.status();
        this.ticking = true;
        try {
            for (int i = 0; i < budget; i++) {
                int cursor = this.state.cursor();
                TimelineEntry entry = this.entries.get(cursor);
                TimelineState value = new TimelineState(this.state.value().map(DataStorage::copy).orElse(null));
                TimelineJump jump = new TimelineJump();
                TimelineContext context = new TimelineContext(entity, formula, gameTime, scale, this.entries.size(), value, jump);
                if (!this.state.begun()) {
                    if (!entry.validate(context)) return this.finish(Status.FAILED, gameTime);
                    entry.begin(context);
                }
                if (this.state.status() != Status.RUNNING) return this.state.status();
                TimelineEntry.Outcome outcome = entry.consume(context);
                if (this.state.status() != Status.RUNNING) return this.state.status();
                switch (outcome) {
                    case RUNNING -> {
                        this.state = new Snapshot(cursor, true, value.get().map(DataStorage::copy), Status.RUNNING, gameTime);
                        return Status.RUNNING;
                    }
                    case FAILED -> {
                        return this.finish(Status.FAILED, gameTime);
                    }
                    case FINISHED -> {
                        int next = jump.requested() ? jump.target() : cursor + 1;
                        if (next == this.entries.size() && !jump.requested())
                            return this.finish(Status.COMPLETED, gameTime);
                        if (next < 0 || next >= this.entries.size()) return this.finish(Status.FAILED, gameTime);
                        this.state = new Snapshot(next, false, Optional.empty(), Status.RUNNING, gameTime);
                    }
                }
            }
            return Status.RUNNING;
        } catch (RuntimeException exception) {
            this.finish(Status.FAILED, gameTime);
            throw exception;
        } finally {
            this.ticking = false;
        }
    }

    public boolean pause() {
        if (this.ticking || this.state.status() != Status.RUNNING) return false;
        this.state = this.state.withStatus(Status.PAUSED);
        return true;
    }

    public boolean resume() {
        if (this.state.status() != Status.PAUSED) return false;
        this.state = this.state.withStatus(Status.RUNNING);
        return true;
    }

    public boolean cancel() {
        if (!this.state.status().mutable()) return false;
        this.finish(Status.CANCELLED, this.state.lastTick());
        return true;
    }

    private Status finish(Status status, long tick) {
        this.state = new Snapshot(this.state.cursor(), false, Optional.empty(), status, tick);
        return status;
    }

    public enum Status implements StringRepresentable {
        RUNNING, PAUSED, COMPLETED, FAILED, CANCELLED;

        public static final Codec<Status> CODEC = StringRepresentable.fromEnum(Status::values);

        boolean mutable() {
            return this == RUNNING || this == PAUSED;
        }

        @Override
        public @NotNull String getSerializedName() {
            return this.name().toLowerCase(Locale.ROOT);
        }
    }

    public record Snapshot(int cursor, boolean begun, Optional<DataStorage> value, Status status, long lastTick) {
        public static final Codec<Snapshot> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, Integer.MAX_VALUE).fieldOf("cursor").forGetter(Snapshot::cursor),
                Codec.BOOL.optionalFieldOf("begun", false).forGetter(Snapshot::begun),
                DataStorage.CODEC.optionalFieldOf("value").forGetter(Snapshot::value),
                Status.CODEC.fieldOf("status").forGetter(Snapshot::status),
                Codec.LONG.optionalFieldOf("last_tick", -1L).forGetter(Snapshot::lastTick)
        ).apply(i, Snapshot::new));

        private Snapshot withStatus(Status status) {
            return new Snapshot(this.cursor, this.begun, this.value, status, this.lastTick);
        }

        private Snapshot copy() {
            return new Snapshot(this.cursor, this.begun, this.value.map(DataStorage::copy), this.status, this.lastTick);
        }
    }
}
