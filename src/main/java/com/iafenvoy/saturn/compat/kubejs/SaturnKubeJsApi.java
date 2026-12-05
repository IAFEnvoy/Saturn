package com.iafenvoy.saturn.compat.kubejs;

import com.iafenvoy.saturn.data.cost.Cost;
import com.iafenvoy.saturn.data.cost.CostPayment;
import com.iafenvoy.saturn.data.cost.CostPayment.Settlement;
import com.iafenvoy.saturn.data.cost.context.CostContext;
import com.iafenvoy.saturn.data.cost.context.CostOrigins;
import com.iafenvoy.saturn.runtime.resulting.Failure;
import com.iafenvoy.saturn.runtime.resulting.Failures;
import com.iafenvoy.saturn.runtime.resulting.Result;
import com.iafenvoy.saturn.runtime.resulting.failures.CostFailure;
import com.iafenvoy.saturn.util.formula.FormulaContext;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The helpers a script calls. Only the generic ones live here: anything that names a rule of a world (quality,
 * cultivation, aura) belongs to the mod that owns that rule.
 */
public final class SaturnKubeJsApi {
    private SaturnKubeJsApi() {
    }

    /**
     * Pays a whole array of costs on behalf of an entity, as {@code origin = script}. Prices are evaluated against
     * the given formula context, and the answer is the id-keyed table of what was really taken.
     */
    public static Result<Map<ResourceLocation, Double>> tryConsumeResources(Entity entity, List<Cost> costs, FormulaContext context) {
        return consumeDetailed(entity, costs, context).mapData(Settlement::resources);
    }

    public static Result<Settlement> consumeDetailed(Entity entity, List<Cost> costs, FormulaContext context) {
        if (entity.level().isClientSide()) return Result.failure(Failures.SERVER_ONLY);
        if (!(entity instanceof LivingEntity payer) || !payer.isAlive()) return Result.failure(CostFailure.NO_PAYER);
        return CostPayment.settle(costs, CostContext.of(payer, context, CostOrigins.SCRIPT));
    }

    public static Result<Settlement> consumeExact(Entity entity, List<Cost> costs, FormulaContext context, boolean simulate) {
        if (entity.level().isClientSide()) return Result.failure(Failures.SERVER_ONLY);
        if (!(entity instanceof LivingEntity payer) || !payer.isAlive()) return Result.failure(CostFailure.NO_PAYER);
        CostPayment payment = CostPayment.of(CostContext.of(payer, context, CostOrigins.SCRIPT));
        Optional<Failure> refusal = payment.price(costs);
        return refusal.<Result<Settlement>>map(Result::failure).orElseGet(() -> simulate ? payment.simulateExact() : payment.settleExact());
    }
}
