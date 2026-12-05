package com.iafenvoy.saturn.loot;

import com.iafenvoy.saturn.Saturn;
import com.iafenvoy.saturn.registry.SaturnAttachments;
import com.iafenvoy.saturn.registry.SaturnDatapackRegistries;
import com.iafenvoy.saturn.registry.SaturnLootRegistries;
import com.iafenvoy.saturn.registry.SaturnResourceKeys;
import com.iafenvoy.saturn.runtime.ability.AbilityEventBridge;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootContext.EntityTarget;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import org.jetbrains.annotations.NotNull;

import java.util.List;

public final class GrantAbilityLootFunction extends LootItemConditionalFunction {
    public static final MapCodec<GrantAbilityLootFunction> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).and(i.group(
            EntityTarget.CODEC.optionalFieldOf("entity", EntityTarget.THIS).forGetter(function -> function.target),
            ResourceLocation.CODEC.fieldOf("ability").forGetter(function -> function.ability),
            ResourceLocation.CODEC.optionalFieldOf("source", ResourceLocation.fromNamespaceAndPath(Saturn.MOD_ID, "loot")).forGetter(function -> function.source)
    )).apply(i, GrantAbilityLootFunction::new));
    private final EntityTarget target;
    private final ResourceLocation ability;
    private final ResourceLocation source;

    private GrantAbilityLootFunction(List<LootItemCondition> conditions, EntityTarget target, ResourceLocation ability, ResourceLocation source) {
        super(conditions);
        this.target = target;
        this.ability = ability;
        this.source = source;
    }

    @Override
    @SuppressWarnings("unchecked")
    public @NotNull LootItemFunctionType<GrantAbilityLootFunction> getType() {
        return (LootItemFunctionType<GrantAbilityLootFunction>) SaturnLootRegistries.GRANT_ABILITY.get();
    }

    @Override
    public @NotNull ItemStack run(@NotNull ItemStack stack, @NotNull LootContext context) {
        Entity entity = context.getParamOrNull(this.target.getParam());
        if (entity != null)
            SaturnDatapackRegistries.holder(entity.registryAccess(), SaturnResourceKeys.ABILITY, this.ability)
                    .ifPresent(ability -> {
                        if (entity.getData(SaturnAttachments.ABILITY_HOLDER).grant(ability, this.source)
                                && entity instanceof LivingEntity living)
                            AbilityEventBridge.rebuildTriggerSubscriptions(living);
                    });
        return stack;
    }
}
