package com.iafenvoy.saturn.screen.wheel;

import com.iafenvoy.saturn.api.wheel.WheelDefinition;
import com.iafenvoy.saturn.api.wheel.WheelMenuEntry;
import com.iafenvoy.saturn.api.wheel.WheelSource;
import com.iafenvoy.saturn.runtime.wheel.WheelDefinitions;
import com.iafenvoy.saturn.runtime.wheel.WheelSourceTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The original static API continues to expose the default wheel and its server-synced selection. */
@EventBusSubscriber(Dist.CLIENT)
public final class WheelSelectionState {
    private static final Map<ResourceLocation, State> WHEELS = new HashMap<>();

    private WheelSelectionState() {
    }

    static State of(WheelDefinition wheel) {
        return WHEELS.computeIfAbsent(wheel.id(), id -> new State(wheel));
    }

    private static State legacy() {
        return of(WheelDefinitions.DEFAULT);
    }

    public static int number() { return legacy().number; }
    public static int effective() { return legacy().effective; }
    public static int page() { return legacy().page; }
    public static List<WheelPage> pages() { return legacy().pages; }
    public static WheelSource pageSource() { return legacy().pageSource(); }
    public static WheelSource selectedSource() { return WheelMenuContent.source(pages(), effective()); }
    public static @Nullable WheelMenuEntry selected() { return entry(effective()); }
    public static @Nullable WheelMenuEntry entry(int number) { return WheelMenuContent.entry(pages(), number); }
    public static int numberAt(int sector) { return legacy().numberAt(sector); }
    public static void refresh(@Nullable Player player) { legacy().refresh(player); }
    public static void select(int number) { legacy().select(number); }
    public static void selectSector(int sector) { legacy().selectSector(sector); }
    public static void selectDefault() { legacy().selectDefault(); }
    public static void stepPage(int delta, boolean wrap) { legacy().stepPage(delta, wrap); }
    public static void firstPageOf(WheelSource source) { legacy().firstPageOf(source); }
    public static void restore(int number) { legacy().number = number; }

    @SubscribeEvent
    public static void onLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
        WHEELS.clear();
    }

    static final class State {
        private final WheelDefinition wheel;
        private int page;
        private int number = WheelMenuContent.NONE;
        private int effective = WheelMenuContent.NONE;
        private List<WheelPage> pages = List.of();
        private @Nullable Selection selection;

        private State(WheelDefinition wheel) {
            this.wheel = wheel;
        }

        int page() { return this.page; }
        int effective() { return this.effective; }
        List<WheelPage> pages() { return this.pages; }

        WheelSource pageSource() {
            return this.page < this.pages.size() ? this.pages.get(this.page).source() : WheelSourceTypes.first();
        }

        int numberAt(int sector) {
            return this.page * WheelMenuContent.SECTORS + sector;
        }

        void refresh(@Nullable Player player) {
            this.pages = WheelMenuContent.pages(player, this.wheel);
            this.page = Mth.clamp(this.page, 0, Math.max(0, this.pages.size() - 1));
            this.resolve();
        }

        void select(int number) {
            this.number = number;
            if (this.wheel != WheelDefinitions.DEFAULT) {
                WheelMenuEntry entry = WheelMenuContent.entry(this.pages, number);
                this.selection = entry == null ? null : new Selection(WheelMenuContent.source(this.pages, number).id(),
                        entry.kind().id(), entry.id());
            }
            this.resolve();
        }

        private void resolve() {
            if (this.wheel == WheelDefinitions.DEFAULT) {
                this.effective = WheelMenuContent.effective(this.pages, this.number);
                return;
            }
            this.effective = WheelMenuContent.NONE;
            if (this.selection == null) return;
            for (int index = 0; index < this.pages.size(); index++) {
                WheelPage current = this.pages.get(index);
                if (!current.source().id().equals(this.selection.source())) continue;
                for (int sector = 0; sector < current.shown(); sector++) {
                    WheelMenuEntry entry = current.sectors().get(sector);
                    if (entry == null || !entry.kind().id().equals(this.selection.kind())
                            || !entry.id().equals(this.selection.entry())) continue;
                    this.effective = index * WheelMenuContent.SECTORS + sector;
                    return;
                }
            }
        }

        boolean selectSector(int sector) {
            if (sector < 0 || sector >= WheelGeometry.SECTORS)
                throw new IllegalArgumentException("Sector out of range: " + sector);
            int number = this.numberAt(sector);
            if (WheelMenuContent.entry(this.pages, number) == null) return false;
            this.select(number);
            return true;
        }

        void selectDefault() {
            if (this.number >= 0) return;
            int first = WheelMenuContent.firstHeld(this.pages);
            if (first >= 0) this.select(first);
        }

        void stepPage(int delta, boolean wrap) {
            if (this.pages.isEmpty()) return;
            int next = this.page + delta;
            this.page = wrap ? Math.floorMod(next, this.pages.size()) : Mth.clamp(next, 0, this.pages.size() - 1);
        }

        void firstPageOf(WheelSource source) {
            for (int index = 0; index < this.pages.size(); index++) {
                if (!this.pages.get(index).source().is(source)) continue;
                this.page = index;
                return;
            }
            this.page = 0;
        }
    }

    private record Selection(ResourceLocation source, ResourceLocation kind, ResourceLocation entry) {
    }
}
