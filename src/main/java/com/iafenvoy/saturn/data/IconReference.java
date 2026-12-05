package com.iafenvoy.saturn.data;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.Optional;

/**
 * A single icon a definition can carry: either a 16x16 GUI texture or an item. {@link #CODEC} puts the texture
 * branch first, so a bare string always means texture.
 */
public record IconReference(Either<ResourceLocation, ItemStack> value) {
    public static final Codec<IconReference> CODEC = Codec.either(ResourceLocation.CODEC, ItemStack.CODEC).xmap(IconReference::new, IconReference::value);

    public static IconReference texture(ResourceLocation texture) {
        return new IconReference(Either.left(texture));
    }

    public static IconReference item(ItemStack item) {
        return new IconReference(Either.right(item));
    }

    /**
     * The icon of a non-empty stack, or empty for an empty stack, so call sites need no null check.
     */
    public static Optional<IconReference> of(ItemStack stack) {
        return stack.isEmpty() ? Optional.empty() : Optional.of(item(stack.copy()));
    }

    public Optional<ResourceLocation> texture() {
        return this.value.left();
    }

    public Optional<ItemStack> item() {
        return this.value.right();
    }

    /**
     * A fresh stack for this icon, or empty when it draws a texture. The caller owns the result.
     */
    public Optional<ItemStack> stack() {
        return this.value.right().map(ItemStack::copy);
    }

    @Override
    public @NotNull String toString() {
        // Deliberately shallow: the item branch holds a registry holder, which need not be resolvable here.
        return "IconReference[" + this.texture().map(ResourceLocation::toString)
                .or(() -> this.value.right().flatMap(stack -> stack.getItemHolder().unwrapKey()).map(Object::toString))
                .orElse("?") + "]";
    }
}
