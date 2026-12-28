package com.iafenvoy.saturn.api;

import com.iafenvoy.saturn.data.cost.Cost;
import com.iafenvoy.saturn.data.cost.CostTarget;
import com.iafenvoy.saturn.data.cost.CostTransaction;
import com.iafenvoy.saturn.data.cost.Debit;
import com.iafenvoy.saturn.runtime.resulting.Result;
import com.iafenvoy.saturn.runtime.resulting.failures.CostFailure;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.function.Predicate;

/** Read and charge one specified hand. Stack predicates must be read-only. */
public final class HeldItems {
    private HeldItems() {
    }

    /** The predicate sees empty hands too, so {@code ItemStack::isEmpty} is a valid requirement. */
    public static boolean matches(LivingEntity holder, InteractionHand hand, Predicate<ItemStack> requirement) {
        return requirement.test(holder.getItemInHand(hand));
    }

    /** A nonempty stack of this item with no component additions, replacements or removals. */
    public static Predicate<ItemStack> unmodified(Item item) {
        return stack -> !stack.isEmpty() && stack.is(item) && stack.getComponentsPatch().isEmpty();
    }

    /** A nonempty stack with the same item and effective components as the sample, regardless of count. */
    public static Predicate<ItemStack> sameComponents(ItemStack sample) {
        ItemStack expected = sample.copy();
        return stack -> !stack.isEmpty() && ItemStack.isSameItemSameComponents(stack, expected);
    }

    /** Requires an exact stack count in addition to the supplied item requirement. */
    public static Predicate<ItemStack> exactly(int count, Predicate<ItemStack> requirement) {
        return stack -> stack.getCount() == count && requirement.test(stack);
    }

    /**
     * Binds a fee to this hand. Execute on the owning server thread. A simulation checks the current stack without
     * writing or reserving it. The real pass checks the current stack again and returns a debit for the whole amount,
     * or refuses without taking anything. For at-least matching, supply the item requirement and the amount.
     * Game mode, eligibility and compensation for later business failures belong to the caller.
     */
    public static Cost.Transaction cost(LivingEntity holder, InteractionHand hand, int amount,
                                        Predicate<ItemStack> requirement) {
        return new HandTransaction(new HandTarget(holder, hand), amount, requirement);
    }

    private record HandTarget(LivingEntity holder, InteractionHand hand) implements CostTarget {
        @Override
        public String label() {
            return this.hand == InteractionHand.MAIN_HAND ? "main hand" : "off hand";
        }
    }

    private static final class HandTransaction extends CostTransaction {
        private final HandTarget hand;
        private final Predicate<ItemStack> requirement;

        private HandTransaction(HandTarget hand, double amount, Predicate<ItemStack> requirement) {
            super(hand, amount);
            this.hand = hand;
            this.requirement = requirement;
        }

        @Override
        protected Result<List<Debit>> perform(boolean simulate) {
            double amount = this.amount();
            if (amount < 1 || amount > Integer.MAX_VALUE || amount != Math.rint(amount))
                return refused(CostFailure.INVALID_AMOUNT);
            LivingEntity holder = this.hand.holder();
            if (holder.level().isClientSide()) return refused(CostFailure.NO_CHANNEL);
            ItemStack stack = holder.getItemInHand(this.hand.hand());
            int count = (int) amount;
            if (stack.isEmpty() || stack.getCount() < count || !this.requirement.test(stack))
                return refused(CostFailure.MISSING_ITEM);
            if (simulate) return took(List.of());

            ItemStack taken = stack.split(count);
            if (holder instanceof Player player) player.getInventory().setChanged();
            return took(Debit.of(this.target(), count, List.of(taken)));
        }

        @Override
        protected CostTransaction replacing(double amount) {
            return new HandTransaction(this.hand, amount, this.requirement);
        }
    }
}
