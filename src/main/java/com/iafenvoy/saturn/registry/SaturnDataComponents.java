package com.iafenvoy.saturn.registry;

import com.iafenvoy.saturn.Saturn;
import com.iafenvoy.saturn.data.ability.Ability;
import com.iafenvoy.saturn.data.ability.ItemAbilitiesComponent;
import com.iafenvoy.saturn.data.storage.DataStorageHolder;
import com.mojang.serialization.Codec;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class SaturnDataComponents {
    public static final DeferredRegister.DataComponents REGISTRY = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Saturn.MOD_ID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ItemAbilitiesComponent>> ITEM_ABILITIES = register("item_abilities", ItemAbilitiesComponent.CODEC);
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<DataStorageHolder<Holder<Ability>>>> STORAGE = register("storage", DataStorageHolder.codec(Ability.CODEC));

    private SaturnDataComponents() {
    }

    private static <T> DeferredHolder<DataComponentType<?>, DataComponentType<T>> register(String id, Codec<T> codec) {
        return REGISTRY.registerComponentType(id, builder -> builder.persistent(codec).networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(codec)));
    }
}
