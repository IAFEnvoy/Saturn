package com.iafenvoy.saturn.data.condition.builtin.entity;

import com.iafenvoy.saturn.api.AbilityHooks;
import com.iafenvoy.saturn.data.condition.EntityCondition;
import com.iafenvoy.saturn.data.condition.ItemCondition;
import com.iafenvoy.saturn.data.context.condition.EntityConditionContext;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.List;

public record HasEquippedItemCondition(ItemCondition itemCondition, List<String> slots) implements EntityCondition {
    public static final MapCodec<HasEquippedItemCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            ItemCondition.optionalCodec("item_condition").forGetter(HasEquippedItemCondition::itemCondition),
            Codec.STRING.listOf().optionalFieldOf("slots", List.of()).forGetter(HasEquippedItemCondition::slots)
    ).apply(i, HasEquippedItemCondition::new));

    @Override
    public boolean test(@NotNull EntityConditionContext ctx) {
        if (!(ctx.entity() instanceof LivingEntity living)) return false;
        AbilityHooks hooks = AbilityHooks.get();
        if (this.slots.isEmpty()) {
            for (EquipmentSlot slot : EquipmentSlot.values())
                if (this.matches(living, living.getItemBySlot(slot), ctx)) return true;
            return this.matchesAny(living, hooks.equippedItems(living), ctx);
        }
        for (String name : this.slots) {
            EquipmentSlot slot = EquipmentSlot.CODEC.byName(name);
            if (slot != null && this.matches(living, living.getItemBySlot(slot), ctx)) return true;
            if (name.contains(":") && this.matchesAny(living, hooks.equippedItems(living, name), ctx)) return true;
        }
        return false;
    }

    private boolean matchesAny(LivingEntity entity, List<ItemStack> stacks, EntityConditionContext ctx) {
        for (ItemStack stack : stacks)
            if (this.matches(entity, stack, ctx)) return true;
        return false;
    }

    private boolean matches(LivingEntity entity, ItemStack stack, EntityConditionContext ctx) {
        return !stack.isEmpty() && this.itemCondition.test(entity, stack, ctx);
    }

    @Override
    public @NotNull MapCodec<HasEquippedItemCondition> codec() {
        return CODEC;
    }
}
