package com.iafenvoy.saturn.data.condition.builtin.item;

import com.iafenvoy.saturn.api.AbilityHooks;
import com.iafenvoy.saturn.data.ability.Ability;
import com.iafenvoy.saturn.data.condition.ItemCondition;
import com.iafenvoy.saturn.data.context.condition.ItemConditionContext;
import com.iafenvoy.saturn.registry.SaturnResourceKeys;
import com.iafenvoy.saturn.util.codec.RegistryCodecs;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.tags.TagKey;
import org.jetbrains.annotations.NotNull;

import java.util.List;

public record ItemAbilitiesItemCondition(List<Either<Holder<Ability>, TagKey<Ability>>> abilities) implements ItemCondition {
    public static final MapCodec<ItemAbilitiesItemCondition> CODEC = RecordCodecBuilder.<ItemAbilitiesItemCondition>mapCodec(i -> i.group(
            RegistryCodecs.holderOrTagList(SaturnResourceKeys.ABILITY).fieldOf("abilities").forGetter(ItemAbilitiesItemCondition::abilities)
    ).apply(i, ItemAbilitiesItemCondition::new)).validate(condition -> condition.abilities().isEmpty()
            ? DataResult.error(() -> "saturn:item_abilities needs at least one ability to ask about")
            : DataResult.success(condition));

    @Override
    public boolean test(@NotNull ItemConditionContext ctx) {
        return !ctx.stack().isEmpty() && AbilityHooks.get().itemAbilities(ctx.holder(), ctx.stack()).stream()
                .anyMatch(ability -> RegistryCodecs.matches(this.abilities, ability));
    }

    @Override
    public @NotNull MapCodec<ItemAbilitiesItemCondition> codec() {
        return CODEC;
    }
}
