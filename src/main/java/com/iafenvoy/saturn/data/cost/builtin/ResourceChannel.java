package com.iafenvoy.saturn.data.cost.builtin;

import com.iafenvoy.saturn.attachment.ResourceHolderAttachment;
import com.iafenvoy.saturn.data.cost.CostTarget;
import com.iafenvoy.saturn.data.cost.CostTransaction;
import com.iafenvoy.saturn.data.cost.Debit;
import com.iafenvoy.saturn.data.cost.context.CostContext;
import com.iafenvoy.saturn.data.resource.Resource;
import com.iafenvoy.saturn.runtime.resource.ResourceService;
import com.iafenvoy.saturn.runtime.resource.ResourceTransactions;
import com.iafenvoy.saturn.runtime.resource.ResourceTransactions.Evaluation;
import com.iafenvoy.saturn.runtime.resulting.Failure;
import com.iafenvoy.saturn.runtime.resulting.Failures;
import com.iafenvoy.saturn.runtime.resulting.Result;
import com.iafenvoy.saturn.runtime.resulting.failures.CostFailure;
import com.iafenvoy.saturn.util.HolderHelper;
import com.iafenvoy.saturn.util.MiscUtil;
import com.iafenvoy.saturn.util.formula.FormulaContext;
import com.iafenvoy.saturn.util.formula.NumberProvider;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;

/**
 * Account-backed resource payments share one transaction path and one debit format.
 */
public final class ResourceChannel {
    private ResourceChannel() {
    }

    // Evaluate the fee in the context of the resource being spent.
    static double evaluate(CostContext context, Holder<Resource> resource, NumberProvider amount) {
        FormulaContext formula = context.payer() == null ? context.formula().withResource(resource)
                : ResourceService.formulaContext(context.payer(), resource, context.formula());
        return MiscUtil.positive(amount.evaluate(formula));
    }

    /**
     * A fixed amount of one resource out of the account this context names, asked against the payer. An account the
     * context does not have is bound as absent and refused when the fee is paid, because a price can be read without
     * one.
     */
    public static CostTransaction transaction(CostContext context, Holder<Resource> resource, double amount) {
        return new ResourceTransaction(context, context.resourceTarget(), resource, amount);
    }

    public static final class ResourceTransaction extends CostTransaction {
        private final CostContext context;
        private final @Nullable ResourceHolderAttachment account;
        private final Holder<Resource> resource;

        private ResourceTransaction(CostContext context, @Nullable ResourceHolderAttachment account,
                                    Holder<Resource> resource, double amount) {
            super(new CostTarget.Account(account, resource), amount);
            this.context = context;
            this.account = account;
            this.resource = resource;
        }

        @Override
        protected Result<List<Debit>> perform(boolean simulate) {
            if (this.account == null) return refused(CostFailure.NO_CHANNEL);
            Result<Double> amount = this.take(this.account, simulate);
            return amount.mapData(taken -> simulate ? List.of() : List.of(Debit.of(this.target(), taken)));
        }

        public Result<Double> take(ResourceHolderAttachment account, boolean simulate) {
            FormulaContext formula = this.context.payer() == null ? this.context.formula()
                    : ResourceService.formulaContext(this.context.payer(), this.resource, this.context.formula());
            Result<Map<ResourceLocation, Double>> result = ResourceTransactions.tryConsume(account,
                    new Evaluation(Map.of(this.resource, this.amount())), formula, simulate);
            if (result.getFailure().isPresent())
                return Result.failure(Failures.INSUFFICIENT_RESOURCE, result.getFailure().flatMap(Failure::resource).orElse(null));
            return result.mapData(taken -> taken.get(HolderHelper.id(this.resource)));
        }

        @Override
        protected CostTransaction replacing(double amount) {
            return new ResourceTransaction(this.context, this.account, this.resource, amount);
        }
    }
}
