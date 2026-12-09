package com.iafenvoy.saturn.data.action.builtin.item;

import com.iafenvoy.saturn.data.ability.Ability;
import com.iafenvoy.saturn.data.ability.ItemAbilitiesComponent;
import com.iafenvoy.saturn.data.action.ItemAction;
import com.iafenvoy.saturn.data.context.action.ItemActionContext;
import com.iafenvoy.saturn.registry.SaturnDataComponents;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.LinkedHashSet;
import java.util.List;

/** Grants abilities on the target stack while keeping its existing grants. */
public record AddAbilityAction(List<Holder<Ability>> abilities) implements ItemAction {
    public static final MapCodec<AddAbilityAction> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Ability.CODEC.listOf().fieldOf("abilities").forGetter(AddAbilityAction::abilities)
    ).apply(i, AddAbilityAction::new));

    @Override
    public void execute(@NotNull ItemActionContext ctx) {
        ItemStack stack = ctx.stack();
        if (stack.isEmpty() || this.abilities.isEmpty()) return;
        LinkedHashSet<Holder<Ability>> granted = new LinkedHashSet<>(ItemAbilitiesComponent.get(stack));
        granted.addAll(this.abilities);
        stack.set(SaturnDataComponents.ITEM_ABILITIES, new ItemAbilitiesComponent(List.copyOf(granted)));
    }

    @Override
    public @NotNull MapCodec<AddAbilityAction> codec() {
        return CODEC;
    }
}
