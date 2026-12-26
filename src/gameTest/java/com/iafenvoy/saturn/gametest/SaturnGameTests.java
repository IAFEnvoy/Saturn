package com.iafenvoy.saturn.gametest;

import com.iafenvoy.saturn.registry.cache.RegistryCaches;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import net.neoforged.fml.common.Mod;

@Mod("saturn_gametest")
public final class SaturnGameTests {
    static volatile boolean publishedBeforeServer;
    public SaturnGameTests(IEventBus bus) {
        InformationTests.register(bus);
        RuntimeTests.register(bus);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, SaturnGameTests::observeInitialTags);
    }

    private static void observeInitialTags(TagsUpdatedEvent.ServerDataLoad event) {
        if (ServerLifecycleHooks.getCurrentServer() == null)
            publishedBeforeServer = !RegistryCaches.ATTRIBUTE_NAMES.get().isEmpty();
    }
}
