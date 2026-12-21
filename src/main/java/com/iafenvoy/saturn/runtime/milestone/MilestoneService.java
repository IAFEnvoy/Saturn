package com.iafenvoy.saturn.runtime.milestone;

import com.iafenvoy.saturn.data.milestone.Milestone;
import com.iafenvoy.saturn.data.milestone.MilestoneProgress;
import com.iafenvoy.saturn.data.trigger.TriggerSignal;
import com.iafenvoy.saturn.registry.SaturnAttachments;
import com.iafenvoy.saturn.registry.SaturnResourceKeys;
import com.iafenvoy.saturn.runtime.trigger.TriggerDispatcher;
import com.iafenvoy.saturn.runtime.trigger.TriggerSubscription;
import com.iafenvoy.saturn.util.HolderHelper;
import com.iafenvoy.saturn.util.codec.RegistryCodecs;
import com.mojang.datafixers.util.Either;
import com.mojang.logging.LogUtils;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** Counts matching signals on the server and stores completion before invoking any actions. */
public final class MilestoneService {
    private static final String MODULE = "saturn:milestone";
    private static final Logger LOGGER = LogUtils.getLogger();

    private MilestoneService() {
    }

    public static MilestoneProgress progress(LivingEntity entity) {
        return entity.getExistingData(SaturnAttachments.MILESTONES).orElse(MilestoneProgress.EMPTY);
    }

    /** Replaces the entity’s milestone subscriptions. Call from TriggerRehydrateEvent after loading. */
    public static void bind(LivingEntity entity, Collection<Either<Holder<Milestone>, TagKey<Milestone>>> definitions) {
        if (entity.level().isClientSide()) return;
        TriggerDispatcher.clearModule(entity.getUUID(), MODULE);
        MilestoneProgress progress = progress(entity);
        RegistryCodecs.resolve(definitions, entity.registryAccess(), SaturnResourceKeys.MILESTONE).forEach(holder -> {
            ResourceLocation id = HolderHelper.id(holder);
            if (progress.get(id).completed()) return;
            Milestone milestone = holder.value();
            TriggerDispatcher.register(new TriggerSubscription(entity.getUUID(), MODULE, id.toString(), milestone.trigger(),
                    signal -> !progress(entity).get(id).completed() && supports(milestone, signal),
                    signal -> {
                        MilestoneProgress current = progress(entity);
                        MilestoneProgress.Entry previous = current.get(id);
                        if (previous.completed()) return;
                        MilestoneProgress.Entry next = advance(previous, milestone, 1);
                        entity.setData(SaturnAttachments.MILESTONES, current.with(id, next));
                        if (next.completed()) {
                            TriggerDispatcher.unregister(entity.getUUID(), MODULE, id.toString());
                            runActions(new Completion(id, milestone), signal);
                        }
                    }, false));
        });
    }

    /**
     * Records an explicit event against a host-owned store. Named definitions may be expanded with RegistryCodecs.
     * The save callback runs once before any completion actions. A missing actor prevents entity effects only.
     */
    public static List<ResourceLocation> record(MilestoneProgress progress, Consumer<MilestoneProgress> save,
                                          Collection<? extends Holder<Milestone>> definitions, TriggerSignal signal, int amount) {
        if (amount < 1) throw new IllegalArgumentException("Milestone increment must be positive");
        if (signal.context().level() != null && signal.context().level().isClientSide()) return List.of();
        Entity actor = signal.context().actor();
        if (actor != null && actor.level().isClientSide()) return List.of();

        MilestoneProgress updated = progress;
        List<Completion> completed = new ArrayList<>();
        Set<ResourceLocation> visited = new HashSet<>();
        for (Holder<Milestone> holder : definitions) {
            ResourceLocation id = HolderHelper.idOrNull(holder);
            if (id == null || !visited.add(id)) continue;
            MilestoneProgress.Entry current = updated.get(id);
            Milestone milestone = holder.value();
            if (current.completed() || !signal.type().equals(milestone.trigger().signalType())
                    || !milestone.trigger().matches(signal) || !supports(milestone, signal)) continue;
            MilestoneProgress.Entry next = advance(current, milestone, amount);
            updated = updated.with(id, next);
            if (next.completed()) completed.add(new Completion(id, milestone));
        }
        if (updated != progress) save.accept(updated);
        for (Completion completion : completed) runActions(completion, signal);
        return completed.stream().map(Completion::id).toList();
    }

    private static boolean supports(Milestone milestone, TriggerSignal signal) {
        Entity actor = signal.context().actor();
        return milestone.condition().isEmpty() || actor != null && milestone.condition().orElseThrow().test(actor, signal.context());
    }

    private static MilestoneProgress.Entry advance(MilestoneProgress.Entry previous, Milestone milestone, int amount) {
        int count = (int) Math.min(milestone.count(), (long) previous.count() + amount);
        return new MilestoneProgress.Entry(count, count == milestone.count());
    }

    private static void runActions(Completion completion, TriggerSignal signal) {
        Entity actor = signal.context().actor();
        if (actor == null) return;
        completion.milestone().entityAction().ifPresent(action ->
                runAction(completion.id(), () -> action.execute(actor, signal.context())));
        Entity target = signal.context().target();
        if (target != null)
            completion.milestone().biEntityAction().ifPresent(action ->
                    runAction(completion.id(), () -> action.execute(actor, target, signal.context())));
    }

    private static void runAction(ResourceLocation id, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException exception) {
            LOGGER.warn("Milestone {} completion action failed", id, exception);
        }
    }

    private record Completion(ResourceLocation id, Milestone milestone) {
    }
}
