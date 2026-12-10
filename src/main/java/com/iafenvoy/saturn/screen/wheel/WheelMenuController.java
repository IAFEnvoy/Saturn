package com.iafenvoy.saturn.screen.wheel;

import com.iafenvoy.saturn.api.wheel.WheelDefinition;
import com.iafenvoy.saturn.api.wheel.WheelMenuEntry;
import com.iafenvoy.saturn.api.wheel.WheelMode;
import com.iafenvoy.saturn.api.wheel.WheelSource;
import com.iafenvoy.saturn.config.SaturnConfig;
import com.iafenvoy.saturn.registry.SaturnKeyMappings;
import com.iafenvoy.saturn.runtime.keybind.KeyMappingHolder;
import com.iafenvoy.saturn.runtime.wheel.WheelDefinitions;
import com.iafenvoy.saturn.runtime.wheel.WheelSourceTypes;
import com.iafenvoy.saturn.screen.wheel.content.WheelTrigger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

@EventBusSubscriber(Dist.CLIENT)
public final class WheelMenuController {
    private static final Map<KeyMappingHolder, Boolean> DOWN = new HashMap<>();
    private static @Nullable Screen open;
    private static WheelDefinition active = WheelDefinitions.DEFAULT;
    private static boolean openedByKey;

    private WheelMenuController() {
    }

    static WheelSelectionState.State state() {
        return WheelSelectionState.of(active);
    }

    static int pointedSector() {
        if (active == WheelDefinitions.DEFAULT || open == null)
            return WheelGeometry.sectorAt(WheelGeometry.pointerAngle());
        Minecraft minecraft = Minecraft.getInstance();
        var window = minecraft.getWindow();
        double x = minecraft.mouseHandler.xpos() * window.getGuiScaledWidth() / window.getScreenWidth();
        double y = minecraft.mouseHandler.ypos() * window.getGuiScaledHeight() / window.getScreenHeight();
        return pointedSector(x, y);
    }

    static int pointedSector(double x, double y) {
        if (active == WheelDefinitions.DEFAULT)
            return WheelGeometry.sectorAt(WheelGeometry.pointerAngle());
        return open instanceof SectorHitTest screen ? screen.sectorAt(x, y) : WheelMenuContent.NONE;
    }

    interface SectorHitTest {
        int sectorAt(double mouseX, double mouseY);
    }

    static Component useHint() {
        KeyMappingHolder key = active.useKey();
        return key == null ? Component.empty()
                : Component.translatable("wheel.saturn.use_hint", key.get().getTranslatedKeyMessage());
    }

    static boolean armed(int sector) {
        return active.mode() == WheelMode.SELECTION && state().effective() == state().numberAt(sector);
    }

    static boolean click(double x, double y) {
        if (open == null) return false;
        int sector = pointedSector(x, y);
        if (sector == WheelMenuContent.NONE) return false;
        WheelSelectionState.State state = state();
        if (active == WheelDefinitions.DEFAULT || (state.selectSector(sector) && active.mode() == WheelMode.TRIGGER))
            trigger(state, state.numberAt(sector));
        return true;
    }

    static void screenRemoved(Screen screen) {
        if (open == screen) open = null;
    }

    /** Opens the default wheel at a legacy source page. */
    public static void openAt(WheelSource source, Component empty) {
        show(Minecraft.getInstance(), WheelDefinitions.DEFAULT, source, empty, false);
    }

    /** Opens a registered wheel independently of the opening key's hold state. */
    public static void open(WheelDefinition wheel, Component empty) {
        if (WheelDefinitions.byId(wheel.id()) != wheel)
            throw new IllegalArgumentException("Unregistered wheel: " + wheel.id());
        show(Minecraft.getInstance(), wheel, null, empty, false);
    }

    private static void show(Minecraft minecraft, WheelDefinition wheel, @Nullable WheelSource source,
                                Component empty, boolean byKey) {
        if (minecraft.screen != null || minecraft.player == null) return;
        WheelSelectionState.State state = WheelSelectionState.of(wheel);
        state.refresh(minecraft.player);
        List<WheelPage> pages = state.pages();
        if (!(source == null ? WheelMenuContent.hasAnyEntry(pages) : WheelMenuContent.hasAnyEntry(pages, source))) {
            notice(empty);
            return;
        }
        if (source != null) state.firstPageOf(source);
        else if (wheel == WheelDefinitions.DEFAULT) state.firstPageOf(WheelSourceTypes.first());
        if (wheel == WheelDefinitions.DEFAULT) state.selectDefault();
        active = wheel;
        openedByKey = byKey;
        open = WheelScreens.radial();
        minecraft.setScreen(open);
    }

    private static void close(Minecraft minecraft) {
        Screen screen = open;
        open = null;
        if (screen != null && minecraft.screen == screen) minecraft.setScreen(null);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        tick(Minecraft.getInstance(), KeyMappingHolder::isPhysicallyDown);
    }

    private static void tick(Minecraft minecraft, Predicate<KeyMappingHolder> isDown) {
        if (open != null && minecraft.screen != open) open = null;
        List<WheelDefinition> wheels = WheelDefinitions.all();
        Map<KeyMappingHolder, Boolean> previous = new HashMap<>(DOWN);
        for (WheelDefinition wheel : wheels) {
            sample(wheel.openKey(), isDown);
            sample(wheel.useKey(), isDown);
        }
        sample(SaturnKeyMappings.WHEEL_PREVIOUS, isDown);
        sample(SaturnKeyMappings.WHEEL_NEXT, isDown);
        SaturnKeyMappings.WHEEL_SLOTS.forEach(key -> sample(key, isDown));

        for (WheelDefinition wheel : wheels) {
            if (wheel == WheelDefinitions.DEFAULT || wheel == active && open != null || wheel.showHud())
                WheelSelectionState.of(wheel).refresh(minecraft.player);
        }
        if (minecraft.player == null || minecraft.level == null) {
            close(minecraft);
            return;
        }
        if (minecraft.screen != null && open == null) return;

        WheelDefinition current = open == null ? WheelDefinitions.DEFAULT : active;
        if (current == WheelDefinitions.DEFAULT && open != null)
            state().selectSector(pointedSector());

        boolean back = pressed(previous, SaturnKeyMappings.WHEEL_PREVIOUS);
        boolean forward = pressed(previous, SaturnKeyMappings.WHEEL_NEXT);
        if (back != forward) stepPage(forward ? 1 : -1);

        if (open == null) {
            for (WheelDefinition wheel : wheels) {
                if (!pressed(previous, wheel.useKey())) continue;
                WheelSelectionState.State state = WheelSelectionState.of(wheel);
                if (!wheel.showHud()) state.refresh(minecraft.player);
                use(wheel, state, false);
                break;
            }
        } else if (pressed(previous, current.useKey())) {
            use(current, state(), true);
        }

        if (current == WheelDefinitions.DEFAULT) {
            for (int sector = 0; sector < SaturnKeyMappings.WHEEL_SLOTS.size(); sector++) {
                if (!pressed(previous, SaturnKeyMappings.WHEEL_SLOTS.get(sector))) continue;
                WheelSelectionState.State state = WheelSelectionState.of(current);
                if (state.selectSector(sector)) trigger(state, state.numberAt(sector));
            }
        }

        boolean hold = SaturnConfig.WHEEL_HOLD.get();
        if (open != null) {
            boolean down = DOWN.getOrDefault(active.openKey(), false);
            if ((hold && openedByKey && !down) || (!hold && pressed(previous, active.openKey())))
                close(minecraft);
            return;
        }
        for (WheelDefinition wheel : wheels) {
            if (pressed(previous, wheel.openKey())) {
                show(minecraft, wheel, null, emptyMessage(wheel), true);
                break;
            }
        }
    }

    private static void sample(@Nullable KeyMappingHolder key, Predicate<KeyMappingHolder> isDown) {
        if (key != null) DOWN.put(key, isDown.test(key));
    }

    private static boolean pressed(Map<KeyMappingHolder, Boolean> previous, @Nullable KeyMappingHolder key) {
        return key != null && DOWN.getOrDefault(key, false) && !previous.getOrDefault(key, false);
    }

    static void stepPage(int step) {
        WheelSelectionState.State state = WheelSelectionState.of(open == null ? WheelDefinitions.DEFAULT : active);
        state.stepPage(step, SaturnConfig.WHEEL_WRAP_PAGES.get());
        if (!state.pages().isEmpty()) notice(Component.translatable("actionbar.saturn.wheel.page",
                state.page() + 1, state.pages().size(), state.pageSource().displayName()));
    }

    static boolean scrollTurnsPages() {
        return SaturnConfig.WHEEL_SCROLL_SWITCH.get();
    }

    private static void use(WheelDefinition wheel, WheelSelectionState.State state, boolean onScreen) {
        int number = state.effective();
        if (onScreen && wheel.mode() == WheelMode.TRIGGER) {
            int sector = pointedSector();
            if (sector == WheelMenuContent.NONE) return;
            number = state.numberAt(sector);
        }
        if (!trigger(state, number) && !onScreen) notice(emptyMessage(wheel));
    }

    private static boolean trigger(WheelSelectionState.State state, int number) {
        WheelMenuEntry entry = WheelMenuContent.entry(state.pages(), number);
        if (entry == null) return false;
        WheelTrigger.send(entry, WheelMenuContent.source(state.pages(), number));
        return true;
    }

    private static Component emptyMessage(WheelDefinition wheel) {
        return Component.translatable(wheel == WheelDefinitions.DEFAULT
                ? "actionbar.saturn.wheel.empty" : "actionbar.saturn.wheel.empty_registered");
    }

    private static void notice(Component message) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) minecraft.gui.setOverlayMessage(message, false);
    }
}
