package com.iafenvoy.saturn.runtime.resource;

import com.iafenvoy.saturn.attachment.ResourceHolderAttachment;
import com.iafenvoy.saturn.attachment.ResourceHolderAttachment.Audit;
import com.iafenvoy.saturn.data.resource.Resource;
import com.iafenvoy.saturn.registry.SaturnDatapackRegistries;
import com.iafenvoy.saturn.registry.SaturnResourceKeys;
import com.iafenvoy.saturn.util.formula.FormulaContext;
import com.iafenvoy.saturn.util.formula.FormulaContexts;
import com.iafenvoy.saturn.util.formula.NumberProvider;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * Applies resource definition bounds consistently for initialization, changes and passive regeneration.
 */
public final class ResourceService {
    private ResourceService() {
    }

    public static Result initialize(ResourceHolderAttachment holder, Holder<Resource> resource, FormulaContext context) {
        if (holder.contains(resource)) return Result.unchanged(holder.get(resource));
        Bounds bounds = bounds(resource.value(), context.withResource(resource));
        if (bounds == null) return Result.invalid();
        double value = initialValue(resource, context, bounds);
        return Double.isFinite(value) ? write(holder, resource, value, bounds, -1L, "initialize") : Result.invalid();
    }

    public static Result initialize(ResourceHolderAttachment holder, ResourceLocation id, FormulaContext context) {
        return resource(context.registries(), id)
                .map(resource -> initialize(holder, resource, context)).orElse(Result.invalid());
    }

    public static Result change(ResourceHolderAttachment holder, Holder<Resource> resource, double amount, FormulaContext context) {
        return mutate(holder, resource, amount, context, true);
    }

    public static Result set(ResourceHolderAttachment holder, Holder<Resource> resource, double value, FormulaContext context) {
        return mutate(holder, resource, value, context, false);
    }

    private static Result mutate(ResourceHolderAttachment holder, Holder<Resource> resource, double amount, FormulaContext context, boolean add) {
        if (!Double.isFinite(amount)) return Result.invalid();
        Bounds bounds = bounds(resource.value(), context.withResource(resource));
        if (bounds == null) return Result.invalid();
        boolean existing = holder.contains(resource);
        double previous = existing ? holder.get(resource) : add ? initialValue(resource, context, bounds) : 0.0D;
        if (add && !Double.isFinite(previous)) return Result.invalid();
        double value = clamp(add ? previous + amount : amount, bounds);
        long tick = !existing && add && amount == 0.0D ? -1L : context.gameTime();
        Result written = write(holder, resource, value, bounds, tick, add ? "resource_change" : "resource_set");
        return existing || !add ? written : new Result(true, written.changed(), value, value - previous);
    }

    /**
     * Moves at most the requested amount between resolved bounds. Both endpoints are checked before either write.
     */
    public static Result transfer(ResourceHolderAttachment from, ResourceHolderAttachment to, Holder<Resource> resource,
                                  double requested, FormulaContext source, FormulaContext target) {
        if (!Double.isFinite(requested) || requested < 0.0D) return Result.invalid();
        if (from == to || requested == 0.0D || !from.contains(resource)) return Result.unchanged(to.get(resource));
        Bounds sourceBounds = bounds(resource.value(), source.withResource(resource));
        Bounds targetBounds = bounds(resource.value(), target.withResource(resource));
        if (sourceBounds == null || targetBounds == null) return Result.invalid();
        double sourceBefore = from.get(resource);
        double targetBefore = to.contains(resource) ? to.get(resource) : initialValue(resource, target, targetBounds);
        if (!Double.isFinite(targetBefore) || sourceBefore > sourceBounds.max() || targetBefore < targetBounds.min())
            return Result.invalid();
        double amount = Math.min(requested, Math.min(sourceBefore - sourceBounds.min(), targetBounds.max() - targetBefore));
        if (amount <= 0.0D) return Result.unchanged(targetBefore);
        double sourceAfter = Math.max(sourceBounds.min(), sourceBefore - amount);
        double targetAfter = Math.min(targetBounds.max(), targetBefore + (sourceBefore - sourceAfter));
        if (sourceAfter >= sourceBefore || targetAfter <= targetBefore) return Result.unchanged(targetBefore);
        write(from, resource, sourceAfter, sourceBounds, source.gameTime(), "transfer");
        Result result = write(to, resource, targetAfter, targetBounds, target.gameTime(), "transfer");
        return new Result(true, result.changed(), targetAfter, targetAfter - targetBefore);
    }

    static Result write(ResourceHolderAttachment holder, Holder<Resource> resource, double value, Bounds bounds,
                        long gameTime, String source) {
        Audit previous = holder.audit(resource);
        double before = holder.get(resource);
        boolean existing = holder.contains(resource);
        boolean valueChanged = !existing || Double.compare(value, before) != 0;
        if (!valueChanged && previous.minSnapshot() == bounds.min() && previous.maxSnapshot() == bounds.max())
            return Result.unchanged(value);
        long changedAt = valueChanged && gameTime >= 0L ? gameTime : previous.lastChangedTick();
        holder.set(resource, value, bounds.min(), bounds.max(), changedAt, source);
        return new Result(true, true, value, value - before);
    }

    private static double initialValue(Holder<Resource> resource, FormulaContext context, Bounds bounds) {
        double value = resource.value().defaultValue().evaluate(context.withResource(resource));
        return Double.isFinite(value) ? clamp(value, bounds) : Double.NaN;
    }

    public static Result change(ResourceHolderAttachment holder, ResourceLocation id, double amount, FormulaContext context) {
        return resource(context.registries(), id)
                .map(resource -> change(holder, resource, amount, context)).orElse(Result.invalid());
    }

    // An id is resolved through the same access the formula reads, never through a running server: a context
    // built off a client has no server to reach for, and one that carries none resolves nothing.
    private static Optional<Holder<Resource>> resource(@Nullable Provider access, ResourceLocation id) {
        return access == null ? Optional.empty() : SaturnDatapackRegistries.holder(access, SaturnResourceKeys.RESOURCE, id);
    }

    public static Result regenerate(ResourceHolderAttachment holder, Holder<Resource> resource, NumberProvider regen,
                                    long elapsedTicks, FormulaContext context) {
        if (elapsedTicks < 0L) throw new IllegalArgumentException("Elapsed ticks cannot be negative");
        double amount = regen.evaluate(context);
        if (!Double.isFinite(amount)) return Result.invalid();
        return change(holder, resource, amount * elapsedTicks, context);
    }

    public static FormulaContext formulaContext(LivingEntity entity, Holder<Resource> resource, FormulaContext base) {
        return FormulaContexts.forEntity(entity, base).withResource(resource);
    }

    public static FormulaContext formulaContext(LivingEntity entity, ResourceLocation resource, FormulaContext base) {
        return resource(entity.level().registryAccess(), resource)
                .map(value -> formulaContext(entity, value, base)).orElse(base);
    }

    public static Optional<Bounds> resolveBounds(Resource definition, FormulaContext context) {
        double min = definition.min().evaluate(context);
        double max = definition.max().evaluate(context);
        return Double.isFinite(min) && Double.isFinite(max) && min <= max ? Optional.of(new Bounds(min, max)) : Optional.empty();
    }

    private static Bounds bounds(Resource definition, FormulaContext context) {
        return resolveBounds(definition, context).orElse(null);
    }

    /**
     * Brings a value already on the attachment back onto the bounds the pack defines now. The stored bounds travel
     * with every write, so a datapack whose cap changed since the last write leaves a stale one behind; that is
     * refreshed here. A value that was written while the cap was zero could never have had headroom and is seeded
     * from the default again - every other value is only clamped into the new bounds, never refilled.
     */
    public static Result rebind(ResourceHolderAttachment holder, Holder<Resource> resource, FormulaContext context) {
        if (!holder.contains(resource)) return Result.invalid();
        Resource definition = resource.value();
        Bounds bounds = bounds(definition, context.withResource(resource));
        if (bounds == null) return Result.invalid();
        Audit previous = holder.audit(resource);
        double current = holder.get(resource);
        double value = clamp(current, bounds);
        if (previous.maxSnapshot() <= 0.0D && bounds.max() > 0.0D) {
            double seeded = initialValue(resource, context, bounds);
            if (Double.isFinite(seeded)) value = clamp(seeded, bounds);
        }
        return write(holder, resource, value, bounds, context.gameTime(), "rebind");
    }

    private static double clamp(double value, Bounds bounds) {
        return Math.clamp(value, bounds.min(), bounds.max());
    }

    public record Bounds(double min, double max) {
    }

    public record Result(boolean valid, boolean changed, double value, double applied) {
        public Result(boolean valid, boolean changed, double value) {
            this(valid, changed, value, 0.0D);
        }

        private static Result invalid() {
            return new Result(false, false, Double.NaN);
        }

        private static Result unchanged(double value) {
            return new Result(true, false, value);
        }
    }
}
