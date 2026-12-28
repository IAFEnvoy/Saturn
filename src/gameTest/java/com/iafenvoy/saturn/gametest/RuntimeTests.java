package com.iafenvoy.saturn.gametest;

import net.minecraft.world.phys.Vec3;
import com.iafenvoy.saturn.runtime.movement.SafeMovement;
import com.google.common.collect.LinkedHashMultimap;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.iafenvoy.saturn.api.AbilityHooks;
import com.iafenvoy.saturn.api.HeldItems;
import com.iafenvoy.saturn.api.ItemUseCycle;
import com.iafenvoy.saturn.attachment.AbilityAttachment;
import com.iafenvoy.saturn.attachment.ResourceHolderAttachment;
import com.iafenvoy.saturn.data.ability.Ability;
import com.iafenvoy.saturn.data.ability.EntityAbilityGrant;
import com.iafenvoy.saturn.data.ability.target.SelfTargetSelector;
import com.iafenvoy.saturn.data.ability.TargetSelector;
import com.iafenvoy.saturn.data.ability.type.ActiveAbilityType;
import com.iafenvoy.saturn.data.ability.type.ChannelledAbilityType;
import com.iafenvoy.saturn.data.ability.type.EmptyAbilityType;
import com.iafenvoy.saturn.data.ability.type.TargetedAbilityType;
import com.iafenvoy.saturn.data.action.BiEntityAction;
import com.iafenvoy.saturn.data.action.EntityAction;
import com.iafenvoy.saturn.data.action.NoOpAction;
import com.iafenvoy.saturn.data.condition.AlwaysCondition;
import com.iafenvoy.saturn.data.condition.BiEntityCondition;
import com.iafenvoy.saturn.data.context.action.BiEntityActionContext;
import com.iafenvoy.saturn.data.context.action.EntityActionContext;
import com.iafenvoy.saturn.data.context.condition.BiEntityConditionContext;
import com.iafenvoy.saturn.data.cost.builtin.ItemCost;
import com.iafenvoy.saturn.data.cost.builtin.ResourceCost;
import com.iafenvoy.saturn.data.cost.context.CostContext;
import com.iafenvoy.saturn.data.cost.CostPayment;
import com.iafenvoy.saturn.data.milestone.Milestone;
import com.iafenvoy.saturn.data.milestone.MilestoneProgress;
import com.iafenvoy.saturn.data.resource.Resource;
import com.iafenvoy.saturn.data.storage.runtime.CastDeadline;
import com.iafenvoy.saturn.data.timeline.builtin.IdleEntry;
import com.iafenvoy.saturn.data.timeline.TimelineContext;
import com.iafenvoy.saturn.data.timeline.TimelineEntry;
import com.iafenvoy.saturn.data.timeline.TimelineRunner;
import com.iafenvoy.saturn.data.trigger.builtin.BuiltinTrigger;
import com.iafenvoy.saturn.data.trigger.TriggerContext;
import com.iafenvoy.saturn.data.trigger.TriggerSignal;
import com.iafenvoy.saturn.event.CollectAbilityGrantsEvent;
import com.iafenvoy.saturn.registry.SaturnAttachments;
import com.iafenvoy.saturn.registry.SaturnResourceKeys;
import com.iafenvoy.saturn.registry.cache.RegistryCaches;
import com.iafenvoy.saturn.runtime.ability.*;
import com.iafenvoy.saturn.runtime.hold.ItemUseCycles;
import com.iafenvoy.saturn.runtime.milestone.MilestoneService;
import com.iafenvoy.saturn.runtime.resource.ResourceService;
import com.iafenvoy.saturn.runtime.resource.ResourceTransactions;
import com.iafenvoy.saturn.runtime.resulting.failures.AbilityFailure;
import com.iafenvoy.saturn.runtime.resulting.failures.CostFailure;
import com.iafenvoy.saturn.runtime.resulting.Result;
import com.iafenvoy.saturn.runtime.task.TaskExecution;
import com.iafenvoy.saturn.runtime.task.TaskScheduler;
import com.iafenvoy.saturn.runtime.trigger.TriggerDispatcher;
import com.iafenvoy.saturn.runtime.trigger.TriggerLifecycleEvents;
import com.iafenvoy.saturn.runtime.trigger.TriggerSubscription;
import com.iafenvoy.saturn.Saturn;
import com.iafenvoy.saturn.util.formula.FormulaContext;
import com.iafenvoy.saturn.util.formula.number.Constant;
import com.iafenvoy.saturn.util.matcher.builtin.ItemEntry;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;
import com.mojang.serialization.MapCodec;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.level.Level;
import net.minecraft.world.SimpleContainer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.gametest.GameTestHooks;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import java.util.UUID;

public final class RuntimeTests {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Saturn.MOD_ID);
    private static final DeferredItem<Item> OVERRIDING_ITEM = ITEMS.registerItem("game_test_use_cycle", properties -> new Item(properties) {
        @Override
        public int getUseDuration(@NonNull ItemStack stack, @NonNull LivingEntity entity) {
            return 0;
        }

        @Override
        public @NonNull ItemUseAnimation getUseAnimation(@NonNull ItemStack stack) {
            return ItemUseAnimation.NONE;
        }

        @Override
        public @NonNull ItemStack finishUsingItem(@NonNull ItemStack stack, @NonNull Level level, @NonNull LivingEntity entity) {
            return stack;
        }
    });

    private RuntimeTests() {
    }

    public static void register(IEventBus bus) {
        if (!GameTestHooks.isGametestEnabled()) return;
        ITEMS.register(bus);
        Map<String, Consumer<GameTestHelper>> tests = Map.ofEntries(
                Map.entry("resource_bounds", RuntimeTests::resourceBounds),
                Map.entry("registry_cache_startup", RuntimeTests::registryCacheStartup),
                Map.entry("resource_fractional_floor", RuntimeTests::resourceFractionalFloor),
                Map.entry("exact_payment", RuntimeTests::exactPayment),
                Map.entry("exact_multiple_accounts", RuntimeTests::exactMultipleAccounts),
                Map.entry("exact_unsupported_channel", RuntimeTests::exactUnsupportedChannel),
                Map.entry("safe_movement", RuntimeTests::safeMovement),
                Map.entry("held_item_cost", RuntimeTests::heldItemCost),
                Map.entry("trigger_replacement", RuntimeTests::triggerReplacement),
                Map.entry("trigger_owner_leave", RuntimeTests::triggerOwnerLeave),
                Map.entry("cast_context", RuntimeTests::castContext),
                Map.entry("equipment_state", RuntimeTests::equipmentState),
                Map.entry("channel_lifecycle", RuntimeTests::channelLifecycle),
                Map.entry("target_selection", RuntimeTests::targetSelection),
                Map.entry("task_scheduler", RuntimeTests::taskScheduler),
                Map.entry("milestones", RuntimeTests::milestones),
                Map.entry("entity_ability_grants", RuntimeTests::entityAbilityGrants),
                Map.entry("timeline_runner", RuntimeTests::timelineRunner),
                Map.entry("timeline_budget", RuntimeTests::timelineBudget),
                Map.entry("item_stack_use", RuntimeTests::itemStackUse),
                Map.entry("item_stack_overrides", RuntimeTests::itemStackOverrides));
        DeferredRegister<Consumer<GameTestHelper>> functions = DeferredRegister.create(Registries.TEST_FUNCTION, Saturn.MOD_ID);
        tests.forEach((name, test) -> functions.register("runtime/" + name, () -> test));
        functions.register(bus);
        bus.addListener((RegisterGameTestsEvent event) -> tests.forEach((name, test) -> {
            Identifier id = id("runtime/" + name);
            Holder<TestEnvironmentDefinition<?>> environment = event.registerEnvironment(id, new TestEnvironmentDefinition.AllOf(List.of()));
            event.registerTest(id, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, id),
                    new TestData<>(environment, id("gametest/empty"), 200, 0, true)));
        }));
    }

    private static void registryCacheStartup(GameTestHelper helper) {
        helper.assertTrue(!SaturnGameTests.publishedBeforeServer,
                "world loading did not publish a cache before the server took ownership");
        var names = RegistryCaches.RESOURCE_NAMES;
        var registry = helper.getLevel().registryAccess().lookupOrThrow(SaturnResourceKeys.RESOURCE);
        helper.assertTrue(registry.listElements().allMatch(holder ->
                        names.get(names.exactName(holder.key().identifier())) == holder),
                "the index contains the active registry's holders");
        var attributes = helper.getLevel().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ATTRIBUTE);
        var health = attributes.getOrThrow(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH.unwrapKey().orElseThrow());
        helper.assertTrue(RegistryCaches.ATTRIBUTE_NAMES.get("minecraft_max_health") == health,
                "a nonempty index uses the active registry");
        helper.succeed();
    }

    private static void resourceBounds(GameTestHelper helper) {
        Holder<Resource> resource = resource();
        FormulaContext formula = FormulaContext.of(helper.getLevel());
        ResourceHolderAttachment source = new ResourceHolderAttachment();
        ResourceHolderAttachment target = new ResourceHolderAttachment();
        ResourceService.initialize(source, resource, formula);
        helper.assertValueEqual(source.audit(resource).lastChangedTick(), -1L, "initialization does not flash the HUD");
        ResourceService.change(source, resource, 0.5D, formula);
        helper.assertValueEqual(source.audit(resource).lastChangedTick(), helper.getLevel().getGameTime(), "credit records the current tick");
        Result<Map<Identifier, Double>> tooLarge = ResourceTransactions.tryConsume(source, ResourceTransactions.Evaluation.of(Map.of(resource, 4.0D)), formula, false);
        helper.assertTrue(tooLarge.getFailure().isPresent(), "cannot spend the reserved floor");
        ResourceService.Result moved = ResourceService.transfer(source, target, resource, 10.0D, formula, formula);
        helper.assertValueEqual(moved.applied(), 3.5D, "transfer reports the actual movement");
        helper.assertValueEqual(source.get(resource), 5.0D, "source floor is preserved");
        helper.assertValueEqual(target.get(resource), 11.5D, "target only receives the source debit");
        helper.succeed();
    }

    private static void exactPayment(GameTestHelper helper) {
        FormulaContext formula = FormulaContext.of(helper.getLevel());
        Holder<Resource> resource = resource();
        ResourceHolderAttachment account = new ResourceHolderAttachment();
        ResourceService.initialize(account, resource, formula);
        CostContext context = CostContext.account(account, null, formula, "test");
        ResourceCost fee = new ResourceCost(resource, new Constant(2.0D));
        CostPayment refused = CostPayment.of(context);
        refused.price(List.of(fee, fee));
        helper.assertTrue(refused.settleExact().getFailure().isPresent(), "shared draft sees the cumulative demand");
        helper.assertValueEqual(account.get(resource), 8.0D, "failed strict payment writes nothing");

        CostPayment paid = CostPayment.of(context);
        paid.price(List.of(fee, new ResourceCost(resource, new Constant(1.0D))));
        helper.assertValueEqual(paid.quote().size(), 2, "quote lists both fees in order");
        helper.assertValueEqual(account.get(resource), 8.0D, "quote does not charge the account");
        helper.assertValueEqual(paid.simulateExact().orThrow().debits().size(), 2, "preview returns the complete bill");
        helper.assertValueEqual(account.get(resource), 8.0D, "preview writes nothing");
        paid.settleExact().orThrow();
        paid.settleExact().orThrow();
        paid.pay().orThrow();
        helper.assertValueEqual(account.get(resource), 5.0D, "one debit from the live account");
        helper.succeed();
    }

    private static void triggerReplacement(GameTestHelper helper) {
        UUID owner = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        Identifier signal = id("runtime_test");
        BuiltinTrigger trigger = new BuiltinTrigger(signal);
        AtomicInteger called = new AtomicInteger();
        try {
            TriggerSubscription next = new TriggerSubscription(owner, "test", "once", trigger, ignored -> true,
                    ignored -> called.incrementAndGet(), true);
            TriggerDispatcher.register(new TriggerSubscription(owner, "test", "once", trigger, ignored -> true,
                    ignored -> TriggerDispatcher.register(next), true));
            helper.assertTrue(!TriggerDispatcher.hasListener(other, signal), "a different owner has no work");
            TriggerDispatcher.publishTo(owner, signal, new TriggerContext(), 0);
            helper.assertTrue(TriggerDispatcher.hasSubscription(owner, "test", "once"), "replacement survives");
            TriggerDispatcher.publishTo(owner, signal, new TriggerContext(), 1);
            helper.assertValueEqual(called.get(), 1, "replacement fires on the next publication");
            TriggerDispatcher.register(new TriggerSubscription(owner, "test", "remove", trigger, ignored -> true,
                    ignored -> TriggerDispatcher.unregister(owner, "test", "once"), true));
            TriggerDispatcher.register(new TriggerSubscription(owner, "test", "once", trigger, ignored -> true,
                    ignored -> called.incrementAndGet(), true));
            TriggerDispatcher.publishTo(owner, signal, new TriggerContext(), 2);
            helper.assertValueEqual(called.get(), 1, "a removed entry in the iteration snapshot stays removed");
            helper.succeed();
        } finally {
            TriggerDispatcher.clearOwner(owner);
        }
    }

    private static void castContext(GameTestHelper helper) {
        LivingEntity actor = helper.spawn(EntityType.PIG, new BlockPos(0, 1, 0));
        LivingEntity target = helper.spawn(EntityType.PIG, new BlockPos(1, 1, 0));
        AtomicInteger commits = new AtomicInteger();
        EntityAction action = new EntityAction() {
            @Override
            public @NonNull MapCodec<? extends EntityAction> codec() {
                return NoOpAction.INSTANCE.codec();
            }

            @Override
            public void execute(@NonNull EntityActionContext context) {
                helper.assertValueEqual(context.formula().explicit("test_damage"), 7.0D, "event values survive the cast");
                helper.assertTrue(context.formula().target() == target, "original target survives the cast");
                commits.incrementAndGet();
            }
        };
        ActiveAbilityType type = new ActiveAbilityType(action, SelfTargetSelector.INSTANCE, AlwaysCondition.INSTANCE, NoOpAction.INSTANCE, new Constant(0.0D));
        Holder<Ability> ability = Holder.direct(new Ability(type, List.of(), new Constant(3.0D), Optional.empty(), Optional.empty(), AlwaysCondition.INSTANCE, false));
        AbilityAttachment abilities = new AbilityAttachment();
        ResourceHolderAttachment resources = new ResourceHolderAttachment();
        abilities.grant(ability, id("runtime_test"));
        long start = helper.getLevel().getGameTime();
        FormulaContext initial = FormulaContext.of(actor, Map.of("test_damage", 7.0D)).withTarget(target);
        helper.assertTrue(AbilityService.use(ability, actor, abilities, resources, start, initial).orThrow().casting(), "cast starts");
        helper.assertValueEqual(AbilityService.use(ability, actor, abilities, resources, start + 1L, FormulaContext.of(actor))
                .getFailure().orElseThrow(), AbilityFailure.ALREADY_CASTING, "repeated signals leave the deadline alone");
        CastDeadline cast = AbilityStorage.get(abilities, ability, CastDeadline.class).orElseThrow();
        JsonElement saved = CastDeadline.CODEC.codec().encodeStart(JsonOps.INSTANCE, cast).getOrThrow();
        CastDeadline restored = CastDeadline.CODEC.codec().parse(JsonOps.INSTANCE, saved).getOrThrow();
        AbilityStorage.put(abilities, ability, restored, start);
        helper.assertValueEqual(Math.round(restored.endsAt()), start + 3L, "original deadline survives codec round-trip");
        AbilityService.finishCast(ability, actor, abilities, resources, start + 3L, FormulaContext.of(actor)).orThrow();
        helper.assertValueEqual(commits.get(), 1, "cast commits once");
        helper.succeed();
    }

    private static void targetSelection(GameTestHelper helper) {
        LivingEntity actor = helper.spawn(EntityType.PIG, new BlockPos(0, 1, 0));
        LivingEntity target = helper.spawn(EntityType.PIG, new BlockPos(1, 1, 0));
        AtomicInteger selects = new AtomicInteger(), checks = new AtomicInteger(), hits = new AtomicInteger();
        TargetSelector selector = new TargetSelector() {
            @Override
            public MapCodec<? extends TargetSelector> codec() {
                return SelfTargetSelector.CODEC;
            }

            @Override
            public Stream<Entity> select(Entity from, FormulaContext formula) {
                return selects.incrementAndGet() == 1 ? Stream.of(target) : Stream.empty();
            }
        };
        BiEntityCondition condition = new BiEntityCondition() {
            @Override
            public @NonNull MapCodec<? extends BiEntityCondition> codec() {
                return AlwaysCondition.INSTANCE.codec();
            }

            @Override
            public boolean test(@NonNull BiEntityConditionContext context) {
                return checks.incrementAndGet() == 1;
            }
        };
        BiEntityAction action = new BiEntityAction() {
            @Override
            public @NonNull MapCodec<? extends BiEntityAction> codec() {
                return NoOpAction.INSTANCE.codec();
            }

            @Override
            public void execute(@NonNull BiEntityActionContext context) {
                if (context.target() == target) hits.incrementAndGet();
            }
        };
        Constant zero = new Constant(0.0D);
        Holder<Ability> payload = Holder.direct(new Ability(new ActiveAbilityType(NoOpAction.INSTANCE, SelfTargetSelector.INSTANCE, condition, action, zero),
                List.of(), zero, Optional.empty(), Optional.empty(), AlwaysCondition.INSTANCE, false));
        Holder<Ability> ability = Holder.direct(new Ability(new TargetedAbilityType(selector, payload, zero),
                List.of(), zero, Optional.empty(), Optional.empty(), AlwaysCondition.INSTANCE, false));
        AbilityAttachment abilities = new AbilityAttachment();
        abilities.grant(ability, id("runtime_test"));
        AbilityService.use(ability, actor, abilities, new ResourceHolderAttachment(), helper.getLevel().getGameTime(), FormulaContext.of(actor)).orThrow();
        helper.assertValueEqual(List.of(selects.get(), checks.get(), hits.get()), List.of(1, 1, 1), "selected target and predicate are evaluated once");
        helper.succeed();
    }

    private static void timelineRunner(GameTestHelper helper) {
        LivingEntity actor = helper.spawn(EntityType.PIG, new BlockPos(0, 1, 0));
        FormulaContext formula = FormulaContext.of(actor);
        List<TimelineEntry> entries = List.of(new IdleEntry(new Constant(2.0D)));
        TimelineRunner runner = new TimelineRunner(entries);
        helper.assertValueEqual(runner.tick(actor, formula, 10, 1.0D, 1), TimelineRunner.Status.RUNNING, "first wait tick");
        helper.assertTrue(runner.pause(), "pauses the wait");
        JsonElement snapshot = TimelineRunner.Snapshot.CODEC.encodeStart(JsonOps.INSTANCE, runner.snapshot()).getOrThrow();
        TimelineRunner restored = new TimelineRunner(entries, TimelineRunner.Snapshot.CODEC.parse(JsonOps.INSTANCE, snapshot).getOrThrow());
        helper.assertValueEqual(restored.tick(actor, formula, 11, 1.0D, 1), TimelineRunner.Status.PAUSED, "paused state survives persistence");
        restored.resume();
        helper.assertValueEqual(restored.tick(actor, formula, 10, 1.0D, 1), TimelineRunner.Status.RUNNING, "same tick cannot consume twice");
        helper.assertValueEqual(restored.tick(actor, formula, 12, 1.0D, 1), TimelineRunner.Status.COMPLETED, "saved countdown completes");
        helper.succeed();
    }

    private static void itemStackUse(GameTestHelper helper) {
        verifyItemStackUse(helper, new ItemStack(Items.STICK));
    }

    private static void verifyItemStackUse(GameTestHelper helper, ItemStack stack) {
        LivingEntity actor = helper.spawn(EntityType.PIG, new BlockPos(0, 1, 0));
        actor.setItemInHand(InteractionHand.MAIN_HAND, stack);
        ItemUseCycle cycle = new ItemUseCycle() {
            @Override
            public Identifier id() {
                return RuntimeTests.id("runtime_test");
            }

            @Override
            public int durationTicks() {
                return 8;
            }

            @Override
            public ItemUseAnimation animation() {
                return ItemUseAnimation.EAT;
            }

            @Override
            public ItemStack finish(Level level, LivingEntity holder, ItemStack original) {
                return new ItemStack(Items.BOWL);
            }
        };
        try {
            helper.assertTrue(ItemUseCycles.prepare(actor, stack, cycle), "fallback session prepared");
            helper.assertValueEqual(stack.getUseDuration(actor), 8, "duration from the ItemStack boundary");
            helper.assertValueEqual(stack.getUseAnimation(), ItemUseAnimation.EAT, "animation from the ItemStack boundary");
            actor.startUsingItem(InteractionHand.MAIN_HAND);
            helper.assertTrue(stack.finishUsingItem(helper.getLevel(), actor).is(Items.BOWL), "item stack completion runs fallback");
            helper.succeed();
        } finally {
            actor.stopUsingItem();
            ItemUseCycles.close(actor);
        }
    }

    private static void resourceFractionalFloor(GameTestHelper helper) {
        FormulaContext formula = FormulaContext.of(helper.getLevel());
        Holder<Resource> resource = Holder.direct(new Resource(new Constant(0.3D), new Constant(0.1D), new Constant(1.0D), Optional.empty(), 0, List.of()));
        ResourceHolderAttachment balance = new ResourceHolderAttachment();
        ResourceService.initialize(balance, resource, formula);
        ResourceTransactions.Evaluation demand = ResourceTransactions.Evaluation.of(Map.of(resource, 0.2D));
        ResourceTransactions.tryConsume(balance, demand, formula, true).orThrow();
        helper.assertValueEqual(balance.get(resource), 0.3D, "simulation preserves the fractional balance");
        ResourceTransactions.tryConsume(balance, demand, formula, false).orThrow();
        helper.assertValueEqual(balance.get(resource), 0.1D, "rounding at the floor does not reject a valid cost");
        helper.assertValueEqual(balance.audit(resource).lastChangedTick(), helper.getLevel().getGameTime(), "deduction updates the HUD clock");
        helper.assertTrue(ResourceTransactions.tryConsume(balance, demand, formula, false).getFailure().isPresent(), "the reserved balance cannot be debited");
        helper.succeed();
    }

    private static void exactMultipleAccounts(GameTestHelper helper) {
        FormulaContext formula = FormulaContext.of(helper.getLevel());
        Holder<Resource> resource = resource();
        ResourceHolderAttachment left = new ResourceHolderAttachment();
        ResourceHolderAttachment right = new ResourceHolderAttachment();
        ResourceService.set(left, resource, 8.0D, formula);
        ResourceService.set(right, resource, 6.0D, formula);
        CostContext leftContext = CostContext.account(left, null, formula, "left");
        CostContext rightContext = CostContext.account(right, null, formula, "right");
        ResourceCost two = new ResourceCost(resource, new Constant(2.0D));
        CostPayment payment = CostPayment.of(leftContext);
        payment.price(List.of(two));
        payment.price(List.of(two), rightContext);
        helper.assertTrue(payment.settleExact().getFailure().isPresent(), "a refusal in the second account cancels the whole bill");
        helper.assertValueEqual(left.get(resource), 8.0D, "first account was not charged");
        helper.assertValueEqual(right.get(resource), 6.0D, "second account was not charged");
        ResourceService.change(right, resource, 1.0D, formula);
        payment.settleExact().orThrow();
        helper.assertValueEqual(left.get(resource), 6.0D, "first account commits after refill");
        helper.assertValueEqual(right.get(resource), 5.0D, "second account commits after refill");
        helper.succeed();
    }

    private static void exactUnsupportedChannel(GameTestHelper helper) {
        FormulaContext formula = FormulaContext.of(helper.getLevel());
        Holder<Resource> resource = resource();
        ResourceHolderAttachment account = new ResourceHolderAttachment();
        ResourceService.initialize(account, resource, formula);
        SimpleContainer items = new SimpleContainer(new ItemStack(Items.STICK));
        CostPayment payment = CostPayment.of(CostContext.account(account, null, formula, "strict_item").withItemTarget(items));
        ItemCost itemCost = new ItemCost(List.of(new ItemEntry(Items.STICK)), new Constant(1.0D));
        payment.price(List.of(new ResourceCost(resource, new Constant(1.0D)), itemCost));
        helper.assertValueEqual(payment.simulateExact().getFailure().orElseThrow(), CostFailure.EXACT_UNSUPPORTED, "strict preview rejects item channels");
        helper.assertValueEqual(payment.settleExact().getFailure().orElseThrow(), CostFailure.EXACT_UNSUPPORTED, "strict commit rejects item channels");
        helper.assertValueEqual(account.get(resource), 8.0D, "strict refusal preserves resources");
        helper.assertValueEqual(items.getItem(0).getCount(), 1, "strict refusal preserves items");
        payment.pay().orThrow();
        helper.assertValueEqual(account.get(resource), 7.0D, "existing payment supports mixed costs");
        helper.assertTrue(items.getItem(0).isEmpty(), "existing payment debits the item");
        helper.succeed();
    }

    private static void safeMovement(GameTestHelper helper) {
        var mob = helper.spawn(EntityType.PIG, new BlockPos(0, 1, 0));
        var start = mob.position();
        var step = new Vec3(0.125D, 0, 0);
        helper.assertTrue(!SafeMovement.move(mob, new Vec3(65, 0, 0), false, false, pos -> true),
                "reject excessive distance");
        helper.assertTrue(!SafeMovement.move(mob, step, false, false, pos -> false),
                "respect the destination permission");
        helper.assertTrue(mob.position().equals(start), "rejected movement keeps the initial position");
        helper.assertTrue(SafeMovement.move(mob, step, false, false, pos -> true), "move through clear space");
        helper.assertTrue(mob.position().distanceToSqr(start.add(step)) < 1.0E-8D, "arrive at the requested position");
        helper.succeed();
    }

    private static void heldItemCost(GameTestHelper helper) {
        var holder = helper.spawn(EntityType.PIG, new BlockPos(0, 1, 0));
        var main = InteractionHand.MAIN_HAND;
        var off = InteractionHand.OFF_HAND;
        var plain = HeldItems.unmodified(Items.STICK);
        var exact = HeldItems.exactly(2, plain);
        helper.assertTrue(HeldItems.matches(holder, main, ItemStack::isEmpty), "empty-hand requirement");
        holder.setItemInHand(off, new ItemStack(Items.STICK, 2));
        helper.assertValueEqual(HeldItems.cost(holder, main, 2, exact).execute(false).getFailure().orElseThrow(),
                CostFailure.MISSING_ITEM, "main hand fee cannot use off hand");
        holder.setItemInHand(main, new ItemStack(Items.STICK, 3));
        helper.assertTrue(!HeldItems.matches(holder, main, exact), "exact count rejects a surplus");
        helper.assertValueEqual(HeldItems.cost(holder, main, 4, plain).execute(false).getFailure().orElseThrow(),
                CostFailure.MISSING_ITEM, "insufficient count refuses without a partial charge");
        helper.assertValueEqual(holder.getMainHandItem().getCount(), 3, "insufficient count preserves the stack");

        var checked = HeldItems.cost(holder, off, 2, exact);
        helper.assertTrue(checked.execute(true).orThrow().isEmpty(), "preview produces no debit");
        helper.assertValueEqual(holder.getOffhandItem().getCount(), 2, "preview leaves the stack intact");
        ItemStack named = new ItemStack(Items.STICK, 2);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Sample"));
        holder.setItemInHand(off, named);
        helper.assertValueEqual(checked.execute(false).getFailure().orElseThrow(), CostFailure.MISSING_ITEM,
                "commit checks the replacement stack's components");
        helper.assertValueEqual(named.getCount(), 2, "component mismatch preserves the replacement");

        var same = HeldItems.sameComponents(named);
        helper.assertTrue(!HeldItems.matches(holder, main, same), "sample matcher checks effective components");
        var fee = HeldItems.cost(holder, off, 1, same);
        var debits = fee.execute(false).orThrow();
        helper.assertValueEqual(debits.getFirst().items().getFirst().getCount(), 1, "debit records the fee count");
        helper.assertTrue(same.test(debits.getFirst().items().getFirst()), "debit records the consumed components");
        fee.execute(false).orThrow();
        helper.assertValueEqual(named.getCount(), 1, "retrying the same transaction does not charge twice");
        helper.assertValueEqual(holder.getMainHandItem().getCount(), 3, "off hand fee leaves main hand intact");
        HeldItems.cost(holder, off, 1, same).execute(false).orThrow();
        helper.assertTrue(HeldItems.matches(holder, off, ItemStack::isEmpty), "full charge empties the specified hand");
        helper.succeed();
    }

    private static void triggerOwnerLeave(GameTestHelper helper) {
        Pig leaving = helper.spawn(EntityType.PIG, new BlockPos(0, 1, 0));
        Pig remaining = helper.spawn(EntityType.PIG, new BlockPos(1, 1, 0));
        BuiltinTrigger trigger = new BuiltinTrigger(id("owner_leave"));
        for (LivingEntity actor : List.of(leaving, remaining))
            TriggerDispatcher.register(new TriggerSubscription(actor.getUUID(), "test", "listener", trigger, ignored -> true, ignored -> {
            }, false));
        try {
            TriggerLifecycleEvents.onEntityLeave(new EntityLeaveLevelEvent(leaving, helper.getLevel()));
            helper.assertTrue(!TriggerDispatcher.hasListener(leaving.getUUID(), trigger.signalType()), "server departure removes the correct owner");
            helper.assertTrue(TriggerDispatcher.hasListener(remaining.getUUID(), trigger.signalType()), "other owners stay registered");
            helper.succeed();
        } finally {
            TriggerDispatcher.clearOwner(leaving.getUUID());
            TriggerDispatcher.clearOwner(remaining.getUUID());
        }
    }

    private static void equipmentState(GameTestHelper helper) {
        LivingEntity actor = helper.spawn(EntityType.PIG, new BlockPos(0, 1, 0));
        Constant zero = new Constant(0.0D);
        ActiveAbilityType type = new ActiveAbilityType(NoOpAction.INSTANCE, SelfTargetSelector.INSTANCE, AlwaysCondition.INSTANCE, NoOpAction.INSTANCE, zero);
        Holder<Ability> ability = Holder.direct(new Ability(type, List.of(), zero, Optional.empty(), Optional.empty(), AlwaysCondition.INSTANCE, false));
        Identifier provider = id("test_equipment");
        AbilityHookRegistry.register(provider, new AbilityHooks() {
            @Override
            public List<Holder<Ability>> itemAbilities(LivingEntity entity, ItemStack stack) {
                return entity == actor && (stack.is(Items.STICK) || stack.is(Items.BLAZE_ROD)) ? List.of(ability) : List.of();
            }
        });
        try {
            ItemStack stick = new ItemStack(Items.STICK);
            ItemStack stack = new ItemStack(Items.STICK, 2);
            ItemStack rod = new ItemStack(Items.BLAZE_ROD);
            AbilityAttachment abilities = actor.getData(SaturnAttachments.ABILITY_HOLDER);
            AbilityEventBridge.onEquipmentChange(new LivingEquipmentChangeEvent(actor, EquipmentSlot.MAINHAND, ItemStack.EMPTY, stick));
            long now = helper.getLevel().getGameTime();
            CastDeadline pending = new CastDeadline(now + 3L);
            AbilityStorage.put(abilities, ability, pending, now);
            AbilityEventBridge.onEquipmentChange(new LivingEquipmentChangeEvent(actor, EquipmentSlot.MAINHAND, stick, stack));
            helper.assertTrue(AbilityStorage.get(abilities, ability, CastDeadline.class).orElseThrow() == pending, "same source preserves cast state");
            AbilityEventBridge.onEquipmentChange(new LivingEquipmentChangeEvent(actor, EquipmentSlot.MAINHAND, stack, rod));
            helper.assertTrue(AbilityStorage.get(abilities, ability, CastDeadline.class).orElseThrow() == pending, "shared grant survives a change of source");
            AbilityEventBridge.onEquipmentChange(new LivingEquipmentChangeEvent(actor, EquipmentSlot.MAINHAND, rod, ItemStack.EMPTY));
            helper.assertTrue(!abilities.has(ability) && !AbilityStorage.hasCast(abilities, ability), "last source removal clears pending cast");
            helper.succeed();
        } finally {
            AbilityHookRegistry.register(provider, AbilityHooks.NONE);
        }
    }

    private static void channelLifecycle(GameTestHelper helper) {
        LivingEntity actor = helper.spawn(EntityType.PIG, new BlockPos(0, 1, 0));
        Constant zero = new Constant(0.0D);
        Ability.Interruption policy = new Ability.Interruption(false, true, true);
        JsonElement encodedPolicy = Ability.Interruption.CODEC.encodeStart(JsonOps.INSTANCE, policy).getOrThrow();
        helper.assertValueEqual(Ability.Interruption.CODEC.parse(JsonOps.INSTANCE, encodedPolicy).getOrThrow(), policy, "interruption policy round-trips");
        ChannelledAbilityType channel = new ChannelledAbilityType(new Constant(5.0D), List.of(), NoOpAction.INSTANCE, SelfTargetSelector.INSTANCE,
                AlwaysCondition.INSTANCE, NoOpAction.INSTANCE, new Constant(20.0D));
        Holder<Ability> normal = Holder.direct(new Ability(channel, List.of(), zero, Optional.empty(), Optional.empty(), AlwaysCondition.INSTANCE, false));
        Holder<Ability> persistent = Holder.direct(new Ability(channel, List.of(), zero, Optional.empty(), Optional.empty(), AlwaysCondition.INSTANCE, false,
                policy));
        AbilityAttachment abilities = actor.getData(SaturnAttachments.ABILITY_HOLDER);
        abilities.grant(normal, id("test_channel"));
        abilities.grant(persistent, id("test_channel"));
        AbilityActivationService.activate(actor, normal, null).orThrow();
        helper.assertTrue(AbilityActivationService.state(actor, normal).getAsBoolean(), "channel reports running");
        AbilityActivationService.activate(actor, normal, null).orThrow();
        helper.assertTrue(!AbilityActivationService.state(actor, normal).getAsBoolean(), "a second press stops despite cooldown");
        abilities.setChannelledAbility(normal);
        LivingDeathEvent death = new LivingDeathEvent(actor, actor.damageSources().generic());
        AbilityEventBridge.onDeathCleanup(death);
        helper.assertTrue(abilities.channelledAbility().isEmpty(), "default policy stops a channel at death");
        AbilityActivationService.activate(actor, persistent, null).orThrow();
        AbilityEventBridge.onDeathCleanup(death);
        helper.assertTrue(AbilityActivationService.state(actor, persistent).getAsBoolean(), "policy can preserve a channel");
        actor.removeData(SaturnAttachments.ABILITY_HOLDER);
        helper.succeed();
    }

    private static void timelineBudget(GameTestHelper helper) {
        LivingEntity actor = helper.spawn(EntityType.PIG, new BlockPos(0, 1, 0));
        FormulaContext formula = FormulaContext.of(actor);
        AtomicInteger visits = new AtomicInteger();
        TimelineEntry looping = new TimelineEntry() {
            @Override
            public MapCodec<? extends TimelineEntry> codec() {
                return IdleEntry.CODEC;
            }

            @Override
            public Outcome consume(TimelineContext context) {
                visits.incrementAndGet();
                context.jump().to(0);
                return Outcome.FINISHED;
            }
        };
        TimelineRunner runner = new TimelineRunner(List.of(looping));
        runner.tick(actor, formula, 10, 1.0D, 3);
        runner.tick(actor, formula, 10, 1.0D, 3);
        helper.assertValueEqual(visits.get(), 3, "a looping branch respects one budget per tick");
        runner.tick(actor, formula, 11, 1.0D, 2);
        helper.assertValueEqual(visits.get(), 5, "bounded execution resumes next tick");
        helper.assertTrue(runner.cancel(), "running branch can be cancelled");
        helper.assertValueEqual(runner.tick(actor, formula, 12, 1.0D, 3), TimelineRunner.Status.CANCELLED, "cancelled runner never executes again");
        helper.succeed();
    }

    private static void itemStackOverrides(GameTestHelper helper) {
        verifyItemStackUse(helper, new ItemStack(OVERRIDING_ITEM.get()));
    }

    private static Holder<Resource> resource() {
        return Holder.direct(new Resource(new Constant(8.0D), new Constant(5.0D), new Constant(20.0D), Optional.empty(), 0xffffff, List.of()));
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Saturn.MOD_ID, path);
    }

    public static void taskScheduler(GameTestHelper helper) {
        TaskScheduler scheduler = new TaskScheduler();
        Identifier movement = Identifier.fromNamespaceAndPath("saturn", "movement");
        Identifier patrol = Identifier.fromNamespaceAndPath("saturn", "patrol");
        Identifier defend = Identifier.fromNamespaceAndPath("saturn", "defend");
        List<String> calls = new ArrayList<>();
        AtomicInteger ready = new AtomicInteger();
        helper.assertTrue(scheduler.submit(new TaskScheduler.Task(patrol, movement, 10, true, true, 5, 0), new TaskExecution() {
            @Override
            public Step tick(long gameTime) {
                calls.add("patrol");
                return Step.RUNNING;
            }

            @Override
            public void started(boolean resuming) {
                calls.add(resuming ? "resume" : "start");
            }

            @Override
            public void paused() {
                calls.add("pause");
            }

            @Override
            public void stopped(End reason) {
                calls.add(reason.name());
            }
        }, 10), "patrol accepted");
        TaskScheduler.Task reaction = new TaskScheduler.Task(defend, movement, 1, true, false, 0, 4);
        helper.assertTrue(scheduler.submit(reaction, new TaskExecution() {
            @Override
            public boolean ready() {
                return ready.get() != 0;
            }

            @Override
            public Step tick(long gameTime) {
                calls.add("defend");
                return Step.COMPLETE;
            }
        }, 10), "reaction accepted");

        scheduler.tick(10);
        scheduler.tick(movement, 10);
        ready.incrementAndGet();
        scheduler.tick(11);
        scheduler.tick(12);
        helper.assertTrue(!scheduler.submit(reaction, tick -> TaskExecution.Step.COMPLETE, 12), "cooldown remains after completion");
        scheduler.tick(15);
        helper.assertValueEqual(calls.toString(), "[start, patrol, pause, defend, resume, patrol, TIMED_OUT]",
                "blocked work yields, ready work preempts, and patrol resumes before timing out");
        helper.assertTrue(!scheduler.hasWork(), "all finished work leaves the queue");
        helper.succeed();
    }

    public static void milestones(GameTestHelper helper) {
        LivingEntity actor = helper.spawn(EntityType.PIG, new BlockPos(0, 1, 0));
        Identifier id = Identifier.fromNamespaceAndPath("saturn", "test_milestone");
        LivingEntity target = helper.spawn(EntityType.PIG, new BlockPos(1, 1, 0));
        actor.setHealth(2.0F);
        target.setHealth(2.0F);
        Identifier signalId = Identifier.fromNamespaceAndPath("saturn", "hurt");
        Milestone definition = Milestone.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                {
                  "trigger": {"type": "saturn:hurt"},
                  "count": 3,
                  "entity_action": {"type": "saturn:heal", "amount": 2},
                  "bi_entity_action": {"type": "saturn:heal_target", "amount": 3}
                }
                """)).getOrThrow();
        MappedRegistry<Milestone> registry = new MappedRegistry<>(SaturnResourceKeys.MILESTONE, Lifecycle.stable());
        Holder.Reference<Milestone> milestone = registry.register(ResourceKey.create(SaturnResourceKeys.MILESTONE, id),
                definition, RegistrationInfo.BUILT_IN);
        registry.freeze();

        MilestoneService.bind(actor, List.of(Either.left(milestone)));
        TriggerSignal signal = new TriggerSignal(signalId, new TriggerContext().actor(actor).target(target).level(helper.getLevel()), null, 1);
        TriggerDispatcher.publish(signal);
        MilestoneService.bind(actor, List.of(Either.left(milestone)));
        TriggerDispatcher.publish(signal);
        helper.assertValueEqual(MilestoneService.progress(actor).get(id).count(), 2, "binding again preserves progress");
        TriggerDispatcher.publish(signal);
        TriggerDispatcher.publish(signal);
        helper.assertTrue(MilestoneService.progress(actor).get(id).completed(), "entity milestones complete");
        helper.assertValueEqual(actor.getHealth(), 4.0F, "actor reward executes once");
        helper.assertValueEqual(target.getHealth(), 5.0F, "target reward executes once");

        TriggerSignal offline = new TriggerSignal(signalId, new TriggerContext(), null, 2);
        AtomicReference<MilestoneProgress> saved = new AtomicReference<>(MilestoneProgress.EMPTY);
        MilestoneService.record(saved.get(), saved::set, List.of(milestone, milestone), offline, 2);
        helper.assertValueEqual(saved.get().get(id).count(), 2, "duplicate definitions are counted once");
        JsonElement serialized = MilestoneProgress.CODEC.codec().encodeStart(JsonOps.INSTANCE, saved.get()).getOrThrow();
        MilestoneProgress restored = MilestoneProgress.CODEC.codec().parse(JsonOps.INSTANCE, serialized).getOrThrow();
        helper.assertValueEqual(MilestoneService.record(restored, saved::set, List.of(milestone), offline, 2).size(), 1,
                "an offline owner can complete a persisted milestone");
        helper.assertValueEqual(MilestoneService.record(saved.get(), saved::set, List.of(milestone), offline, 10).size(), 0,
                "a completed milestone fires once");
        helper.succeed();
    }

    public static void entityAbilityGrants(GameTestHelper helper) {
        LivingEntity pig = helper.spawn(EntityType.PIG, new BlockPos(0, 1, 0));
        LivingEntity cow = helper.spawn(EntityType.COW, new BlockPos(1, 1, 0));
        Identifier source = Identifier.fromNamespaceAndPath("saturn", "test_entity_grant");
        Identifier independent = Identifier.fromNamespaceAndPath("saturn", "test_independent_grant");
        Holder<Ability> ability = Holder.direct(new Ability(EmptyAbilityType.INSTANCE, List.of(), new Constant(0),
                Optional.empty(), Optional.empty(), AlwaysCondition.INSTANCE, false));
        EntityAbilityGrant grant = new EntityAbilityGrant(List.of(Either.left(BuiltInRegistries.ENTITY_TYPE.wrapAsHolder(EntityType.PIG))),
                AlwaysCondition.INSTANCE, List.of(Either.left(ability)));
        helper.assertTrue(grant.matches(pig, FormulaContext.of(pig)), "rule matches an ordinary living entity");
        helper.assertTrue(!grant.matches(cow, FormulaContext.of(cow)), "rule excludes other entity types");
        CollectAbilityGrantsEvent collected = new CollectAbilityGrantsEvent(pig);
        collected.want(source, ability);
        AbilityAttachment abilities = pig.getData(SaturnAttachments.ABILITY_HOLDER);
        abilities.grant(ability, independent);
        AbilityGrantService.reconcile(abilities, collected.getDesired());
        helper.assertTrue(abilities.sources().keysHeldBy(source).contains(ability), "rule source was added");
        AbilityGrantService.reconcile(abilities, LinkedHashMultimap.create());
        helper.assertTrue(abilities.sources().keysHeldBy(source).isEmpty(), "a removed rule withdraws its source");
        helper.assertTrue(abilities.sources().keysHeldBy(independent).contains(ability), "independent source remains");
        helper.succeed();
    }
}
