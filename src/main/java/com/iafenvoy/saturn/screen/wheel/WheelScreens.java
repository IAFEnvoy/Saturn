package com.iafenvoy.saturn.screen.wheel;

import com.iafenvoy.saturn.screen.wheel.content.AuiWheelConfigurationScreen;
import com.iafenvoy.saturn.screen.wheel.content.WheelConfigurationScreen;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.fml.ModList;

public final class WheelScreens {
    private WheelScreens() {
    }

    static Screen radial() {
        return ModList.get().isLoaded("apricityui") ? Apricity.radial() : new WheelMenuScreen();
    }

    public static Screen configuration() {
        return ModList.get().isLoaded("apricityui") ? Apricity.configuration() : new WheelConfigurationScreen();
    }

    // Resolve the AUI screen classes only after the installed-mod check.
    private static final class Apricity {
        private static Screen radial() {
            return new AuiWheelMenuScreen();
        }

        private static Screen configuration() {
            return new AuiWheelConfigurationScreen();
        }
    }
}
