package com.iafenvoy.saturn.event;

import com.iafenvoy.saturn.data.ability.Ability;
import com.iafenvoy.saturn.util.formula.FormulaContext;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.event.entity.EntityEvent;

import java.util.Map;

/**
 * Authoritative ability-use events. Only the server calls the ability service. The ability travels as its registry
 * holder, so a listener reads the same id whoever granted it - a book, a command or a carried item.
 */
public abstract class AbilityUseEvent extends EntityEvent {
    private final Holder<Ability> ability;
    private final FormulaContext context;

    protected AbilityUseEvent(Entity entity, Holder<Ability> ability, FormulaContext context) {
        super(entity);
        this.ability = ability;
        this.context = context;
    }

    public Holder<Ability> getAbility() {
        return this.ability;
    }

    public FormulaContext getContext() {
        return this.context;
    }

    public static final class Pre extends AbilityUseEvent implements ICancellableEvent {
        public Pre(Entity entity, Holder<Ability> ability, FormulaContext context) {
            super(entity, ability, context);
        }
    }

    public static final class Post extends AbilityUseEvent {
        private final Map<ResourceLocation, Double> paidCosts;

        public Post(Entity entity, Holder<Ability> ability, FormulaContext context, Map<ResourceLocation, Double> paidCosts) {
            super(entity, ability, context);
            this.paidCosts = Map.copyOf(paidCosts);
        }

        public Map<ResourceLocation, Double> getPaidCosts() {
            return this.paidCosts;
        }
    }
}
