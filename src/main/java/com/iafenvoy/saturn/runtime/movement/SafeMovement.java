package com.iafenvoy.saturn.runtime.movement;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Set;
import java.util.function.Predicate;

/**
 * Same-level swept movement for a single, unmounted entity.
 */
public final class SafeMovement {
    private static final double MAX_DISTANCE = 64.0D;

    private SafeMovement() {
    }

    /**
     * Moves through loaded collision-free space. The permission predicate is checked for every touched block.
     */
    public static boolean move(Entity entity, Vec3 delta, boolean stopAtObstacle, boolean requireGround, Predicate<BlockPos> mayOccupy) {
        if (!(entity.level() instanceof ServerLevel level) || !entity.isAlive() || entity.isPassenger() || entity.isVehicle())
            return false;
        double distance = delta.length();
        if (!Double.isFinite(distance) || distance <= 0.0D || distance > MAX_DISTANCE) return false;
        AABB box = entity.getBoundingBox();
        Vec3 start = entity.position();
        Vec3 accepted = Vec3.ZERO;
        int steps = (int) Math.ceil(distance * (requireGround ? 16.0D : 4.0D));
        for (int step = 1; step <= steps; step++) {
            Vec3 offset = delta.scale((double) step / steps);
            AABB swept = box.move(accepted).expandTowards(offset.subtract(accepted));
            if (!isClear(level, entity, swept, mayOccupy)) {
                if (!stopAtObstacle) return false;
                break;
            }
            accepted = offset;
        }
        if (accepted.equals(Vec3.ZERO)) return false;
        if (requireGround && !level.getBlockCollisions(entity, box.move(accepted).move(0.0D, -0.0625D, 0.0D)).iterator().hasNext())
            return false;
        Vec3 end = start.add(accepted);
        return entity.teleportTo(level, end.x, end.y, end.z, Set.of(), entity.getYRot(), entity.getXRot(), false);
    }

    public static boolean loadedArea(ServerLevel level, AABB box) {
        return loadedArea(level, box, pos -> true);
    }

    private static boolean loadedArea(ServerLevel level, AABB box, Predicate<BlockPos> mayOccupy) {
        if (!level.getWorldBorder().isWithinBounds(box)) return false;
        BlockPos first = BlockPos.containing(box.minX, box.minY, box.minZ);
        BlockPos last = BlockPos.containing(Math.nextDown(box.maxX), Math.nextDown(box.maxY), Math.nextDown(box.maxZ));
        for (BlockPos pos : BlockPos.betweenClosed(first, last)) {
            if (level.isOutsideBuildHeight(pos) || !level.hasChunkAt(pos) || !mayOccupy.test(pos.immutable()))
                return false;
        }
        return true;
    }

    private static boolean isClear(ServerLevel level, Entity entity, AABB box, Predicate<BlockPos> mayOccupy) {
        return loadedArea(level, box, mayOccupy) && level.noCollision(entity, box);
    }
}
