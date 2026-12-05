package com.iafenvoy.saturn.advancement;

import com.iafenvoy.saturn.advancement.IdentifierCriterionTrigger.Instance;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.NotNull;

import java.util.Optional;

// One codec for every registered instance: each is told which definition ids count, and an instance with no
// definition filter matches every call, which is what lets one class back several trigger ids.
public final class IdentifierCriterionTrigger extends SimpleCriterionTrigger<Instance> {
    @Override
    public @NotNull Codec<Instance> codec() {
        return Instance.CODEC;
    }

    public void trigger(ServerPlayer player, ResourceLocation definition) {
        this.trigger(player, i -> i.definition().isEmpty() || i.definition().get().equals(definition));
    }

    public record Instance(Optional<ContextAwarePredicate> player,
                           Optional<ResourceLocation> definition) implements SimpleInstance {
        public static final Codec<Instance> CODEC = RecordCodecBuilder.create(i -> i.group(
                EntityPredicate.ADVANCEMENT_CODEC.optionalFieldOf("player").forGetter(Instance::player),
                ResourceLocation.CODEC.optionalFieldOf("definition").forGetter(Instance::definition)
        ).apply(i, Instance::new));
    }
}
