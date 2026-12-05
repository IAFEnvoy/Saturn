package com.iafenvoy.saturn.data.information.expression;

import com.iafenvoy.saturn.data.information.expression.builtin.ConstantExpression;
import com.iafenvoy.saturn.data.information.getter.EntityValueGetter;
import com.iafenvoy.saturn.data.information.getter.EntityValueGetters;
import com.iafenvoy.saturn.registry.SaturnRegistries;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Function;

/**
 * Register a MapCodec in INFORMATION_EXPRESSION_TYPE to add a reusable, read-only operation.
 */
public interface InformationExpression {
    Codec<ConstantExpression> CONSTANT_CODEC = Codec.PASSTHROUGH
            .validate(value -> value.convert(JsonOps.INSTANCE).getValue().isJsonPrimitive()
                    ? DataResult.success(value)
                    : DataResult.error(() -> "Structured information expressions require an explicit type"))
            .xmap(ConstantExpression::new, ConstantExpression::value);
    Codec<InformationExpression> TYPED_CODEC = Identifier.CODEC.<MapCodec<? extends InformationExpression>>flatXmap(
            id -> SaturnRegistries.INFORMATION_EXPRESSION_TYPE.getOptional(id).map(DataResult::success)
                    .orElseGet(() -> DataResult.error(() -> "Unknown information expression type: " + id)),
            codec -> SaturnRegistries.INFORMATION_EXPRESSION_TYPE.getResourceKey(codec).map(ResourceKey::identifier)
                    .map(DataResult::success).orElseGet(() -> DataResult.error(() -> "Unregistered information expression codec"))
    ).dispatch("type", InformationExpression::codec, Function.identity());
    Codec<InformationExpression> CODEC = Codec.either(TYPED_CODEC, CONSTANT_CODEC).xmap(e -> e.map(Function.identity(), Function.identity()), Either::left);

    MapCodec<? extends InformationExpression> codec();

    ExpressionValue evaluate(InformationEvaluation context);

    /**
     * Include dependencies of all branches, including branches not selected at runtime.
     */
    Set<EntityValueGetter<?>> getters();

    default Set<Identifier> sourceFields() {
        Set<Identifier> result = new HashSet<>();
        this.getters().forEach(getter -> result.addAll(EntityValueGetters.sources(getter)));
        return Set.copyOf(result);
    }
}
