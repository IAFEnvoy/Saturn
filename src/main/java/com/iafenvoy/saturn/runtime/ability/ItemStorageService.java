package com.iafenvoy.saturn.runtime.ability;

import com.iafenvoy.saturn.data.ability.Ability;
import com.iafenvoy.saturn.data.storage.DataStorage;
import com.iafenvoy.saturn.data.storage.DataStorageHolder;
import com.iafenvoy.saturn.registry.SaturnDataComponents;
import net.minecraft.core.Holder;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

/** Per-stack state addressed by an ability and its storage kind. */
public final class ItemStorageService {
    private ItemStorageService() {
    }

    public static <T extends DataStorage> Optional<T> get(ItemStack stack, Holder<Ability> ability, Class<T> kind) {
        return holder(stack).flatMap(value -> value.get(ability, kind));
    }

    public static void set(ItemStack stack, Holder<Ability> ability, DataStorage value) {
        if (stack.isEmpty()) return;
        stack.set(SaturnDataComponents.STORAGE, holder(stack).orElseGet(DataStorageHolder::new).with(ability, value));
    }

    private static Optional<DataStorageHolder<Holder<Ability>>> holder(ItemStack stack) {
        return Optional.ofNullable(stack.get(SaturnDataComponents.STORAGE));
    }
}
