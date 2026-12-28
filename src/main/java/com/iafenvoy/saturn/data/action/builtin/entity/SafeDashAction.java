package com.iafenvoy.saturn.data.action.builtin.entity;

import com.iafenvoy.saturn.data.action.EntityAction;
import com.iafenvoy.saturn.data.context.action.EntityActionContext;
import com.iafenvoy.saturn.runtime.movement.SafeMovement;
import com.iafenvoy.saturn.util.formula.NumberProvider;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.jetbrains.annotations.NotNull;

public record SafeDashAction(NumberProvider distance, boolean stopAtObstacle,
                             boolean requireGround) implements EntityAction {
    public static final MapCodec<SafeDashAction> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            NumberProvider.CODEC.fieldOf("distance").forGetter(SafeDashAction::distance),
            Codec.BOOL.optionalFieldOf("stop_at_obstacle", true).forGetter(SafeDashAction::stopAtObstacle),
            Codec.BOOL.optionalFieldOf("require_ground", false).forGetter(SafeDashAction::requireGround)
    ).apply(i, SafeDashAction::new));

    @Override
    public void execute(@NotNull EntityActionContext context) {
        double amount = this.distance.evaluate(context.formula());
        if (Double.isFinite(amount) && amount > 0.0D)
            SafeMovement.move(context.entity(), context.entity().getLookAngle().scale(amount), this.stopAtObstacle, this.requireGround, pos -> true);
    }

    @Override
    public @NotNull MapCodec<SafeDashAction> codec() {
        return CODEC;
    }
}
