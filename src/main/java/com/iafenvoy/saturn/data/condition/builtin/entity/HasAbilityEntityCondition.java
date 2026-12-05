package com.iafenvoy.saturn.data.condition.builtin.entity;

import com.iafenvoy.saturn.data.ability.Ability;
import com.iafenvoy.saturn.data.condition.EntityCondition;
import com.iafenvoy.saturn.data.context.condition.EntityConditionContext;
import com.iafenvoy.saturn.registry.SaturnAttachments;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.Holder;
import org.jetbrains.annotations.NotNull;

public record HasAbilityEntityCondition(Holder<Ability> ability) implements EntityCondition {
    public static final MapCodec<HasAbilityEntityCondition> CODEC = Ability.CODEC.fieldOf("ability").xmap(HasAbilityEntityCondition::new, HasAbilityEntityCondition::ability);

    @Override
    public boolean test(@NotNull EntityConditionContext ctx) {
        return ctx.entity().getData(SaturnAttachments.ABILITY_HOLDER).has(this.ability);
    }

    @Override
    public @NotNull MapCodec<HasAbilityEntityCondition> codec() {
        return CODEC;
    }
}
