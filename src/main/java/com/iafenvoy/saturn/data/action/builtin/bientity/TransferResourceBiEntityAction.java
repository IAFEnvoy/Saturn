package com.iafenvoy.saturn.data.action.builtin.bientity;

import com.iafenvoy.saturn.attachment.ResourceHolderAttachment;
import com.iafenvoy.saturn.data.action.BiEntityAction;
import com.iafenvoy.saturn.data.context.action.BiEntityActionContext;
import com.iafenvoy.saturn.data.resource.Resource;
import com.iafenvoy.saturn.registry.SaturnAttachments;
import com.iafenvoy.saturn.runtime.resource.ResourceService;
import com.iafenvoy.saturn.util.MiscUtil;
import com.iafenvoy.saturn.util.formula.FormulaContext;
import com.iafenvoy.saturn.util.formula.NumberProvider;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;

/**
 * Moves no more than the actor currently owns, so values never become negative.
 */
public record TransferResourceBiEntityAction(Holder<Resource> resource,
                                             NumberProvider amount) implements BiEntityAction {
    public static final MapCodec<TransferResourceBiEntityAction> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Resource.CODEC.fieldOf("resource").forGetter(TransferResourceBiEntityAction::resource),
            NumberProvider.CODEC.fieldOf("amount").forGetter(TransferResourceBiEntityAction::amount)
    ).apply(i, TransferResourceBiEntityAction::new));

    @Override
    public void execute(@NotNull BiEntityActionContext ctx) {
        Entity actor = ctx.actor();
        Entity target = ctx.target();
        FormulaContext context = ctx.formula();
        double requested = MiscUtil.positive(this.amount.evaluate(context));
        if (requested <= 0.0D) return;
        FormulaContext targetContext = target instanceof LivingEntity living
                ? ResourceService.formulaContext(living, this.resource, context)
                : context;
        FormulaContext sourceContext = actor instanceof LivingEntity living
                ? ResourceService.formulaContext(living, this.resource, context)
                : context;
        ResourceHolderAttachment from = actor.getData(SaturnAttachments.RESOURCE_HOLDER);
        ResourceHolderAttachment to = target.getData(SaturnAttachments.RESOURCE_HOLDER);
        ResourceService.transfer(from, to, this.resource, requested, sourceContext, targetContext);
    }

    @Override
    public @NotNull MapCodec<TransferResourceBiEntityAction> codec() {
        return CODEC;
    }
}
