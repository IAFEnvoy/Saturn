package com.iafenvoy.saturn.registry;

import com.iafenvoy.saturn.Saturn;
import com.iafenvoy.saturn.loot.GrantAbilityLootFunction;
import com.iafenvoy.saturn.loot.HasAbilityLootCondition;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The two vanilla loot entries Saturn ships: a condition that asks whether an ability is granted, and a function
 * that grants one. Both read only the ability registry and the ability attachment, so they are vocabulary a data
 * pack writes, never a rule of a world.
 */
public final class SaturnLootRegistries {
    public static final DeferredRegister<LootItemConditionType> CONDITIONS = DeferredRegister.create(Registries.LOOT_CONDITION_TYPE, Saturn.MOD_ID);
    public static final DeferredRegister<LootItemFunctionType<?>> FUNCTIONS = DeferredRegister.create(Registries.LOOT_FUNCTION_TYPE, Saturn.MOD_ID);
    public static final DeferredHolder<LootItemConditionType, LootItemConditionType> HAS_ABILITY =
            CONDITIONS.register("has_ability", () -> new LootItemConditionType(HasAbilityLootCondition.CODEC));
    public static final DeferredHolder<LootItemFunctionType<?>, LootItemFunctionType<?>> GRANT_ABILITY =
            FUNCTIONS.register("grant_ability", () -> new LootItemFunctionType<>(GrantAbilityLootFunction.CODEC));

    private SaturnLootRegistries() {
    }

    public static void register(IEventBus bus) {
        CONDITIONS.register(bus);
        FUNCTIONS.register(bus);
    }
}
