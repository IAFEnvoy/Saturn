package com.iafenvoy.saturn.api;

import com.iafenvoy.saturn.data.ability.Ability;
import com.iafenvoy.saturn.runtime.ability.AbilityHookRegistry;
import com.iafenvoy.saturn.util.formula.FormulaContext;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * The questions the ability runtime asks of the world it is running in, which Saturn does not own.
 *
 * <p>Register an implementation with an owner id during mod construction. Multipliers multiply, permission checks
 * require every provider to agree, commit callbacks all run, abilities are deduplicated, and equipment is combined
 * by stack identity. Registration under an existing owner replaces only that owner's contribution.
 *
 * <p>The contract is per process. An empty registry leaves the runtime unchanged.
 */
public interface AbilityHooks {
    /**
     * The no-op implementation: no damage scaling, every press allowed, nothing granted by an item.
     */
    AbilityHooks NONE = new AbilityHooks() {
    };

    /**
     * The context name a damage action reads for the actor's outgoing multiplier. Content's own damage pipeline reads
     * the same name, which is why it is spelled here rather than at the call site.
     */
    String DAMAGE_MULTIPLIER = "damage_multiplier";

    static AbilityHooks get() {
        return AbilityHookRegistry.get();
    }

    /**
     * Updates the legacy registration slot. Prefer {@link #register} to isolate separate mods' contributions.
     * Null removes only the legacy slot.
     */
    static void set(AbilityHooks hooks) {
        AbilityHookRegistry.register(AbilityHookRegistry.LEGACY, hooks);
    }

    /**
     * Installs or replaces one owner's provider. Null removes that owner without changing other providers.
     */
    static void register(ResourceLocation owner, AbilityHooks hooks) {
        AbilityHookRegistry.register(owner, hooks);
    }

    /**
     * The outgoing damage multiplier this ability puts on its caster for the duration of one use.
     */
    default double damageMultiplier(LivingEntity actor, Holder<Ability> ability) {
        return 1.0D;
    }

    /**
     * A last word before a use is prepared: {@code false} refuses it with {@code PERMISSION_DENIED}. A dependent mod
     * whose ability types carry requirements of their own validates them here.
     */
    default boolean validate(Ability definition, Entity actor, FormulaContext context) {
        return true;
    }

    /**
     * A use was committed: this is where a criterion, a statistic or a quest hook is told about it.
     */
    default void onCommitted(ServerPlayer player, Holder<Ability> ability) {
    }

    /**
     * Whether the item may be used at all right now. A {@code false} refuses a
     * trigger whose payload is that item.
     */
    default boolean canUseItem(LivingEntity entity, ItemStack stack) {
        return true;
    }

    /**
     * Additional abilities supplied by this provider for the stack. The combined hooks also read the stack component.
     */
    default List<Holder<Ability>> itemAbilities(LivingEntity entity, ItemStack stack) {
        return List.of();
    }

    /**
     * Additional abilities for a stack inspected with any holder. The default forwards living holders to the
     * existing overload. A context without a holder may pass null.
     */
    default List<Holder<Ability>> itemAbilities(Entity holder, ItemStack stack) {
        return holder instanceof LivingEntity living ? this.itemAbilities(living, stack) : List.of();
    }

    /**
     * The stacks that count as equipped by the body: their abilities are granted
     * under one shared source, so equipping a second one cannot release the first one's.
     */
    default List<ItemStack> equippedItems(LivingEntity entity) {
        return List.of();
    }

    /**
     * Equipment supplied by this provider in the requested namespaced slot. Return an empty list for an unknown slot.
     */
    default List<ItemStack> equippedItems(LivingEntity entity, String slot) {
        return List.of();
    }
}
