package com.iafenvoy.saturn.data.resource;

import com.iafenvoy.saturn.data.IconReference;
import com.iafenvoy.saturn.registry.SaturnResourceKeys;
import com.iafenvoy.saturn.util.formula.NumberProvider;
import com.iafenvoy.saturn.util.formula.number.Constant;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.resources.RegistryFixedCodec;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Datapack definition of a stored value: its bounds and how it is displayed.
 */
public record Resource(NumberProvider defaultValue, NumberProvider min, NumberProvider max,
                       Optional<IconReference> icon, int particleColor, List<ResourceBar> bars) {
    // 1.21.1 ships no string form of a colour codec: this is the same "#RRGGBB" writing, opaque after parsing.
    private static final Codec<Integer> PARTICLE_COLOR = Codec.either(Codec.STRING, Codec.INT).flatXmap(
            value -> value.map(Resource::parseColor, DataResult::success),
            color -> DataResult.success(Either.left(String.format(Locale.ROOT, "#%06X", color & 0xFFFFFF))));
    public static final Codec<Holder<Resource>> CODEC = RegistryFixedCodec.create(SaturnResourceKeys.RESOURCE);
    public static final Codec<Resource> DIRECT_CODEC = RecordCodecBuilder.create(i -> i.group(
            NumberProvider.CODEC.fieldOf("default_value").forGetter(Resource::defaultValue),
            NumberProvider.CODEC.optionalFieldOf("min", new Constant(0.0D)).forGetter(Resource::min),
            NumberProvider.CODEC.fieldOf("max").forGetter(Resource::max),
            IconReference.CODEC.optionalFieldOf("icon").forGetter(Resource::icon),
            PARTICLE_COLOR.optionalFieldOf("particle_color", 0xFFFFFF).forGetter(Resource::particleColor),
            ResourceBar.CODEC.listOf().optionalFieldOf("bars", List.of()).forGetter(Resource::bars)
    ).apply(i, Resource::new));

    private static DataResult<Integer> parseColor(String value) {
        String hex = value.startsWith("#") ? value.substring(1) : value;
        if (hex.length() != 6) return DataResult.error(() -> "Expected a six digit RGB colour: " + value);
        try {
            return DataResult.success(0xFF000000 | Integer.parseInt(hex, 16));
        } catch (NumberFormatException exception) {
            return DataResult.error(() -> "Not a hexadecimal RGB colour: " + value);
        }
    }

    @Override
    public @NotNull String toString() {
        return "Resource[bars=" + this.bars.size() + "]";
    }
}
