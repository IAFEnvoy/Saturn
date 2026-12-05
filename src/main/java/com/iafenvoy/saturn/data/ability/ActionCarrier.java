package com.iafenvoy.saturn.data.ability;

import com.iafenvoy.saturn.data.action.BiEntityAction;
import com.iafenvoy.saturn.data.action.EntityAction;
import com.iafenvoy.saturn.data.condition.BiEntityCondition;
import com.iafenvoy.saturn.data.context.action.BiEntityActionContext;
import com.iafenvoy.saturn.data.context.action.EntityActionContext;
import com.iafenvoy.saturn.profiling.LoggerDispatcher;
import com.iafenvoy.saturn.profiling.LoggingLevel;
import com.iafenvoy.saturn.util.formula.FormulaContext;
import com.iafenvoy.saturn.util.formula.FormulaContexts;
import com.mojang.logging.LogUtils;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The four action fields and what running them means, shared by every type that carries them. The type owns the
 * moment - a press, a signal, a pulse, a cadence - and this is only the part that is the same wherever it happens:
 * the caster's action first, then one bi-entity action per selected target, with one failing action never stopping
 * the rest.
 */
public interface ActionCarrier extends AbilityEffect {
    // A pulse type runs this every pulse, so a failing action would otherwise repeat for as long as it lasts.
    LoggerDispatcher LOGGER = LoggerDispatcher.of(LogUtils.getLogger(), LoggingLevel.ERROR, LoggingLevel.ERROR);

    EntityAction entityAction();

    TargetSelector targetSelector();

    BiEntityCondition targetCondition();

    BiEntityAction biEntityAction();

    @Override
    default void execute(Entity actor, FormulaContext context, @Nullable Vec3 origin) {
        try {
            this.entityAction().execute(new EntityActionContext(actor, context, origin));
        } catch (RuntimeException exception) {
            LOGGER.log("Ability entity action failed", exception);
        }
        try {
            this.targetSelector().select(actor, context, origin)
                    .forEach(target -> this.executeOn(actor, target, context, origin));
        } catch (RuntimeException exception) {
            LOGGER.log("Ability target selection failed", exception);
        }
    }

    // The place travels with the activation: a bi-entity action that moves an endpoint to "the actor" moves it to
    // where the ability happened - a stand's ward pulls to the stand.
    // What both sides of a bi-entity test see: both named when both are living, the caster's own context otherwise.
    // Shared so a type that filters its targets before paying tests exactly what this does.
    static FormulaContext targetContext(Entity actor, Entity target, FormulaContext context) {
        return actor instanceof LivingEntity caster && target instanceof LivingEntity livingTarget
                ? FormulaContexts.forEntities(caster, livingTarget, context) : context;
    }

    @Override
    default void executeOn(Entity actor, Entity target, FormulaContext context, @Nullable Vec3 origin) {
        try {
            FormulaContext targetContext = targetContext(actor, target, context);
            if (this.targetCondition().test(actor, target, targetContext))
                this.executeSelected(actor, target, targetContext, origin);
        } catch (RuntimeException exception) {
            LOGGER.log("Ability target action failed", exception);
        }
    }

    default void executeOnSelected(Entity actor, Entity target, FormulaContext context, @Nullable Vec3 origin) {
        try {
            this.executeSelected(actor, target, targetContext(actor, target, context), origin);
        } catch (RuntimeException exception) {
            LOGGER.log("Ability target action failed", exception);
        }
    }

    private void executeSelected(Entity actor, Entity target, FormulaContext context, @Nullable Vec3 origin) {
        this.biEntityAction().execute(actor, target, new BiEntityActionContext(actor, target, context, origin));
    }
}
