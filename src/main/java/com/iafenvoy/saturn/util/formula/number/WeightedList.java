package com.iafenvoy.saturn.util.formula.number;

import com.iafenvoy.saturn.data.Weighted;
import com.iafenvoy.saturn.util.formula.FormulaContext;
import com.iafenvoy.saturn.util.formula.FormulaVariables;
import com.iafenvoy.saturn.util.formula.NumberProvider;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;

import java.util.List;

/**
 * Evaluates the selected provider after drawing from the distribution in the current formula context.
 */
public final class WeightedList implements NumberProvider {
    public static final MapCodec<WeightedList> MAP_CODEC = Weighted.codec(CODEC).listOf().comapFlatMap(WeightedList::decode, WeightedList::distribution).fieldOf("distribution");
    private final List<Weighted<NumberProvider>> distribution;

    public WeightedList(List<Weighted<NumberProvider>> distribution) {
        if (distribution.isEmpty()) throw new IllegalArgumentException("Weighted list requires at least one entry");
        this.distribution = List.copyOf(distribution);
    }

    public List<Weighted<NumberProvider>> distribution() {
        return this.distribution;
    }

    // An empty distribution is a decode error, so a broken weight list is collected with every other load error
    // instead of aborting the load on its own.
    private static DataResult<WeightedList> decode(List<Weighted<NumberProvider>> distribution) {
        return distribution.isEmpty()
                ? DataResult.error(() -> "Weighted list requires at least one entry")
                : DataResult.success(new WeightedList(distribution));
    }

    @Override
    public double evaluate(FormulaContext context) {
        var selected = Weighted.select(this.distribution, context);
        if (selected.isEmpty()) {
            FormulaVariables.LOGGER.log("Number provider WeightedList has an invalid total weight; using 0");
            return 0.0D;
        }
        return selected.get().evaluate(context);
    }

    @Override
    public MapCodec<WeightedList> codec() {
        return MAP_CODEC;
    }
}
