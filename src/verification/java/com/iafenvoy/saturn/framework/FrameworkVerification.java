package com.iafenvoy.saturn.framework;

import com.iafenvoy.saturn.api.AbilityHooks;
import com.iafenvoy.saturn.data.ability.Ability;
import com.iafenvoy.saturn.data.action.NoOpAction;
import com.iafenvoy.saturn.data.condition.builtin.entity.HasEquippedItemCondition;
import com.iafenvoy.saturn.data.condition.builtin.item.ItemAbilitiesItemCondition;
import com.iafenvoy.saturn.data.cost.*;
import com.iafenvoy.saturn.data.cost.context.CostContext;
import com.iafenvoy.saturn.data.timeline.TimelineContext;
import com.iafenvoy.saturn.data.timeline.TimelineJump;
import com.iafenvoy.saturn.data.timeline.TimelineState;
import com.iafenvoy.saturn.registry.SaturnRegistries;
import com.iafenvoy.saturn.runtime.resulting.Result;
import com.iafenvoy.saturn.runtime.resulting.failures.CostFailure;
import com.iafenvoy.saturn.screen.wheel.WheelConfigurationLayout;
import com.iafenvoy.saturn.screen.wheel.WheelGeometry;
import com.iafenvoy.saturn.data.Weighted;
import com.iafenvoy.saturn.util.formula.FormulaContext;
import com.iafenvoy.saturn.util.formula.number.Constant;
import com.mojang.serialization.MapCodec;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;
import net.minecraft.core.DefaultedRegistry;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

public final class FrameworkVerification {
    private static int checks;

    public static void main(String[] args) {
        timelines();
        defaults();
        componentAliases();
        equipmentConditionCodecs();
        hooks();
        wheelLayout();
        wheelRingHitTest();
        settlements();
        weightedEntries();
        System.out.println("Framework verification: " + checks + " checks passed");
    }

    private static void weightedEntries() {
        var codec = Weighted.codec(Codec.STRING);
        var context = FormulaContext.EMPTY.withRandom(RandomSource.create(12L));
        var legacy = codec.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                {"value":"legacy"}
                """)).getOrThrow();
        var encoded = codec.encodeStart(JsonOps.INSTANCE, legacy).getOrThrow().getAsJsonObject();
        check(encoded.get("value").getAsString().equals("legacy") && legacy.weight().evaluate(context) == 1.0,
                "legacy value retains its optional unit weight");
        var dynamic = codec.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                {"data":"contextual","weight":"bonus"}
                """)).getOrThrow();
        var complementary = codec.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                {"value":"other","weight":"1 - bonus"}
                """)).getOrThrow();
        var pool = List.of(dynamic, complementary);
        check(Weighted.select(pool, context.with("bonus", 0.0)).orElseThrow().equals("other"),
                "zero weight excludes a candidate");
        check(Weighted.select(pool, context.with("bonus", 1.0)).orElseThrow().equals("contextual"),
                "the same pool responds to the current context");
        var large = List.of(new Weighted<>("a", Double.MAX_VALUE), new Weighted<>("b", Double.MAX_VALUE));
        check(Weighted.select(large, context).isPresent(), "large weights do not overflow");
        var noWeight = List.of(new Weighted<>("a", 0), new Weighted<>("b", -1));
        check(Weighted.select(noWeight, context).isEmpty(), "a zero-total number distribution has no selection");
        check(java.util.stream.IntStream.range(0, 32)
                        .mapToObj(index -> Weighted.selectOrUniform(noWeight, context).orElseThrow())
                        .distinct().count() == 2, "zero-total actions sample uniformly");
    }

    private static void wheelLayout() {
        for (int[] size : new int[][]{{320, 240}, {426, 240}, {640, 360}, {200, 150}}) {
            WheelConfigurationLayout layout = WheelConfigurationLayout.of(size[0], size[1]);
            check(layout.bottom() - layout.top() >= 22, "wheel pool visible");
            check(layout.bottom() < layout.slotY(), "wheel pool separated from slots");
            check(layout.slotY(11) + 22 <= size[1] - 34, "wheel slots above button");
            for (int i = 0; i < 12; i++)
                check(layout.slotAt(layout.x(i) + 1, layout.slotY(i) + 1) == i, "wheel slot hit " + i);
            int scroll = layout.maximumScroll(200);
            check(scroll > 0, "wheel pool scrollable");
            check(layout.optionAt(layout.left() + 1, layout.top() - 1, scroll, 200) == -1, "wheel scissor clips hit");
            check(layout.optionAt(layout.left() + 23, layout.top() + 1, 0, 200) == -1, "wheel cell gap not clickable");
            check(layout.optionAt(layout.x(199) + 1, layout.top() + 199 / layout.columns() * 24 - scroll + 1, scroll, 200) == 199,
                    "wheel last row reachable");
        }
    }

    private static void wheelRingHitTest() {
        var ring = WheelGeometry.ring(200, 150, 0.5);
        check(ring.sectorAt(ring.centreX(), ring.centreY()) < 0, "ring hole has no sector");
        check(ring.sectorAt(ring.centreX() + ring.outerRadius() + 1, ring.centreY()) < 0, "outside the ring has no sector");
        for (int sector = 0; sector < WheelGeometry.SECTORS; sector++) {
            double angle = WheelGeometry.sectorCentre(sector);
            check(ring.sectorAt(ring.x(angle, ring.iconRadius()), ring.y(angle, ring.iconRadius())) == sector,
                    "scaled ring hit matches sector " + sector);
        }
    }

    private static void settlements() {
        List<String> calls = new ArrayList<>();
        CostPayment payment = CostPayment.of(CostContext.of(null, "verification"));
        check(payment.price(List.of(new VerificationCost("refused", calls, true),
                new VerificationCost("paid", calls, false))).isEmpty(), "bill prices both fees");
        CostPayment custom = CostPayment.of(CostContext.of(null, "verification"));
        check(custom.price(List.of(new VerificationCost("external", calls, false))).isEmpty(), "external fee prices");
        check(custom.beyondResources(), "external targets appear alongside resource costs");
        check(custom.quote().size() == 1 && calls.isEmpty(), "display never executes a transaction");
        CostPayment.Settlement settlement = payment.settle().orThrow();
        check(calls.equals(List.of("check:refused", "check:paid", "pay:refused", "pay:paid")), "both passes keep order");
        check(settlement.issues().equals(List.of(new CostPayment.DeductionIssue("script refused", CostFailure.SCRIPT_REJECTED))),
                "real failure is visible to callers");
        check(settlement.debits().size() == 1 && settlement.debits().getFirst().amount() == 1.0D, "known debit retained");
        check(payment.pay().orThrow().equals(settlement.debits()) && calls.size() == 4, "legacy projection never charges again");
    }

    private record VerificationCost(String id, List<String> calls, boolean refuse) implements Cost {
        @Override
        public Result<Transaction> prepare(CostContext context) {
            return Result.success(new CostTransaction(this.id.equals("external") ? (CostTarget) () -> "external"
                    : new CostTarget.Script(this.id, 0, null), 1.0D) {
                @Override
                protected Result<List<Debit>> perform(boolean simulate) {
                    VerificationCost.this.calls.add((simulate ? "check:" : "pay:") + VerificationCost.this.id);
                    if (simulate) return took(List.of());
                    if (VerificationCost.this.refuse) return refused(CostFailure.SCRIPT_REJECTED);
                    return took(Debit.of(this.target(), this.amount()));
                }

                @Override
                protected CostTransaction replacing(double amount) {
                    throw new UnsupportedOperationException();
                }
            });
        }

        @Override
        public MapCodec<? extends Cost> codec() {
            throw new UnsupportedOperationException();
        }
    }

    private static void timelines() {
        check(timeline(FormulaContext.EMPTY, 1).ticks(new Constant(20)) == 20, "timeline requires no host variable");
        check(timeline(FormulaContext.EMPTY.with("aura_tribulation_modifier", 0.5), 1).ticks(new Constant(20)) == 20,
                "host variable cannot implicitly scale a generic timeline");
        check(timeline(FormulaContext.EMPTY, 1.5).ticks(new Constant(20)) == 30, "explicit scale applies once");
        check(timeline(FormulaContext.EMPTY, 1.5).unscaledTicks(new Constant(20)) == 20, "deadline remains unscaled");
        check(timeline(FormulaContext.EMPTY, 0).ticks(new Constant(20)) == -1, "zero scale is invalid");
        check(timeline(FormulaContext.EMPTY, 1).ticks(new Constant(-1)) == -1, "negative duration is invalid");
        check(timeline(FormulaContext.EMPTY, Double.MAX_VALUE).ticks(new Constant(20)) == -1, "duration overflow is invalid");
    }

    private static TimelineContext timeline(FormulaContext formula, double scale) {
        return new TimelineContext(null, formula, 0, scale, 1, new TimelineState(), new TimelineJump());
    }

    private static void defaults() {
        long count = 0;
        for (Registry<?> registry : SaturnRegistries.all()) {
            if (!(registry instanceof DefaultedRegistry<?> defaulted)) continue;
            check(defaulted.getDefaultKey().getNamespace().equals("saturn"), "default namespace for " + registry.key().location());
            count++;
        }
        check(count == 24, "all defaulted registries checked");
        Registry.register(SaturnRegistries.ENTITY_ACTION_TYPE, ResourceLocation.parse("saturn:no_op"), NoOpAction.CODEC);
        check(SaturnRegistries.ENTITY_ACTION_TYPE.get(ResourceLocation.parse("verification:missing")) == NoOpAction.CODEC,
                "missing action has a real fallback");
        check(SaturnRegistries.ENTITY_ACTION_TYPE.byId(Integer.MAX_VALUE) == NoOpAction.CODEC, "unknown numeric id falls back");
        check(SaturnRegistries.TRIGGER_TYPE.getDefaultKey().equals(ResourceLocation.parse("saturn:tick")), "trigger default names a built-in type");
    }

    private static void componentAliases() {
        var registry = new MappedRegistry<DataComponentType<?>>(Registries.DATA_COMPONENT_TYPE, Lifecycle.stable());
        var canonical = ResourceLocation.parse("saturn:storage");
        var legacy = ResourceLocation.parse("mxt:storage");
        DataComponentType<Integer> component = DataComponentType.<Integer>builder().persistent(Codec.INT).build();
        Registry.register(registry, canonical, component);
        registry.addAlias(legacy, canonical);
        registry.freeze();

        var codec = registry.byNameCodec();
        var decoded = codec.parse(JsonOps.INSTANCE, JsonParser.parseString("\"mxt:storage\"")).getOrThrow();
        check(decoded == component, "legacy component ID decodes to the canonical instance");
        check(codec.encodeStart(JsonOps.INSTANCE, decoded).getOrThrow().getAsString().equals(canonical.toString()),
                "the component codec writes the canonical ID");
    }

    private static void equipmentConditionCodecs() {
        var equipment = HasEquippedItemCondition.CODEC.codec();
        check(equipment.parse(JsonOps.INSTANCE, JsonParser.parseString("{}")).getOrThrow().slots().isEmpty(),
                "omitting slots searches all equipment");
        var named = equipment.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                {"slots":["mainhand","curios:back_weapon","curios:missing"]}
                """)).getOrThrow();
        check(named.slots().equals(List.of("mainhand", "curios:back_weapon", "curios:missing")),
                "vanilla and namespaced slot names preserve their order");

        var abilities = ItemAbilitiesItemCondition.CODEC.codec();
        check(abilities.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                {"abilities":"#example:focus"}
                """)).getOrThrow().abilities().getFirst().right().isPresent(), "item ability condition accepts a tag");
        check(abilities.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                {"abilities":[]}
                """)).error().isPresent(), "item ability condition rejects an empty list");
    }

    private static void hooks() {
        ResourceLocation first = ResourceLocation.parse("verification:first");
        ResourceLocation second = ResourceLocation.parse("verification:second");
        List<Integer> callbacks = new ArrayList<>();
        AbilityHooks a = new FixtureHooks(2, true, 1, callbacks);
        AbilityHooks b = new FixtureHooks(3, false, 2, callbacks);
        try {
            AbilityHooks.register(first, a);
            AbilityHooks.register(second, b);
            check(AbilityHooks.get().damageMultiplier(null, null) == 6, "different owners' multipliers compose");
            check(!AbilityHooks.get().validate(null, null, FormulaContext.EMPTY), "any provider can deny an ability");
            check(!AbilityHooks.get().canUseItem(null, null), "any provider can deny an item");
            AbilityHooks.get().onCommitted(null, null);
            check(callbacks.equals(List.of(1, 2)), "all commit callbacks run in registration order");
            AbilityHooks.register(first, new FixtureHooks(4, true, 3, callbacks));
            check(AbilityHooks.get().damageMultiplier(null, null) == 12, "replacement affects only one owner");
            AbilityHooks.set(a);
            check(AbilityHooks.get().damageMultiplier(null, null) == 24, "legacy setter cannot replace named providers");
            AbilityHooks.set(null);
            check(AbilityHooks.get().damageMultiplier(null, null) == 12, "legacy removal preserves named providers");
            AbilityHooks.register(second, null);
            check(AbilityHooks.get().damageMultiplier(null, null) == 4, "one provider may be removed independently");
        } finally {
            AbilityHooks.set(null);
            AbilityHooks.register(first, null);
            AbilityHooks.register(second, null);
        }
        check(AbilityHooks.get().damageMultiplier(null, null) == 1, "no providers restores the default multiplier");
        check(AbilityHooks.get().canUseItem(null, null), "no providers restores default item access");
    }

    private record FixtureHooks(double multiplier, boolean allowed, int order,
                                List<Integer> callbacks) implements AbilityHooks {
        @Override
        public double damageMultiplier(LivingEntity actor, Holder<Ability> ability) {
            return this.multiplier;
        }

        @Override
        public boolean validate(Ability definition, Entity actor, FormulaContext context) {
            return this.allowed;
        }

        @Override
        public boolean canUseItem(LivingEntity entity, ItemStack stack) {
            return this.allowed;
        }

        @Override
        public void onCommitted(ServerPlayer player, Holder<Ability> ability) {
            this.callbacks.add(this.order);
        }
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
        checks++;
    }
}
