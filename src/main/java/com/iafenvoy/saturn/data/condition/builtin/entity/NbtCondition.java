package com.iafenvoy.saturn.data.condition.builtin.entity;

import com.iafenvoy.saturn.data.condition.EntityCondition;
import com.iafenvoy.saturn.data.context.condition.EntityConditionContext;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import org.jetbrains.annotations.NotNull;

public record NbtCondition(CompoundTag nbt) implements EntityCondition {
    public static final MapCodec<NbtCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            CompoundTag.CODEC.fieldOf("nbt").forGetter(NbtCondition::nbt)
    ).apply(i, NbtCondition::new));

    @Override
    public boolean test(@NotNull EntityConditionContext ctx) {
        CompoundTag data = new CompoundTag();
        ctx.entity().saveWithoutId(data);
        return NbtUtils.compareNbt(this.nbt, data, true);
    }

    @Override
    public @NotNull MapCodec<NbtCondition> codec() {
        return CODEC;
    }

    public NbtCondition {
        nbt = nbt.copy();
    }
}
