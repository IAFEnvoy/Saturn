package com.iafenvoy.saturn.data.action.builtin.item.meta;

import com.iafenvoy.saturn.data.action.ItemAction;
import com.iafenvoy.saturn.data.context.action.ItemActionContext;
import com.iafenvoy.saturn.util.formula.NumberProvider;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.jetbrains.annotations.NotNull;

public record ForRangeAction(NumberProvider range, ItemAction action, int maxIterations) implements ItemAction {
    public static final MapCodec<ForRangeAction> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            NumberProvider.CODEC.fieldOf("range").forGetter(ForRangeAction::range),
            ItemAction.CODEC.fieldOf("action").forGetter(ForRangeAction::action),
            Codec.intRange(1, Integer.MAX_VALUE).lenientOptionalFieldOf("max_iterations", 1024).forGetter(ForRangeAction::maxIterations)
    ).apply(i, ForRangeAction::new));

    @Override
    public void execute(@NotNull ItemActionContext ctx) {
        int count = Math.min((int) this.range.evaluate(ctx.formula()), this.maxIterations);
        for (int index = 0; index < count; index++) this.action.execute(ctx);
    }

    @Override
    public @NotNull MapCodec<ForRangeAction> codec() {
        return CODEC;
    }
}
