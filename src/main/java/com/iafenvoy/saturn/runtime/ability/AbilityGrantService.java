package com.iafenvoy.saturn.runtime.ability;

import com.google.common.collect.SetMultimap;
import com.iafenvoy.saturn.Saturn;
import com.iafenvoy.saturn.attachment.AbilityAttachment;
import com.iafenvoy.saturn.data.ability.Ability;
import com.iafenvoy.saturn.data.ability.EntityAbilityGrant;
import com.iafenvoy.saturn.event.CollectAbilityGrantsEvent;
import com.iafenvoy.saturn.profiling.ProfilerScope;
import com.iafenvoy.saturn.profiling.ServerProfiling;
import com.iafenvoy.saturn.registry.SaturnAttachments;
import com.iafenvoy.saturn.registry.SaturnProfilerSources;
import com.iafenvoy.saturn.registry.SaturnResourceKeys;
import com.iafenvoy.saturn.runtime.Sources;
import com.iafenvoy.saturn.util.HolderHelper;
import com.iafenvoy.saturn.util.formula.FormulaContext;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.NeoForge;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// Reconciles collected sources without touching independently granted sources.
public final class AbilityGrantService {
    private static final Sources.Grant DATAPACK_SOURCE = new Sources.Grant("entity_ability_grant");

    private AbilityGrantService() {
    }

    public static Result recalculate(LivingEntity entity) {
        try (ProfilerScope scope = ServerProfiling.scope(SaturnProfilerSources.ABILITY_RECONCILE)) {
            // Grants are state, so only the server rebuilds them; a client reads what it was sent.
            if (entity.level().isClientSide()) return new Result(0, 0);
            SetMultimap<ResourceLocation, Holder<Ability>> desired = NeoForge.EVENT_BUS.post(collectDatapackGrants(entity)).getDesired();
            AbilityAttachment abilities = entity.getData(SaturnAttachments.ABILITY_HOLDER);
            Result result = reconcile(abilities, desired);
            AbilityEventBridge.rebuildTriggerSubscriptions(entity);
            return result;
        }
    }

    static void rehydrate(LivingEntity entity) {
        boolean hadDatapackGrants = entity.getExistingData(SaturnAttachments.ABILITY_HOLDER)
                .stream().flatMap(abilities -> abilities.managedSources().stream())
                .anyMatch(source -> source.getNamespace().equals(Saturn.MOD_ID)
                        && source.getPath().startsWith("grant/" + DATAPACK_SOURCE.path() + "/"));
        if (hadDatapackGrants || entity.registryAccess().lookupOrThrow(SaturnResourceKeys.ENTITY_ABILITY_GRANT)
                .listElements().findAny().isPresent())
            recalculate(entity);
        else AbilityEventBridge.rebuildTriggerSubscriptions(entity);
    }

    private static CollectAbilityGrantsEvent collectDatapackGrants(LivingEntity entity) {
        CollectAbilityGrantsEvent event = new CollectAbilityGrantsEvent(entity);
        List<Holder.Reference<EntityAbilityGrant>> rules = entity.registryAccess()
                .lookupOrThrow(SaturnResourceKeys.ENTITY_ABILITY_GRANT).listElements().toList();
        if (rules.isEmpty()) return event;
        FormulaContext context = FormulaContext.of(entity);
        for (Holder.Reference<EntityAbilityGrant> holder : rules) {
            EntityAbilityGrant rule = holder.value();
            if (rule.matches(entity, context))
                event.want(Sources.granted(DATAPACK_SOURCE, HolderHelper.id(holder)), rule.abilities());
        }
        return event;
    }

    public static Result reconcile(AbilityAttachment abilities, SetMultimap<ResourceLocation, Holder<Ability>> desired) {
        Set<ResourceLocation> sources = new LinkedHashSet<>(abilities.managedSources());
        // Existing saves predate explicit ownership; the old framework prefix is reserved for collected grants.
        abilities.sources().allSources().stream().filter(Sources::isGranted).forEach(sources::add);
        sources.addAll(desired.keySet());
        int granted = 0;
        int revoked = 0;
        // Add before releasing so a move between sources cannot destroy a still-granted ability's state.
        for (Map.Entry<ResourceLocation, Holder<Ability>> entry : desired.entries())
            if (abilities.grant(entry.getValue(), entry.getKey())) granted++;
        for (ResourceLocation source : sources) {
            Set<Holder<Ability>> wanted = desired.get(source);
            for (Holder<Ability> held : abilities.sources().keysHeldBy(source))
                if (!wanted.contains(held)) revoked++;
            abilities.reconcileSource(source, wanted);
        }
        abilities.setManagedSources(desired.keySet());
        return new Result(granted, revoked);
    }

    public record Result(int granted, int revoked) {
    }
}
