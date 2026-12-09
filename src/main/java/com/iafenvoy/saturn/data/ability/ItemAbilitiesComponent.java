package com.iafenvoy.saturn.data.ability;

import com.iafenvoy.saturn.registry.SaturnDataComponents;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Abilities granted directly by an item stack. */
public record ItemAbilitiesComponent(List<Holder<Ability>> abilities) {
    public static final Codec<ItemAbilitiesComponent> CODEC = RecordCodecBuilder.create(i -> i.group(
            Ability.CODEC.listOf().optionalFieldOf("abilities", List.of()).forGetter(ItemAbilitiesComponent::abilities)
    ).apply(i, ItemAbilitiesComponent::new));
    private static final ItemAbilitiesComponent EMPTY = new ItemAbilitiesComponent(List.of());

    public ItemAbilitiesComponent {
        abilities = List.copyOf(abilities);
    }

    public static List<Holder<Ability>> get(ItemStack stack) {
        return stack.isEmpty() ? List.of() : stack.getOrDefault(SaturnDataComponents.ITEM_ABILITIES, EMPTY).abilities();
    }
}
