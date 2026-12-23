package com.iafenvoy.saturn;

import com.iafenvoy.saturn.compat.JupiterConfigScreen;
import com.iafenvoy.saturn.data.naming.LocalizedName;
import com.iafenvoy.saturn.screen.resourcebar.ResourceBarOverlay;
import com.iafenvoy.saturn.screen.wheel.WheelSelectionEntry;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

@EventBusSubscriber(Dist.CLIENT)
public final class SaturnClient {
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        LocalizedName.setDisplayLanguage(() -> Minecraft.getInstance().getLanguageManager().getSelected());
        ResourceBarOverlay.registerEntries();
        WheelSelectionEntry.register();

        if (ModList.get().isLoaded("jupiter"))
            ModList.get().getModContainerById(Saturn.MOD_ID).ifPresent(container ->
                    container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) -> JupiterConfigScreen.create(parent)));
    }
}
