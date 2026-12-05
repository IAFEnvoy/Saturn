package com.iafenvoy.saturn.compat.kubejs.binding;

import com.google.gson.JsonElement;
import com.iafenvoy.saturn.compat.kubejs.SaturnKubeJsApi;
import com.iafenvoy.saturn.compat.kubejs.codec.SaturnKubeJsDataCodec;
import com.iafenvoy.saturn.data.cost.Cost;
import com.iafenvoy.saturn.data.cost.CostPayment.Settlement;
import com.iafenvoy.saturn.runtime.resulting.Result;
import com.iafenvoy.saturn.util.formula.FormulaContext;
import dev.latvian.mods.kubejs.typings.Info;
import net.minecraft.world.entity.Entity;

import java.util.List;

/**
 * Common resource operations exposed as {@code SaturnResources}.
 */
public final class SaturnKubeJsResourceBindings {
    @Info("Simulates the whole cost array, then attempts each deduction in order; real failures warn and continue.")
    public Object consume(Entity entity, JsonElement costs) {
        List<Cost> decoded = SaturnKubeJsDataCodec.decodeCached(Cost.LIST_CODEC, costs, entity.level().registryAccess());
        return SaturnKubeJsApi.tryConsumeResources(entity, decoded, FormulaContext.of(entity));
    }

    @Info("Pays once and returns the known debits and issues from the real deduction pass.")
    public Result<Settlement> consumeDetailed(Entity entity, JsonElement costs) {
        List<Cost> decoded = SaturnKubeJsDataCodec.decodeCached(Cost.LIST_CODEC, costs, entity.level().registryAccess());
        return SaturnKubeJsApi.consumeDetailed(entity, decoded, FormulaContext.of(entity));
    }

    @Info("Previews or pays all built-in resource fees together and returns the per-entry debits.")
    public Result<Settlement> consumeExact(Entity entity, JsonElement costs, boolean simulate) {
        List<Cost> decoded = SaturnKubeJsDataCodec.decodeCached(Cost.LIST_CODEC, costs, entity.level().registryAccess());
        return SaturnKubeJsApi.consumeExact(entity, decoded, FormulaContext.of(entity), simulate);
    }
}
