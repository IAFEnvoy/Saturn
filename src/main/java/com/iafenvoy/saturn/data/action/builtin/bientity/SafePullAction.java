package com.iafenvoy.saturn.data.action.builtin.bientity;

import com.iafenvoy.saturn.data.action.BiEntityAction;
import com.iafenvoy.saturn.data.context.action.BiEntityActionContext;
import com.iafenvoy.saturn.runtime.movement.SafeMovement;
import com.iafenvoy.saturn.util.formula.NumberProvider;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public record SafePullAction(NumberProvider distance, boolean stopAtObstacle, boolean requireGround) implements BiEntityAction {
    public static final MapCodec<SafePullAction> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            NumberProvider.CODEC.fieldOf("distance").forGetter(SafePullAction::distance),
            Codec.BOOL.optionalFieldOf("stop_at_obstacle", true).forGetter(SafePullAction::stopAtObstacle),
            Codec.BOOL.optionalFieldOf("require_ground", false).forGetter(SafePullAction::requireGround)
    ).apply(i, SafePullAction::new));

    @Override
    public void execute(@NotNull BiEntityActionContext context) {
        if (context.actor().level() != context.target().level()) return;
        Vec3 toward = context.position().subtract(context.target().position());
        double amount = Math.min(this.distance.evaluate(context.formula()), toward.length());
        if (Double.isFinite(amount) && amount > 0.0D)
            SafeMovement.move(context.target(), toward.normalize().scale(amount), this.stopAtObstacle, this.requireGround, pos -> true);
    }

    @Override
    public @NotNull MapCodec<SafePullAction> codec() {
        return CODEC;
    }
}
