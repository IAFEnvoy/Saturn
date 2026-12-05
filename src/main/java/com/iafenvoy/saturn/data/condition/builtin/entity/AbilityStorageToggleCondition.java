package com.iafenvoy.saturn.data.condition.builtin.entity;

import com.iafenvoy.saturn.data.ability.Ability;
import com.iafenvoy.saturn.data.condition.EntityCondition;
import com.iafenvoy.saturn.data.context.condition.EntityConditionContext;
import com.iafenvoy.saturn.data.storage.builtin.ToggleDataStorage;
import com.iafenvoy.saturn.util.OptionalBoolean;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import org.jetbrains.annotations.NotNull;

import java.util.Optional;

/**
 * Reads the {@code saturn:toggle} state of a named ability: the stored {@code state}, or the declaration's
 * {@code default} while nothing was written. An ability that declares no such kind is false.
 */
public record AbilityStorageToggleCondition(Holder<Ability> ability,
                                            boolean expected) implements EntityCondition {
    public static final MapCodec<AbilityStorageToggleCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Ability.CODEC.fieldOf("ability").forGetter(AbilityStorageToggleCondition::ability),
            Codec.BOOL.optionalFieldOf("expected", true).forGetter(AbilityStorageToggleCondition::expected)
    ).apply(i, AbilityStorageToggleCondition::new));

    @Override
    public boolean test(@NotNull EntityConditionContext ctx) {
        AbilityStorageReading reading = AbilityStorageReading.of(ctx.entity(), this.ability);
        Optional<ToggleDataStorage> declared = reading.declared(ToggleDataStorage.class);
        if (declared.isEmpty()) return false;
        OptionalBoolean state = reading.stored(ToggleDataStorage.class).map(ToggleDataStorage::state).orElseGet(OptionalBoolean::empty);
        return state.orElse(declared.get().defaultValue()) == this.expected;
    }

    @Override
    public @NotNull MapCodec<AbilityStorageToggleCondition> codec() {
        return CODEC;
    }
}
