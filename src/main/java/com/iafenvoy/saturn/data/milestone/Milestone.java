package com.iafenvoy.saturn.data.milestone;

import com.iafenvoy.saturn.data.action.BiEntityAction;
import com.iafenvoy.saturn.data.action.EntityAction;
import com.iafenvoy.saturn.data.condition.EntityCondition;
import com.iafenvoy.saturn.data.trigger.Trigger;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Optional;

/** A counted trigger that completes once for each progress store. */
public record Milestone(Trigger trigger, Optional<EntityCondition> condition, int count,
                        Optional<EntityAction> entityAction, Optional<BiEntityAction> biEntityAction) {
    public static final Codec<Milestone> CODEC = RecordCodecBuilder.create(i -> i.group(
            Trigger.CODEC.fieldOf("trigger").forGetter(Milestone::trigger),
            EntityCondition.CODEC.optionalFieldOf("condition").forGetter(Milestone::condition),
            Codec.intRange(1, Integer.MAX_VALUE).optionalFieldOf("count", 1).forGetter(Milestone::count),
            EntityAction.CODEC.optionalFieldOf("entity_action").forGetter(Milestone::entityAction),
            BiEntityAction.CODEC.optionalFieldOf("bi_entity_action").forGetter(Milestone::biEntityAction)
    ).apply(i, Milestone::new));

    public Milestone {
        if (count < 1) throw new IllegalArgumentException("Milestone count must be positive");
    }
}
