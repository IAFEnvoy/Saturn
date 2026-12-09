package com.iafenvoy.saturn.registry.content;

import com.iafenvoy.saturn.Saturn;
import com.iafenvoy.saturn.compat.kubejs.type.condition.JsEntityCondition;
import com.iafenvoy.saturn.data.condition.AlwaysCondition;
import com.iafenvoy.saturn.data.condition.EntityCondition;
import com.iafenvoy.saturn.data.condition.NeverCondition;
import com.iafenvoy.saturn.data.condition.SimpleConditions;
import com.iafenvoy.saturn.data.condition.builtin.entity.*;
import com.iafenvoy.saturn.data.condition.builtin.entity.meta.*;
import com.iafenvoy.saturn.registry.SaturnRegistries;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The built-in {@code entity_condition_type} entries.
 */
public final class SaturnEntityConditions {
    public static final DeferredRegister<MapCodec<? extends EntityCondition>> REGISTRY = DeferredRegister.create(SaturnRegistries.ENTITY_CONDITION_TYPE, Saturn.MOD_ID);

    static {
        REGISTRY.register("player_ability", () -> PlayerAbilityCondition.CODEC);
        REGISTRY.register("in_snow", () -> SimpleConditions.createEntity(ctx -> ctx.entity().level().getBiome(ctx.entity().blockPosition()).value().getPrecipitationAt(ctx.entity().blockPosition()) == Biome.Precipitation.SNOW || ctx.entity().level().getBiome(BlockPos.containing(ctx.entity().getEyePosition())).value().getPrecipitationAt(BlockPos.containing(ctx.entity().getEyePosition())) == Biome.Precipitation.SNOW));
        REGISTRY.register("in_thunderstorm", () -> SimpleConditions.createEntity(ctx -> ctx.entity().level().isThundering() && (ctx.entity().level().isRainingAt(ctx.entity().blockPosition()) || ctx.entity().level().isRainingAt(BlockPos.containing(ctx.entity().getEyePosition())))));
        REGISTRY.register("command", () -> CommandCondition.CODEC);
        REGISTRY.register("advancement", () -> AdvancementCondition.CODEC);
        REGISTRY.register("stat", () -> StatCondition.CODEC);
        REGISTRY.register("nbt", () -> NbtCondition.CODEC);
        REGISTRY.register("predicate", () -> PredicateCondition.CODEC);
        REGISTRY.register("inventory", () -> InventoryCondition.CODEC);
        REGISTRY.register("entity_in_radius", () -> EntityInRadiusCondition.CODEC);
        REGISTRY.register("block_in_radius", () -> BlockInRadiusCondition.CODEC);
        REGISTRY.register("enchantment", () -> EnchantmentCondition.CODEC);
        REGISTRY.register("attacker_condition", () -> SimpleConditions.createEntity(ctx -> ctx.entity() instanceof LivingEntity living && living.getLastHurtByMob() != null));
        REGISTRY.register("attack_target_condition", () -> SimpleConditions.createEntity(ctx -> ctx.entity() instanceof Mob mob && mob.getTarget() != null));
        REGISTRY.register("climbing", () -> SimpleConditions.createEntity(ctx -> ctx.entity() instanceof LivingEntity living && living.onClimbable()));
        REGISTRY.register("collided_horizontally", () -> SimpleConditions.createEntity(ctx -> ctx.entity().horizontalCollision));
        REGISTRY.register("creative_flying", () -> SimpleConditions.createEntity(ctx -> ctx.entity() instanceof Player player && player.getAbilities().flying));
        REGISTRY.register("daytime", () -> SimpleConditions.createEntity(ctx -> Math.floorMod(ctx.entity().level().getDayTime(), 24000L) < 13000L));
        REGISTRY.register("exists", () -> SimpleConditions.createEntity(ctx -> !ctx.entity().isRemoved()));
        REGISTRY.register("fall_flying", () -> SimpleConditions.createEntity(ctx -> ctx.entity() instanceof LivingEntity living && living.isFallFlying()));
        REGISTRY.register("grounded", () -> SimpleConditions.createEntity(ctx -> ctx.entity().onGround()));
        REGISTRY.register("hostile", () -> SimpleConditions.createEntity(ctx -> ctx.entity() instanceof Enemy));
        REGISTRY.register("in_rain", () -> SimpleConditions.createEntity(ctx -> ctx.entity().level().isRainingAt(ctx.entity().blockPosition())
                || ctx.entity().level().isRainingAt(BlockPos.containing(ctx.entity().getX(), ctx.entity().getBoundingBox().maxY, ctx.entity().getZ()))));
        REGISTRY.register("invisible", () -> SimpleConditions.createEntity(ctx -> ctx.entity().isInvisible()));
        REGISTRY.register("living", () -> SimpleConditions.createEntity(ctx -> ctx.entity() instanceof LivingEntity));
        REGISTRY.register("on_fire", () -> SimpleConditions.createEntity(ctx -> ctx.entity().isOnFire()));
        REGISTRY.register("raining", () -> SimpleConditions.createEntity(ctx -> ctx.entity().level().isRaining()));
        REGISTRY.register("sprinting", () -> SimpleConditions.createEntity(ctx -> ctx.entity().isSprinting()));
        REGISTRY.register("swimming", () -> SimpleConditions.createEntity(ctx -> ctx.entity().isSwimming()));
        REGISTRY.register("tamed", () -> SimpleConditions.createEntity(ctx -> ctx.entity() instanceof OwnableEntity ownable && ownable.getOwnerUUID() != null));
        REGISTRY.register("thundering", () -> SimpleConditions.createEntity(ctx -> ctx.entity().level().isThundering()));
        REGISTRY.register("constant", () -> ConstantCondition.CODEC);
        REGISTRY.register("fluid_height", () -> FluidHeightCondition.CODEC);
        REGISTRY.register("submerged_in", () -> SubmergedInCondition.CODEC);
        REGISTRY.register("always", () -> AlwaysCondition.CODEC);
        REGISTRY.register("never", () -> NeverCondition.CODEC);
        REGISTRY.register("and", () -> AndEntityCondition.CODEC);
        REGISTRY.register("or", () -> OrEntityCondition.CODEC);
        REGISTRY.register("not", () -> NotEntityCondition.CODEC);
        REGISTRY.register("chance", () -> ChanceCondition.CODEC);
        // KubeJS is compile-only: without the mod present the bridge classes must not be touched.
        if (ModList.get().isLoaded("kubejs")) REGISTRY.register("js", () -> JsEntityCondition.CODEC);
        REGISTRY.register("sneaking", () -> SneakingEntityCondition.CODEC);
        REGISTRY.register("has_ability", () -> HasAbilityEntityCondition.CODEC);
        REGISTRY.register("partner", () -> PartnerEntityCondition.CODEC);
        REGISTRY.register("resource_compare", () -> ResourceCompareEntityCondition.CODEC);
        REGISTRY.register("entity_tag", () -> EntityTypeTagCondition.CODEC);
        REGISTRY.register("air", () -> AirCondition.CODEC);
        REGISTRY.register("dimension", () -> DimensionCondition.CODEC);
        REGISTRY.register("entity_type", () -> EntityTypeCondition.CODEC);
        REGISTRY.register("fall_distance", () -> FallDistanceCondition.CODEC);
        REGISTRY.register("glowing", () -> GlowingCondition.CODEC);
        REGISTRY.register("health", () -> HealthCondition.CODEC);
        REGISTRY.register("exposed_to_sky", () -> ExposedToSkyCondition.CODEC);
        REGISTRY.register("food_level", () -> FoodLevelCondition.CODEC);
        REGISTRY.register("mob_effect", () -> MobEffectCondition.CODEC);
        REGISTRY.register("on_block", () -> OnBlockCondition.CODEC);
        REGISTRY.register("time_of_day", () -> TimeOfDayCondition.CODEC);
        REGISTRY.register("using_item", () -> UsingItemCondition.CODEC);
        REGISTRY.register("brightness", () -> BrightnessCondition.CODEC);
        REGISTRY.register("exposed_to_sun", () -> ExposedToSunCondition.CODEC);
        REGISTRY.register("experience_level", () -> ExperienceLevelCondition.CODEC);
        REGISTRY.register("experience_points", () -> ExperiencePointsCondition.CODEC);
        REGISTRY.register("relative_health", () -> RelativeHealthCondition.CODEC);
        REGISTRY.register("saturation_level", () -> SaturationLevelCondition.CODEC);
        REGISTRY.register("team", () -> TeamCondition.CODEC);
        REGISTRY.register("attribute", () -> AttributeCondition.CODEC);
        REGISTRY.register("block_collision", () -> BlockCollisionCondition.CODEC);
        REGISTRY.register("can_have_effect", () -> CanHaveEffectCondition.CODEC);
        REGISTRY.register("gamemode", () -> GamemodeCondition.CODEC);
        REGISTRY.register("passenger", () -> PassengerCondition.CODEC);
        REGISTRY.register("attack_cooldown", () -> AttackCooldownCondition.CODEC);
        REGISTRY.register("equipped_item", () -> EquippedItemCondition.CODEC);
        REGISTRY.register("has_equipped_item", () -> HasEquippedItemCondition.CODEC);
        REGISTRY.register("main_hand_item", () -> MainHandItemCondition.CODEC);
        REGISTRY.register("in_block", () -> InBlockCondition.CODEC);
        REGISTRY.register("in_block_anywhere", () -> InBlockAnywhereCondition.CODEC);
        REGISTRY.register("scoreboard", () -> ScoreboardCondition.CODEC);
        REGISTRY.register("riding", () -> RidingCondition.CODEC);
        REGISTRY.register("riding_recursive", () -> RidingRecursiveCondition.CODEC);
        REGISTRY.register("passenger_recursive", () -> PassengerRecursiveCondition.CODEC);
        REGISTRY.register("riding_root", () -> RidingRootCondition.CODEC);
        REGISTRY.register("ability_storage_toggle", () -> AbilityStorageToggleCondition.CODEC);
        REGISTRY.register("ability_storage_timer", () -> AbilityStorageTimerCondition.CODEC);
        REGISTRY.register("ability_storage_resource", () -> AbilityStorageResourceCondition.CODEC);
        REGISTRY.register("ability_storage_target", () -> AbilityStorageTargetCondition.CODEC);
        REGISTRY.register("ability_storage_charges", () -> AbilityStorageChargesCondition.CODEC);
        REGISTRY.register("ability_storage_cooldown", () -> AbilityStorageCooldownCondition.CODEC);
    }

    private SaturnEntityConditions() {
    }
}
