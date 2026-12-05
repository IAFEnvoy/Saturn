package com.iafenvoy.saturn.data.condition.builtin.entity;

import com.iafenvoy.saturn.data.ability.Ability;
import com.iafenvoy.saturn.data.condition.EntityCondition;
import com.iafenvoy.saturn.data.context.condition.EntityConditionContext;
import com.iafenvoy.saturn.data.storage.builtin.ResourceDataStorage;
import com.iafenvoy.saturn.util.formula.NumberRange;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import org.jetbrains.annotations.NotNull;

import java.util.Optional;
import java.util.OptionalDouble;

/**
 * Reads the {@code amount} of the {@code saturn:resource} of a named ability, counting an unwritten one as 0; an
 * ability that declares no such kind is simply false.
 */
public record AbilityStorageResourceCondition(Holder<Ability> ability,
                                              Optional<NumberRange> amount) implements EntityCondition {
    public static final MapCodec<AbilityStorageResourceCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Ability.CODEC.fieldOf("ability").forGetter(AbilityStorageResourceCondition::ability),
            NumberRange.CODEC.optionalFieldOf("amount").forGetter(AbilityStorageResourceCondition::amount)
    ).apply(i, AbilityStorageResourceCondition::new));

    @Override
    public boolean test(@NotNull EntityConditionContext ctx) {
        AbilityStorageReading reading = AbilityStorageReading.of(ctx.entity(), this.ability);
        if (reading.declared(ResourceDataStorage.class).isEmpty()) return false;
        Optional<ResourceDataStorage> stored = reading.stored(ResourceDataStorage.class);
        OptionalDouble amount = stored.map(ResourceDataStorage::amount).orElseGet(OptionalDouble::empty);
        return this.amount.map(numberRange -> numberRange.test(amount.orElse(0.0D), ctx.formula())).orElseGet(stored::isPresent);
    }

    @Override
    public @NotNull MapCodec<AbilityStorageResourceCondition> codec() {
        return CODEC;
    }
}
