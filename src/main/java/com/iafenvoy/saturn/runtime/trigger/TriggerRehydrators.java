package com.iafenvoy.saturn.runtime.trigger;

import com.iafenvoy.saturn.event.TriggerRehydrateEvent;
import com.iafenvoy.saturn.profiling.LoggerDispatcher;
import com.iafenvoy.saturn.profiling.LoggingLevel;
import com.iafenvoy.saturn.profiling.ProfilerScope;
import com.iafenvoy.saturn.profiling.ServerProfiling;
import com.iafenvoy.saturn.registry.SaturnProfilerSources;
import com.mojang.logging.LogUtils;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.NeoForge;

import java.util.UUID;

/**
 * Drives the trigger rehydration of every module for one loaded body. Each module's subscription index is runtime-only
 * and rebuilt from its own attachment, and {@link TriggerRehydrateEvent#rehydrate} is what isolates a module that throws.
 */
public final class TriggerRehydrators {
    // One line per loaded body, which on a populated server means hundreds per load.
    private static final LoggerDispatcher LOGGER = LoggerDispatcher.of(LogUtils.getLogger(), LoggingLevel.DEBUG, LoggingLevel.NONE);

    private TriggerRehydrators() {
    }

    public static void rehydrate(LivingEntity entity) {
        try (ProfilerScope scope = ServerProfiling.scope(SaturnProfilerSources.TRIGGER)) {
            if (entity.level().isClientSide()) return;
            int before = TriggerDispatcher.subscriptionCount(entity.getUUID());
            NeoForge.EVENT_BUS.post(new TriggerRehydrateEvent(entity));
            int after = TriggerDispatcher.subscriptionCount(entity.getUUID());
            // Rebuilding the same set is the normal case, so only a real change is worth a line.
            if (after != before)
                LOGGER.log("Rehydrated trigger subscriptions for {}: {} -> {}", entity.getUUID(), before, after);
        }
    }

    public static void clearEntity(UUID owner) {
        TriggerDispatcher.clearOwner(owner);
    }

    public static void clearAll() {
        TriggerDispatcher.clearAll();
    }
}
