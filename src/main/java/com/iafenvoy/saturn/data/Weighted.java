package com.iafenvoy.saturn.data;

import com.iafenvoy.saturn.util.formula.FormulaContext;
import com.iafenvoy.saturn.util.formula.NumberProvider;
import com.iafenvoy.saturn.util.formula.number.Constant;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.RandomSource;

import java.util.List;
import java.util.Optional;

/** A candidate and its relative weight, evaluated in the context of a draw. */
public record Weighted<T>(T value, NumberProvider weight) {
    private static final Constant UNIT_WEIGHT = new Constant(1);

    public Weighted(T value, int weight) {
        this(value, (double) weight);
    }

    public Weighted(T value, double weight) {
        this(value, new Constant(weight));
    }

    public static <T> Codec<Weighted<T>> codec(Codec<T> valueCodec) {
        return Codec.withAlternative(entryCodec(valueCodec, "value"), entryCodec(valueCodec, "data"));
    }

    private static <T> Codec<Weighted<T>> entryCodec(Codec<T> valueCodec, String field) {
        return RecordCodecBuilder.create(i -> i.group(
                valueCodec.fieldOf(field).forGetter(Weighted::value),
                NumberProvider.CODEC.optionalFieldOf("weight", UNIT_WEIGHT).forGetter(Weighted::weight)
        ).apply(i, Weighted::new));
    }

    public static <T> Optional<T> select(List<Weighted<T>> entries, FormulaContext context) {
        if (entries.isEmpty()) return Optional.empty();
        double[] weights = new double[entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            double weight = entries.get(i).weight().evaluate(context);
            if (weight > 0.0 && Double.isFinite(weight)) weights[i] = weight;
        }
        int index = pick(weights, context.random());
        return index < 0 ? Optional.empty() : Optional.of(entries.get(index).value());
    }

    public static <T> Optional<T> selectOrUniform(List<Weighted<T>> entries, FormulaContext context) {
        if (entries.isEmpty()) return Optional.empty();
        return select(entries, context)
                .or(() -> Optional.of(entries.get(context.random().nextInt(entries.size())).value()));
    }

    private static int pick(double[] weights, RandomSource random) {
        double max = 0.0;
        for (double weight : weights) max = Math.max(max, weight);
        if (max == 0.0) return -1;

        // Scale by the largest weight so the sum stays finite.
        double total = 0.0;
        for (double weight : weights) total += weight / max;
        double draw = random.nextDouble() * total;
        int lastPositive = -1;
        for (int i = 0; i < weights.length; i++) {
            if (weights[i] == 0.0) continue;
            lastPositive = i;
            draw -= weights[i] / max;
            if (draw < 0.0) return i;
        }
        return lastPositive;
    }
}
