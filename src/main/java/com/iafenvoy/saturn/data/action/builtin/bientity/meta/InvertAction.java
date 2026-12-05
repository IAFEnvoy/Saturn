package com.iafenvoy.saturn.data.action.builtin.bientity.meta;

import com.iafenvoy.saturn.data.action.BiEntityAction;
import com.iafenvoy.saturn.data.context.action.BiEntityActionContext;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.jetbrains.annotations.NotNull;

public record InvertAction(BiEntityAction action) implements BiEntityAction {
    public static final MapCodec<InvertAction> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BiEntityAction.CODEC.fieldOf("action").forGetter(InvertAction::action)
    ).apply(i, InvertAction::new));

    @Override
    public void execute(@NotNull BiEntityActionContext ctx) {
        this.action.execute(ctx.target(), ctx.actor(), ctx);
    }

    @Override
    public @NotNull MapCodec<InvertAction> codec() {
        return CODEC;
    }
}
