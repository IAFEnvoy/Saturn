package com.iafenvoy.saturn.mixin;

import com.iafenvoy.saturn.runtime.hold.ItemUseCycles;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemStack.class)
public abstract class ItemStackUseCycleMixin {
    @WrapMethod(method = "use")
    private InteractionResultHolder<ItemStack> saturn$startCycle(Level level, Player player, InteractionHand hand, Operation<InteractionResultHolder<ItemStack>> original) {
        return ItemUseCycles.use(player, hand, () -> original.call(level, player, hand));
    }

    @ModifyReturnValue(method = "getUseDuration", at = @At("RETURN"))
    private int saturn$cycleDuration(int original, LivingEntity user) {
        return ItemUseCycles.duration(user, (ItemStack) (Object) this, original);
    }

    @ModifyReturnValue(method = "getUseAnimation", at = @At("RETURN"))
    private UseAnim saturn$cycleAnimation(UseAnim original) {
        return ItemUseCycles.animation((ItemStack) (Object) this, original);
    }

    // Complete before vanilla applies the remainder and cooldown components.
    @WrapOperation(method = "finishUsingItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/Item;finishUsingItem(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack saturn$finishCycle(Item item, ItemStack stack, Level level, LivingEntity holder, Operation<ItemStack> original) {
        return ItemUseCycles.finish(level, holder, stack, () -> original.call(item, stack, level, holder));
    }
}
