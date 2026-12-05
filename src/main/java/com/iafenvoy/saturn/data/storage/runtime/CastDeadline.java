package com.iafenvoy.saturn.data.storage.runtime;

import com.iafenvoy.saturn.data.storage.DataStorage;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.Optional;

/**
 * The tick the current cast of a host finishes at; the tick the value was written is when that cast started, which
 * is what a cast bar draws against. The {@code NO_CAST} sentinel is what "nothing pending" reads as, so a cleared
 * deadline is stored state rather than a missing entry.
 */
public final class CastDeadline extends DataStorage {
    public static final double NO_CAST = Double.MAX_VALUE;
    public static final MapCodec<CastDeadline> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.DOUBLE.fieldOf("ends_at").forGetter(CastDeadline::endsAt),
            Codec.LONG.optionalFieldOf("started_at", -1L).forGetter(CastDeadline::startedAt),
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("variables", Map.of()).forGetter(CastDeadline::variables),
            EntityReference.<Entity>codec().optionalFieldOf("target").forGetter(CastDeadline::target),
            Identifier.CODEC.optionalFieldOf("dimension").forGetter(CastDeadline::dimension),
            Vec3.CODEC.optionalFieldOf("origin").forGetter(CastDeadline::origin)
    ).apply(i, CastDeadline::new));
    private double endsAt;
    private long startedAt;
    private Map<String, Double> variables;
    private Optional<EntityReference<Entity>> target;
    private Optional<Identifier> dimension;
    private Optional<Vec3> origin;

    public CastDeadline(double endsAt) {
        this(endsAt, -1L, Map.of(), Optional.empty(), Optional.empty(), Optional.empty());
    }

    private CastDeadline(double endsAt, long startedAt, Map<String, Double> variables, Optional<EntityReference<Entity>> target,
                         Optional<Identifier> dimension, Optional<Vec3> origin) {
        this.endsAt = endsAt;
        this.startedAt = startedAt;
        this.variables = Map.copyOf(variables);
        this.target = target;
        this.dimension = dimension;
        this.origin = origin;
    }

    @Override
    public MapCodec<CastDeadline> codec() {
        return CODEC;
    }

    @Override
    public CastDeadline copy() {
        return new CastDeadline(this.endsAt, this.startedAt, this.variables, this.target, this.dimension, this.origin);
    }

    public double endsAt() {
        return this.endsAt;
    }

    public boolean pending() {
        return this.endsAt < NO_CAST;
    }

    // A deadline that is neither the "no cast" sentinel nor still in the future.
    public boolean due(long gameTime) {
        return this.endsAt <= gameTime;
    }

    public void start(double endsAt) {
        this.endsAt = endsAt;
        this.markDirty();
    }

    public void clear() {
        this.endsAt = NO_CAST;
        this.startedAt = -1L;
        this.variables = Map.of();
        this.target = Optional.empty();
        this.dimension = Optional.empty();
        this.origin = Optional.empty();
        this.markDirty();
    }

    public void start(long endsAt, long startedAt, Map<String, Double> variables, Optional<EntityReference<Entity>> target,
                      Identifier dimension, Optional<Vec3> origin) {
        this.startedAt = startedAt;
        this.variables = Map.copyOf(variables);
        this.target = target;
        this.dimension = Optional.of(dimension);
        this.origin = origin;
        this.start(endsAt);
    }

    public long startedAt() {
        return this.startedAt;
    }

    public Map<String, Double> variables() {
        return this.variables;
    }

    public Optional<EntityReference<Entity>> target() {
        return this.target;
    }

    public Optional<Identifier> dimension() {
        return this.dimension;
    }

    public Optional<Vec3> origin() {
        return this.origin;
    }
}
