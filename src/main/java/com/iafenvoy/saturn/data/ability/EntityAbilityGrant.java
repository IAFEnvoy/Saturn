package com.iafenvoy.saturn.data.ability;

import com.iafenvoy.saturn.data.condition.EntityCondition;
import com.iafenvoy.saturn.registry.SaturnResourceKeys;
import com.iafenvoy.saturn.util.codec.RegistryCodecs;
import com.iafenvoy.saturn.util.formula.FormulaContext;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/** Grants an ability list to a living entity every time its managed sources are reconciled. */
public record EntityAbilityGrant(List<Either<Holder<EntityType<?>>, TagKey<EntityType<?>>>> entityTypes,
                                 EntityCondition condition, List<Either<Holder<Ability>, TagKey<Ability>>> abilities) {
    public static final Codec<EntityAbilityGrant> CODEC = RecordCodecBuilder.create(i -> i.group(
            RegistryCodecs.holderOrTagList(Registries.ENTITY_TYPE).optionalFieldOf("entity_types", List.of()).forGetter(EntityAbilityGrant::entityTypes),
            EntityCondition.optionalCodec("condition").forGetter(EntityAbilityGrant::condition),
            RegistryCodecs.holderOrTag(SaturnResourceKeys.ABILITY).listOf(1, 256).fieldOf("abilities").forGetter(EntityAbilityGrant::abilities)
    ).apply(i, EntityAbilityGrant::new));

    public EntityAbilityGrant {
        entityTypes = List.copyOf(entityTypes);
        abilities = List.copyOf(abilities);
    }

    public boolean matches(LivingEntity entity, FormulaContext context) {
        return (this.entityTypes.isEmpty() || RegistryCodecs.matches(this.entityTypes, BuiltInRegistries.ENTITY_TYPE.wrapAsHolder(entity.getType())))
                && this.condition.test(entity, context);
    }
}
