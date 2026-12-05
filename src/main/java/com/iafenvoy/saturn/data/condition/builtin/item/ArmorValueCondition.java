package com.iafenvoy.saturn.data.condition.builtin.item;

import com.iafenvoy.saturn.data.condition.ItemCondition;
import com.iafenvoy.saturn.data.context.condition.ItemConditionContext;
import com.iafenvoy.saturn.util.math.Comparison;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import org.jetbrains.annotations.NotNull;

public record ArmorValueCondition(Comparison comparison) implements ItemCondition {
    public static final MapCodec<ArmorValueCondition> CODEC = Comparison.CODEC.xmap(ArmorValueCondition::new, ArmorValueCondition::comparison);

    @Override
    public boolean test(@NotNull ItemConditionContext ctx) {
        ItemStack stack = ctx.stack();
        if (!(stack.getItem() instanceof Equipable equipable)) return false;
        ItemAttributeModifiers modifiers = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        // The base is zero, so an additive modifier is its own contribution and a multiplied one adds nothing.
        double[] armor = {0.0D};
        modifiers.forEach(equipable.getEquipmentSlot(), (attribute, modifier) -> {
            if (attribute.value() != Attributes.ARMOR.value()) return;
            double amount = modifier.amount();
            armor[0] += switch (modifier.operation()) {
                case ADD_VALUE -> amount;
                case ADD_MULTIPLIED_BASE -> 0.0D;
                case ADD_MULTIPLIED_TOTAL -> amount * armor[0];
            };
        });
        return this.comparison.compare(armor[0]);
    }

    @Override
    public @NotNull MapCodec<ArmorValueCondition> codec() {
        return CODEC;
    }
}
