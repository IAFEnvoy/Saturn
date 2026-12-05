package com.iafenvoy.saturn.data.action.builtin.item;

import com.iafenvoy.saturn.data.action.EntityAction;
import com.iafenvoy.saturn.data.action.ItemAction;
import com.iafenvoy.saturn.data.context.action.ItemActionContext;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.jetbrains.annotations.NotNull;

public record HolderAction(EntityAction action) implements ItemAction {
    public static final MapCodec<HolderAction> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            EntityAction.CODEC.fieldOf("action").forGetter(HolderAction::action)
    ).apply(i, HolderAction::new));

    @Override
    public void execute(@NotNull ItemActionContext ctx) {
        this.action.execute(ctx.holder(), ctx);
    }

    @Override
    public @NotNull MapCodec<HolderAction> codec() {
        return CODEC;
    }
}
