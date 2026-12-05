package com.iafenvoy.saturn.data.condition.builtin.entity;

import com.iafenvoy.saturn.data.condition.EntityCondition;
import com.iafenvoy.saturn.data.context.condition.EntityConditionContext;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.NotNull;

public record AdvancementCondition(ResourceLocation advancement) implements EntityCondition {
    public static final MapCodec<AdvancementCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            ResourceLocation.CODEC.fieldOf("advancement").forGetter(AdvancementCondition::advancement)
    ).apply(i, AdvancementCondition::new));

    @Override
    public boolean test(@NotNull EntityConditionContext ctx) {
        if (!(ctx.entity() instanceof ServerPlayer player)) return false;
        AdvancementHolder holder = player.level().getServer().getAdvancements().get(this.advancement);
        return holder != null && player.getAdvancements().getOrStartProgress(holder).isDone();
    }

    @Override
    public @NotNull MapCodec<AdvancementCondition> codec() {
        return CODEC;
    }
}
