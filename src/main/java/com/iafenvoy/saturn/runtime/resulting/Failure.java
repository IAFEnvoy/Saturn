package com.iafenvoy.saturn.runtime.resulting;

import com.iafenvoy.saturn.registry.SaturnResourceKeys;
import com.iafenvoy.saturn.util.DefinitionText;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Optional;

/**
 * Why an action was refused: a value, never an exception.
 */
public interface Failure extends StringRepresentable {
    /**
     * The constant's own name. An enum satisfies this for free through {@link Enum#name()}.
     */
    String name();

    @Override
    default @NotNull String getSerializedName() {
        return this.name().toLowerCase(Locale.ROOT);
    }

    /**
     * Which registry's definitions can refuse with this one. A module's constants point at their own table; a refusal
     * any module can answer with ({@link Failures}) stays {@link FailureSources#COMMON}.
     */
    default FailureSource source() {
        return FailureSources.COMMON;
    }

    /**
     * The resource the reason was about, for the reasons that name one. A plain constant names nothing, so the whole
     * answer - why and, when it applies, which resource - travels as one value.
     */
    default Optional<ResourceLocation> resource() {
        return Optional.empty();
    }

    /**
     * The one language key of a refusal: {@code failure.<source namespace>.<source path>.<name>}. The source is part of
     * the key so one name can say something different per registry - {@code failure.saturn.pill_binding.cooldown} - while
     * everything that lands in {@link Failures} shares {@code failure.saturn.common.*}.
     */
    default String key() {
        return this.source().id().toLanguageKey("failure", this.getSerializedName());
    }

    /**
     * The sentence this refusal is read as, naming the resource it carries when it carries one.
     */
    default Component message() {
        return this.resource().map(this::message).orElseGet(() -> Component.translatable(this.key()));
    }

    /**
     * The sentence, naming {@code missingResource} when the reason is one that can name it. Running short is the only
     * reason with a "&#95;named" variant, so every other reason answers with its own words and drops the name: a caller
     * that holds the resource never has to know which reason it is holding.
     */
    default Component message(@Nullable ResourceLocation missingResource) {
        if (missingResource == null || !Failures.INSUFFICIENT_RESOURCE.equals(this))
            return Component.translatable(this.key());
        return Component.translatable(this.key() + "_named",
                DefinitionText.nameOrId(SaturnResourceKeys.RESOURCE, missingResource));
    }

    default LocatedFailure withResource(ResourceLocation resource) {
        return new LocatedFailure(this, resource);
    }
}
