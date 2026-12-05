package com.iafenvoy.saturn.loot;

import com.iafenvoy.saturn.registry.SaturnAttachments;
import com.iafenvoy.saturn.registry.SaturnDatapackRegistries;
import com.iafenvoy.saturn.registry.SaturnLootRegistries;
import com.iafenvoy.saturn.registry.SaturnResourceKeys;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootContext.EntityTarget;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import org.jetbrains.annotations.NotNull;

public record HasAbilityLootCondition(EntityTarget target, ResourceLocation ability) implements LootItemCondition {
    public static final MapCodec<HasAbilityLootCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            EntityTarget.CODEC.optionalFieldOf("entity", EntityTarget.THIS).forGetter(HasAbilityLootCondition::target),
            ResourceLocation.CODEC.fieldOf("ability").forGetter(HasAbilityLootCondition::ability)
    ).apply(i, HasAbilityLootCondition::new));

    @Override
    public @NotNull LootItemConditionType getType() {
        return SaturnLootRegistries.HAS_ABILITY.get();
    }

    @Override
    public boolean test(LootContext context) {
        Entity entity = context.getParamOrNull(this.target.getParam());
        return entity != null && SaturnDatapackRegistries.holder(entity.registryAccess(), SaturnResourceKeys.ABILITY, this.ability)
                .map(ability -> entity.getData(SaturnAttachments.ABILITY_HOLDER).has(ability)).orElse(false);
    }
}
