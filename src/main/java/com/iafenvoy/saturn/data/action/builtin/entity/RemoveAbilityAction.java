package com.iafenvoy.saturn.data.action.builtin.entity;

import com.iafenvoy.saturn.data.ability.Ability;
import com.iafenvoy.saturn.data.action.EntityAction;
import com.iafenvoy.saturn.data.context.action.EntityActionContext;
import com.iafenvoy.saturn.registry.SaturnAttachments;
import com.iafenvoy.saturn.runtime.ability.AbilityEventBridge;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;

/**
 * Removes only the specified source, preserving grants from every other source.
 */
public record RemoveAbilityAction(Holder<Ability> ability, ResourceLocation source) implements EntityAction {
    public static final MapCodec<RemoveAbilityAction> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Ability.CODEC.fieldOf("ability").forGetter(RemoveAbilityAction::ability),
            ResourceLocation.CODEC.fieldOf("source").forGetter(RemoveAbilityAction::source)
    ).apply(i, RemoveAbilityAction::new));

    @Override
    public void execute(@NotNull EntityActionContext ctx) {
        if (ctx.entity().getData(SaturnAttachments.ABILITY_HOLDER).revoke(this.ability, this.source)
                && ctx.entity() instanceof LivingEntity living)
            AbilityEventBridge.rebuildTriggerSubscriptions(living);
    }

    @Override
    public @NotNull MapCodec<RemoveAbilityAction> codec() {
        return CODEC;
    }
}
