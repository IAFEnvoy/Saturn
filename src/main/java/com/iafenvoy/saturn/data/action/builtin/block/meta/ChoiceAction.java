package com.iafenvoy.saturn.data.action.builtin.block.meta;

import com.iafenvoy.saturn.data.Weighted;
import com.iafenvoy.saturn.data.action.BlockAction;
import com.iafenvoy.saturn.data.context.action.BlockActionContext;
import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.NonNull;

import java.util.List;

public record ChoiceAction(List<Weighted<BlockAction>> actions) implements BlockAction {
    public static final MapCodec<ChoiceAction> CODEC = Weighted.codec(BlockAction.CODEC).listOf().fieldOf("actions").xmap(ChoiceAction::new, ChoiceAction::actions);

    @Override
    public void execute(@NonNull BlockActionContext ctx) {
        Level level = ctx.level();
        Weighted.selectOrUniform(this.actions, ctx.formula().withRandom(level.getRandom())).ifPresent(action -> action.execute(level, ctx.pos(), ctx));
    }

    @Override
    public @NonNull MapCodec<ChoiceAction> codec() {
        return CODEC;
    }
}
