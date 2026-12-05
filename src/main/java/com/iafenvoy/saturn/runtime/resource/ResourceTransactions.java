package com.iafenvoy.saturn.runtime.resource;

import com.iafenvoy.saturn.attachment.ResourceHolderAttachment;
import com.iafenvoy.saturn.attachment.ResourceHolderAttachment.Audit;
import com.iafenvoy.saturn.data.resource.Resource;
import com.iafenvoy.saturn.registry.SaturnDatapackRegistries;
import com.iafenvoy.saturn.registry.SaturnResourceKeys;
import com.iafenvoy.saturn.runtime.resource.ResourceService.Bounds;
import com.iafenvoy.saturn.runtime.resulting.Failures;
import com.iafenvoy.saturn.runtime.resulting.Result;
import com.iafenvoy.saturn.util.HolderHelper;
import com.iafenvoy.saturn.util.formula.FormulaContext;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Map.Entry;

/**
 * Performs all-or-nothing resource accounting for amounts a caller has already loaded. Reading a costs array is
 * {@code CostPayment}'s job; this is only the write, and it validates every entry before touching any. Amounts are
 * keyed by the resource itself, so nothing here has to resolve an id: the one place a data pack's id form is read is
 * {@link Evaluation#of(Provider, Map)}.
 */
public final class ResourceTransactions {
    private ResourceTransactions() {
    }

    public static Result<Map<ResourceLocation, Double>> tryConsume(ResourceHolderAttachment holder, Evaluation evaluation) {
        return tryConsume(null, holder, evaluation);
    }

    public static Result<Map<ResourceLocation, Double>> tryConsume(@Nullable LivingEntity entity, ResourceHolderAttachment holder,
                                                                   Evaluation evaluation) {
        return tryConsume(holder, evaluation, entity == null ? null : FormulaContext.of(entity), false);
    }

    public static Result<Map<ResourceLocation, Double>> tryConsume(ResourceHolderAttachment holder, Evaluation evaluation,
                                                                   @Nullable FormulaContext context, boolean simulate) {
        Map<Holder<Resource>, Deduction> prepared = new LinkedHashMap<>();
        for (Entry<Holder<Resource>, Double> entry : evaluation.amounts.entrySet()) {
            Holder<Resource> resource = entry.getKey();
            double amount = entry.getValue();
            if (!holder.contains(resource) || !Double.isFinite(amount) || amount <= 0.0D) return rejected(resource);
            Bounds bounds = bounds(holder, resource, context);
            double current = holder.get(resource);
            double next = current - amount;
            if (bounds == null || !Double.isFinite(next) || next >= current || next > bounds.max())
                return rejected(resource);
            if (next < bounds.min()) {
                double available = current - bounds.min();
                if (available <= 0.0D || amount > Math.nextUp(available)) return rejected(resource);
                next = bounds.min();
            }
            prepared.put(resource, new Deduction(next, current - next, bounds));
        }
        long time = context == null ? -1L : context.gameTime();
        Map<Holder<Resource>, Double> taken = new LinkedHashMap<>();
        prepared.forEach((resource, debit) -> {
            if (!simulate) ResourceService.write(holder, resource, debit.value(), debit.bounds(), time, "cost");
            taken.put(resource, debit.amount());
        });
        return committed(taken);
    }

    @Nullable
    private static Bounds bounds(ResourceHolderAttachment holder, Holder<Resource> resource, @Nullable FormulaContext context) {
        Audit audit = holder.audit(resource);
        if (context == null && !"initial".equals(audit.source()))
            return new Bounds(audit.minSnapshot(), audit.maxSnapshot());
        FormulaContext formula = context == null ? FormulaContext.EMPTY : context;
        return ResourceService.resolveBounds(resource.value(), formula.withResource(resource)).orElse(null);
    }

    private record Deduction(double value, double amount, Bounds bounds) {
    }

    public record Evaluation(Map<Holder<Resource>, Double> amounts) {
        public Evaluation {
            amounts = new LinkedHashMap<>(amounts);
        }

        // Wraps amounts already resolved by the caller, so a system adjusting a cost does not re-evaluate the
        // providers against a context other than the one they were written for.
        public static Evaluation of(Map<Holder<Resource>, Double> amounts) {
            return new Evaluation(amounts);
        }

        // The id-keyed shape a definition writes, resolved once here: an id the access does not provide is dropped,
        // which is the same answer an unresolved id gets everywhere else.
        public static Evaluation of(Provider access, Map<ResourceLocation, Double> amounts) {
            Map<Holder<Resource>, Double> resolved = new LinkedHashMap<>();
            amounts.forEach((id, amount) -> SaturnDatapackRegistries.holder(access, SaturnResourceKeys.RESOURCE, id)
                    .ifPresent(resource -> resolved.merge(resource, amount, Double::sum)));
            return new Evaluation(resolved);
        }
    }

    // What left a store, reported by id: this is the table a caller names back to a player.
    private static Result<Map<ResourceLocation, Double>> committed(Map<Holder<Resource>, Double> amounts) {
        Map<ResourceLocation, Double> reported = new LinkedHashMap<>();
        amounts.forEach((resource, amount) -> reported.merge(HolderHelper.id(resource), amount, Double::sum));
        return Result.success(reported);
    }

    private static Result<Map<ResourceLocation, Double>> rejected(Holder<Resource> resource) {
        return Result.failure(Failures.UNKNOWN, HolderHelper.id(resource));
    }
}
