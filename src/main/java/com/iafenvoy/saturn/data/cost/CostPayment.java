package com.iafenvoy.saturn.data.cost;

import com.iafenvoy.saturn.attachment.ResourceHolderAttachment;
import com.iafenvoy.saturn.data.cost.builtin.ResourceChannel;
import com.iafenvoy.saturn.data.cost.builtin.ResourceChannel.ResourceTransaction;
import com.iafenvoy.saturn.data.cost.context.CostContext;
import com.iafenvoy.saturn.data.resource.Resource;
import com.iafenvoy.saturn.profiling.LoggerDispatcher;
import com.iafenvoy.saturn.profiling.ProfilerScope;
import com.iafenvoy.saturn.profiling.ServerProfiling;
import com.iafenvoy.saturn.registry.SaturnDatapackRegistries;
import com.iafenvoy.saturn.registry.SaturnProfilerSources;
import com.iafenvoy.saturn.registry.SaturnResourceKeys;
import com.iafenvoy.saturn.runtime.resulting.Failure;
import com.iafenvoy.saturn.runtime.resulting.Failures;
import com.iafenvoy.saturn.runtime.resulting.Result;
import com.iafenvoy.saturn.runtime.resulting.failures.CostFailure;
import com.iafenvoy.saturn.util.HolderHelper;
import com.mojang.logging.LogUtils;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.*;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/**
 * Checks every bound fee, then attempts every real charge in entry order. Duplicate targets are diagnostic only;
 * real failures warn and continue, with known debits retained and the final answer cached against repeat charges.
 */
public final class CostPayment {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final LoggerDispatcher DUPLICATE_TARGET = LoggerDispatcher.of(LOGGER);
    private final CostContext context;
    private final List<Entry> entries = new ArrayList<>();
    private @Nullable Failure failure;
    private @Nullable ResourceLocation failedResource;
    private boolean closed;
    private boolean paying;
    private boolean uncertain;
    private boolean settledExactly;
    private @Nullable Result<Settlement> settled;
    private @Nullable Result<List<Debit>> taken;

    private CostPayment(CostContext context) {
        this.context = context;
    }

    /**
     * An empty bill for this context. Pricing is what fills it; nothing is bound before that.
     */
    public static CostPayment of(CostContext context) {
        return new CostPayment(context);
    }

    /**
     * One array, priced, checked and paid in one call: nothing is taken unless every entry could be priced and every
     * store could pay.
     */
    public static Result<List<Debit>> pay(List<Cost> costs, CostContext context) {
        return settle(costs, context).mapData(Settlement::debits);
    }

    /**
     * Pays the bill and reports known debits and any failures during the real pass.
     */
    public static Result<Settlement> settle(List<Cost> costs, CostContext context) {
        try (ProfilerScope scope = ServerProfiling.scope(SaturnProfilerSources.COST)) {
            CostPayment payment = of(context);
            Optional<Failure> refusal = payment.price(costs);
            return refusal.<Result<Settlement>>map(Result::failure).orElseGet(payment::settle);
        }
    }

    /**
     * Prices and binds every entry, in this bill's own context. Nothing is checked or written: this is what a caller
     * that only wants the price of an array, or that is about to edit it, asks for. A fee that cannot be priced
     * refuses here, and a payment that was priced in part pays nothing at all.
     */
    public Optional<Failure> price(List<Cost> costs) {
        try (ProfilerScope scope = ServerProfiling.scope(SaturnProfilerSources.COST)) {
            return this.price(costs, this.context);
        }
    }

    /**
     * Prices entries that belong to another context into this same bill: one payment can charge a body out of an
     * account and a ground out of a world pool without becoming two payments.
     */
    public Optional<Failure> price(List<Cost> costs, CostContext context) {
        try (ProfilerScope scope = ServerProfiling.scope(SaturnProfilerSources.COST)) {
            if (this.closed) return Optional.of(CostFailure.BILL_CLOSED);
            for (Cost cost : costs) {
                Result<Cost.Transaction> prepared = cost.prepare(context);
                if (prepared instanceof Result.FailureResult<?>)
                    return this.broken(prepared.getFailure().orElseThrow(), null);
                this.entries.add(new Entry(context, prepared.getData().orElseThrow()));
            }
            return Optional.empty();
        }
    }

    /**
     * Asks every store of the frozen bill whether it can pay, writing nothing. A bill that was refused while being
     * priced, or paid already, answers with that instead. A refusal here is only this moment's answer: the bill stays
     * usable, so a caller can ask again after the inventory moved and then pay.
     */
    public Optional<Failure> test() {
        try (ProfilerScope scope = ServerProfiling.scope(SaturnProfilerSources.COST)) {
            if (this.settled != null) return this.settled.getFailure();
            if (this.failure != null) return Optional.of(this.failure);
            List<Entry> plan = this.plan();
            if (plan == null) return Optional.of(CostFailure.INVALID_AMOUNT);
            for (Entry entry : plan) {
                Result<List<Debit>> simulated = entry.transaction().execute(true);
                if (simulated instanceof Result.FailureResult<?>) return simulated.getFailure();
            }
            return Optional.empty();
        }
    }

    /**
     * Simulation failures refuse the bill; real failures only warn and do not cancel it or later fees.
     * Repeating this call returns the terminal answer without charging again.
     */
    public Result<List<Debit>> pay() {
        if (this.taken != null) return this.taken;
        Result<Settlement> result = this.settle();
        Result<List<Debit>> debits = result.mapData(Settlement::debits);
        if (result == this.settled) this.taken = debits;
        return debits;
    }

    /**
     * The detailed result of the same payment as {@link #pay()}; both share one terminal settlement.
     */
    public Result<Settlement> settle() {
        try (ProfilerScope scope = ServerProfiling.scope(SaturnProfilerSources.COST)) {
            if (this.settled != null) return this.settled;
            if (this.paying) return Result.failure(CostFailure.REENTRANT);
            // Asked once the real pass had begun and never answered: whatever it wrote before the throw cannot be taken
            // back, so a second attempt could charge a fee that is already paid. The bill stays unanswered rather than
            // guessing, and nothing is written again.
            if (this.uncertain) return this.settled = Result.failure(CostFailure.UNCERTAIN);
            if (this.failure != null) return this.settled = Result.failure(this.failure, this.failedResource);
            List<Entry> plan = this.plan();
            if (plan == null) return this.settled = Result.failure(CostFailure.INVALID_AMOUNT);
            this.closed = true;
            this.paying = true;
            try {
                return this.settled = this.execute(plan);
            } finally {
                this.paying = false;
            }
        }
    }

    /**
     * Previews a strict payment against shared account drafts. A non-Saturn resource channel
     * refuses the entire payment before any execution.
     */
    public Result<Settlement> simulateExact() {
        if (this.settled != null) return this.settledExactly ? this.settled : Result.failure(CostFailure.BILL_CLOSED);
        return this.exact(false);
    }

    /**
     * Commits all standard resource fees together. Call on the server thread which owns the accounts.
     */
    public Result<Settlement> settleExact() {
        if (this.settled != null) return this.settledExactly ? this.settled : Result.failure(CostFailure.BILL_CLOSED);
        return this.exact(true);
    }

    private Result<Settlement> exact(boolean commit) {
        if (this.paying) return Result.failure(CostFailure.REENTRANT);
        if (this.uncertain || this.closed) return Result.failure(CostFailure.BILL_CLOSED);
        if (this.failure != null) return Result.failure(this.failure, this.failedResource);
        List<Entry> plan = this.plan();
        if (plan == null) return Result.failure(CostFailure.INVALID_AMOUNT);
        if (plan.stream().anyMatch(entry -> !(entry.transaction() instanceof ResourceTransaction)))
            return Result.failure(CostFailure.EXACT_UNSUPPORTED);
        this.paying = true;
        try {
            Map<ResourceHolderAttachment, ResourceHolderAttachment> drafts = new IdentityHashMap<>();
            Set<CostTarget.Account> balances = new LinkedHashSet<>();
            List<Debit> debits = new ArrayList<>();
            for (Entry entry : plan) {
                ResourceTransaction transaction = (ResourceTransaction) entry.transaction();
                CostTarget.Account target = (CostTarget.Account) transaction.target();
                ResourceHolderAttachment account = target.account();
                if (account == null) return Result.failure(CostFailure.NO_CHANNEL);
                ResourceHolderAttachment draft = drafts.computeIfAbsent(account, ResourceHolderAttachment::copy);
                Result<Double> taken = transaction.take(draft, false);
                if (taken.getFailure().isPresent()) return Result.failure(taken.getFailure().get());
                balances.add(target);
                debits.add(Debit.of(target, taken.orThrow()));
            }
            Result<Settlement> result = Result.success(new Settlement(debits, List.of()));
            if (commit) {
                for (CostTarget.Account target : balances) {
                    ResourceHolderAttachment draft = drafts.get(target.account());
                    ResourceHolderAttachment.Audit audit = draft.audit(target.resource());
                    target.account().set(target.resource(), draft.get(target.resource()), audit.minSnapshot(),
                            audit.maxSnapshot(), audit.lastChangedTick(), audit.source());
                }
                this.closed = true;
                this.settledExactly = true;
                this.settled = result;
            }
            return result;
        } finally {
            this.paying = false;
        }
    }

    private Result<Settlement> execute(List<Entry> plan) {
        for (Entry entry : plan) {
            Result<List<Debit>> simulated = entry.transaction().execute(true);
            if (simulated instanceof Result.FailureResult<?>)
                return Result.failure(simulated.getFailure().orElseThrow());
        }
        List<Debit> debits = new ArrayList<>(plan.size());
        List<DeductionIssue> issues = new ArrayList<>();
        // From here on a store may really be written, so an answer that never comes back leaves the bill unanswered.
        this.uncertain = true;
        for (Entry entry : plan) {
            try {
                Result<List<Debit>> result = entry.transaction().execute(false);
                debits.addAll(result.getData().orElse(List.of()));
                if (result instanceof Result.FailureResult<?>(Failure refusal)) {
                    issues.add(new DeductionIssue(entry.transaction().target().label(), refusal));
                    LOGGER.warn("Cost deduction failed for {} (origin {}, reason {}, resource {}); continuing payment",
                            entry.transaction().target().label(), entry.context().origin(), refusal, refusal.resource().orElse(null));
                }
            } catch (RuntimeException exception) {
                issues.add(new DeductionIssue(entry.transaction().target().label(), CostFailure.UNCERTAIN));
                LOGGER.warn("Cost deduction threw for {} (origin {}); continuing payment with known debits only",
                        entry.transaction().target().label(), entry.context().origin(), exception);
            }
        }
        this.uncertain = false;
        return Result.success(new Settlement(debits, issues));
    }

    public record Settlement(List<Debit> debits, List<DeductionIssue> issues) {
        public Settlement {
            debits = List.copyOf(debits);
            issues = List.copyOf(issues);
        }

        public Map<ResourceLocation, Double> resources() {
            return Collections.unmodifiableMap(CostPayment.resources(this.debits));
        }
    }

    public record DeductionIssue(String target, Failure failure) {
    }

    /**
     * The resource price of this bill as the id-keyed table a listener, a script or a result names resources in. A copy:
     * what is charged is decided by the fees themselves.
     */
    public Map<ResourceLocation, Double> resources() {
        Map<ResourceLocation, Double> reported = new LinkedHashMap<>();
        this.resourceAmounts().forEach((resource, amount) -> reported.merge(HolderHelper.id(resource), amount, Double::sum));
        return reported;
    }

    /**
     * The resource price keyed by the resource itself; projection totals do not merge executable fees.
     */
    public Map<Holder<Resource>, Double> resourceAmounts() {
        Map<Holder<Resource>, Double> amounts = new LinkedHashMap<>();
        for (Entry entry : this.entries) {
            if (!(entry.transaction().target() instanceof CostTarget.Account target)) continue;
            amounts.merge(target.resource(), entry.transaction().amount(), Double::sum);
        }
        return amounts;
    }

    /**
     * Presents each priced fee without exposing its backing account or container.
     */
    public List<CostDisplay> quote() {
        if (this.failure != null) return List.of();
        List<Entry> plan = this.plan();
        if (plan == null) return List.of();
        return plan.stream().map(Entry::transaction).map(transaction -> transaction.target().display(transaction.amount())).toList();
    }

    /**
     * Whether this bill charges anything a resource table cannot spell out: the items an entry counts for itself, a
     * script, or a target a dependent mod added for its own store.
     */
    public boolean beyondResources() {
        for (Entry entry : this.entries)
            if (!(entry.transaction().target() instanceof CostTarget.Account))
                return true;
        return false;
    }

    /**
     * Replaces the resource fees of this bill with the id-keyed table a listener hands back, which is how a
     * {@code ResourceConsumeEvent} changes what is paid: an id the new table does not name is not charged at all, and a
     * zero removes it. Changed totals are distributed across existing entries in proportion to their amounts.
     * Existing entries stay in their original order, and new resources are appended.
     *
     * <p>The table is one owner's amounts, so it is only unambiguous for a bill that charges one account: a bill naming
     * two accounts keys its resources by id alone and cannot say whose balance an id means. Such a bill refuses the
     * edit instead of picking one payer for all of it - see {@link #samePayer()}.
     *
     * <p>An unknown resource, a negative or non-finite amount or a missing account refuses the whole edit and leaves the
     * bill exactly as it was.
     */
    public Optional<Failure> replaceResourceAmounts(Map<ResourceLocation, Double> amounts) {
        if (this.closed) return Optional.of(CostFailure.BILL_CLOSED);
        if (this.resources().equals(amounts)) return Optional.empty();
        if (!this.samePayer()) return Optional.of(CostFailure.AMBIGUOUS_PAYER);
        Provider access = this.context.formula().registries();
        if (access == null) return Optional.of(Failures.INVALID_VALUE);
        Map<Holder<Resource>, Double> resolved = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, Double> entry : amounts.entrySet()) {
            ResourceLocation id = entry.getKey();
            Double amount = entry.getValue();
            if (id == null || amount == null || !Double.isFinite(amount) || amount < 0.0D)
                return Optional.of(CostFailure.INVALID_AMOUNT);
            if (amount <= 0.0D) continue;
            Holder<Resource> resource = SaturnDatapackRegistries.holder(access, SaturnResourceKeys.RESOURCE, id).orElse(null);
            if (resource == null) return Optional.of(Failures.INVALID_VALUE);
            resolved.merge(resource, amount, Double::sum);
        }
        Map<Holder<Resource>, Double> original = this.resourceAmounts();
        if (original.values().stream().anyMatch(amount -> !Double.isFinite(amount) || amount < 0.0D))
            return Optional.of(CostFailure.INVALID_AMOUNT);
        Map<Holder<Resource>, Integer> remainingEntries = new HashMap<>();
        for (Entry entry : this.entries)
            if (entry.transaction().target() instanceof CostTarget.Account target)
                remainingEntries.merge(target.resource(), 1, Integer::sum);
        Map<Holder<Resource>, Double> remainingAmounts = new HashMap<>(resolved);
        List<Entry> replaced = new ArrayList<>(this.entries.size());
        for (Entry entry : this.entries) {
            Cost.Transaction transaction = entry.transaction();
            if (!(transaction.target() instanceof CostTarget.Account target)) {
                replaced.add(entry);
                continue;
            }
            Holder<Resource> resource = target.resource();
            double requested = resolved.getOrDefault(resource, 0.0D);
            double previous = original.get(resource);
            if (requested == previous) {
                replaced.add(entry);
                continue;
            }
            if (requested == 0.0D) continue;
            double remaining = remainingAmounts.get(resource);
            boolean last = remainingEntries.merge(resource, -1, Integer::sum) == 0;
            double amount = last ? remaining
                    : previous == 0.0D ? 0.0D : Math.min(remaining, requested * (transaction.amount() / previous));
            remainingAmounts.put(resource, remaining - amount);
            if (amount > 0.0D) replaced.add(new Entry(entry.context(), transaction.withAmount(amount)));
        }
        CostContext context = this.resourceContext();
        resolved.forEach((resource, amount) -> {
            if (!original.containsKey(resource))
                replaced.add(new Entry(context, ResourceChannel.transaction(context, resource, amount)));
        });
        this.entries.clear();
        this.entries.addAll(replaced);
        return Optional.empty();
    }

    /**
     * Whether every resource fee of this bill charges the same account. A table keyed by resource id only is one
     * owner's amounts, so an edit of a bill that mixes accounts has no single owner to apply to.
     */
    public boolean samePayer() {
        ResourceHolderAttachment account = null;
        boolean seen = false;
        for (Entry entry : this.entries) {
            if (!(entry.transaction().target() instanceof CostTarget.Account target)) continue;
            if (seen && account != target.account()) return false;
            account = target.account();
            seen = true;
        }
        return true;
    }

    /**
     * Scales the selected fees, which is how a caller that already decided how much of a bill it owes replaces the
     * amounts instead of writing to a side table: each selected fee is replaced at its own amount times
     * {@code ratio}, and one that comes out at zero leaves the bill. A non-finite or negative ratio refuses the whole
     * edit and leaves the bill exactly as it was.
     */
    public Optional<Failure> scale(Predicate<Cost.Transaction> selection, double ratio) {
        return this.scale(selection, transaction -> ratio);
    }

    /**
     * Scales each fee by its own ratio, which is how a caller that was granted a different share of each source replaces
     * the amounts: {@code ratio} is asked once per fee, so one source's grant cannot stand in for another's. A
     * non-finite or negative ratio refuses the whole edit and leaves the bill exactly as it was.
     */
    public Optional<Failure> scale(Predicate<Cost.Transaction> selection, ToDoubleFunction<Cost.Transaction> ratio) {
        if (this.closed) return Optional.of(CostFailure.BILL_CLOSED);
        List<Entry> scaled = new ArrayList<>(this.entries.size());
        for (Entry entry : this.entries) {
            Cost.Transaction transaction = entry.transaction();
            if (!selection.test(transaction)) {
                scaled.add(entry);
                continue;
            }
            double factor = ratio.applyAsDouble(transaction);
            if (!Double.isFinite(factor) || factor < 0.0D) return Optional.of(CostFailure.INVALID_AMOUNT);
            double amount = transaction.amount() * factor;
            if (!Double.isFinite(amount)) return Optional.of(CostFailure.INVALID_AMOUNT);
            if (amount <= 0.0D) continue;
            scaled.add(new Entry(entry.context(), transaction.withAmount(amount)));
        }
        this.entries.clear();
        this.entries.addAll(scaled);
        return Optional.empty();
    }

    /**
     * Why this bill was last refused while being priced; empty while it was priced in full.
     */
    public Optional<Failure> failure() {
        return Optional.ofNullable(this.failure);
    }

    /**
     * The resource that ran out, when the last refusal named one.
     */
    public Optional<ResourceLocation> failedResource() {
        return Optional.ofNullable(this.failedResource);
    }

    private @Nullable List<Entry> plan() {
        List<Entry> plan = new ArrayList<>(this.entries.size());
        Set<Object> seen = new HashSet<>();
        Set<Object> reported = new HashSet<>();
        for (Entry entry : this.entries) {
            Cost.Transaction transaction = entry.transaction();
            if (!Double.isFinite(transaction.amount()) || transaction.amount() < 0.0D) return null;
            if (transaction.amount() == 0.0D) continue;
            CostTarget target = transaction.target();
            Object key = target instanceof CostTarget.Script script
                    ? new ScriptTarget(entry.context().payer(), script.id()) : target;
            if (!seen.add(key) && reported.add(key))
                DUPLICATE_TARGET.log("A costs array charges {} more than once (origin {}); use one entry per target; entries remain separate and run in order",
                        target.label(), entry.context().origin());
            plan.add(entry);
        }
        return List.copyOf(plan);
    }

    private CostContext resourceContext() {
        for (Entry entry : this.entries)
            if (entry.transaction().target() instanceof CostTarget.Account) return entry.context();
        return this.context;
    }

    private Optional<Failure> broken(Failure failure, @Nullable ResourceLocation resource) {
        this.failure = failure;
        if (resource != null) this.failedResource = resource;
        return Optional.of(failure);
    }

    private record Entry(CostContext context, Cost.Transaction transaction) {
    }

    private record ScriptTarget(@Nullable Object payer, String id) {
    }

    /**
     * What a completed real pass reported as really taken, including partial debits from a failed fee, as the id-keyed
     * table a listener, a script or a result names resources in.
     */
    public static Map<ResourceLocation, Double> resources(List<Debit> debits) {
        Map<ResourceLocation, Double> reported = new LinkedHashMap<>();
        for (Debit debit : debits) {
            if (!(debit.target() instanceof CostTarget.Account target)) continue;
            reported.merge(HolderHelper.id(target.resource()), debit.amount(), Double::sum);
        }
        return reported;
    }
}
