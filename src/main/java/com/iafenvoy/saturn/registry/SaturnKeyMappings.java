package com.iafenvoy.saturn.registry;

import com.iafenvoy.saturn.Saturn;
import com.iafenvoy.saturn.runtime.keybind.KeyMappingHolder;
import com.iafenvoy.saturn.runtime.wheel.WheelLayout;
import com.iafenvoy.saturn.screen.hud.HudManager;
import com.iafenvoy.saturn.screen.wheel.content.WheelConfigurationScreen;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.InputConstants.Type;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;

/**
 * Shared HUD and wheel keys, with a reusable key holder for dependent mods.
 */
public final class SaturnKeyMappings {
    private static final String CATEGORY = "key.category.saturn.general";
    public static final KeyMappingHolder HUD_LAYOUT = new KeyMappingHolder("key.saturn.hud_layout", Type.KEYSYM, InputConstants.KEY_RSHIFT, CATEGORY);

    private static final String WHEEL_CATEGORY = "key.category.saturn.wheel";
    public static final KeyMappingHolder WHEEL = new KeyMappingHolder("key.saturn.wheel", Type.KEYSYM, InputConstants.KEY_R, CATEGORY);
    public static final KeyMappingHolder WHEEL_USE = new KeyMappingHolder("key.saturn.wheel_use", Type.KEYSYM, InputConstants.KEY_V, CATEGORY);
    public static final KeyMappingHolder WHEEL_CONFIGURATION = new KeyMappingHolder("key.saturn.wheel_configuration", Type.KEYSYM, InputConstants.UNKNOWN.getValue(), CATEGORY);
    public static final KeyMappingHolder WHEEL_PREVIOUS = new KeyMappingHolder("key.saturn.wheel_previous", Type.KEYSYM, InputConstants.KEY_LEFT, CATEGORY);
    public static final KeyMappingHolder WHEEL_NEXT = new KeyMappingHolder("key.saturn.wheel_next", Type.KEYSYM, InputConstants.KEY_RIGHT, CATEGORY);
    public static final List<KeyMappingHolder> WHEEL_SLOTS;

    static {
        List<KeyMappingHolder> slots = new ArrayList<>();
        for (int i = 0; i < WheelLayout.SLOTS; i++)
            slots.add(new KeyMappingHolder("key.saturn.wheel_slot." + (i + 1), Type.KEYSYM, InputConstants.UNKNOWN.getValue(), WHEEL_CATEGORY));
        WHEEL_SLOTS = List.copyOf(slots);
        WHEEL_CONFIGURATION.onStateChange(pressed -> {
            if (pressed && Minecraft.getInstance().screen == null) WheelConfigurationScreen.open();
        });
        HUD_LAYOUT.onStateChange(pressed -> {
            if (pressed && Minecraft.getInstance().screen == null) HudManager.openEditor();
        });
    }

    private SaturnKeyMappings() {
    }
}
