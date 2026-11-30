package com.iafenvoy.saturn.screen.wheel.content;

import com.iafenvoy.saturn.api.wheel.WheelMenuEntry;
import com.iafenvoy.saturn.runtime.wheel.WheelLayout;
import com.iafenvoy.saturn.runtime.wheel.WheelSlot;
import com.iafenvoy.saturn.runtime.wheel.WheelSourceTypes;
import com.iafenvoy.saturn.screen.wheel.WheelConfigurationLayout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.iafenvoy.saturn.screen.wheel.WheelConfigurationLayout.STEP;

final class WheelConfigurationState {
    private final List<WheelMenuEntry> options;
    private final Map<WheelSlot, WheelMenuEntry> available = new HashMap<>();
    private WheelLayout draft;
    private WheelConfigurationLayout layout;
    private int selected = -1;
    private int scroll;
    private boolean dragging;
    private boolean saved;

    WheelConfigurationState(@Nullable Player player) {
        this.options = WheelContent.options(player);
        this.draft = WheelContent.layoutFor(player);
        for (WheelMenuEntry entry : WheelContent.entries(player, WheelSourceTypes.CONFIGURED))
            if (entry != null) this.available.put(WheelSlot.of(entry.kind(), entry.id()), entry);
        for (WheelMenuEntry entry : this.options) this.available.put(WheelSlot.of(entry.kind(), entry.id()), entry);
    }

    void resize(int width, int height) {
        this.layout = WheelConfigurationLayout.of(width, height);
        this.clampScroll();
        this.dragging = false;
    }

    WheelConfigurationLayout layout() {
        return this.layout;
    }

    List<WheelMenuEntry> options() {
        return this.options;
    }

    boolean selected(int index) {
        return this.selected == index;
    }

    @Nullable WheelMenuEntry entry(int slot) {
        return this.available.get(this.draft.slot(slot));
    }

    boolean stale(int slot) {
        return !this.draft.slot(slot).isEmpty() && this.entry(slot) == null;
    }

    int scroll() {
        return this.scroll;
    }

    int scrollbarX() {
        return this.layout.left() + this.layout.columns() * STEP + 2;
    }

    int maximumScroll() {
        return this.layout.maximumScroll(this.options.size());
    }

    int thumbHeight() {
        int band = this.layout.bottom() - this.layout.top();
        return Math.min(band, Math.max(10, band * band / Math.max(1, this.maximumScroll() + band)));
    }

    int thumbOffset() {
        int band = this.layout.bottom() - this.layout.top();
        return (band - this.thumbHeight()) * this.scroll / Math.max(1, this.maximumScroll());
    }

    private void clampScroll() {
        this.scroll = Mth.clamp(this.scroll, 0, this.maximumScroll());
    }

    boolean click(MouseButtonEvent event) {
        if (this.saved) return false;
        int barX = this.scrollbarX();
        if (event.button() == 0 && this.maximumScroll() > 0 && event.x() >= barX - 1 && event.x() < barX + 4
                && event.y() >= this.layout.top() && event.y() < this.layout.bottom()) {
            this.dragging = true;
            return this.drag(event.y());
        }
        int option = this.layout.optionAt(event.x(), event.y(), this.scroll, this.options.size());
        if (option >= 0 && event.button() == 0) {
            this.selected = this.selected == option ? -1 : option;
            return true;
        }
        int slot = this.layout.slotAt(event.x(), event.y());
        if (slot < 0 || event.button() > 1) return false;
        WheelMenuEntry entry = this.selected < 0 || event.button() == 1 ? null : this.options.get(this.selected);
        this.draft = this.draft.with(slot, entry == null ? WheelSlot.EMPTY : WheelSlot.of(entry.kind(), entry.id()));
        return true;
    }

    boolean drag(double y) {
        if (!this.dragging) return false;
        int thumb = this.thumbHeight();
        int travel = this.layout.bottom() - this.layout.top() - thumb;
        this.scroll = (int) Math.round((y - this.layout.top() - thumb / 2.0) * this.maximumScroll() / Math.max(1, travel));
        this.clampScroll();
        return true;
    }

    void release() {
        this.dragging = false;
    }

    boolean scroll(double y, double delta) {
        if (y < this.layout.top() || y >= this.layout.bottom() || delta == 0) return false;
        this.scroll -= (int) Math.round(delta * STEP * 2);
        this.clampScroll();
        return true;
    }

    List<Component> tooltip(@Nullable Player player, int mouseX, int mouseY) {
        int slot = this.layout.slotAt(mouseX, mouseY);
        if (slot >= 0) {
            WheelMenuEntry entry = this.entry(slot);
            if (entry != null) return entry.tooltip(player);
            WheelSlot value = this.draft.slot(slot);
            return value.isEmpty() ? List.of() : List.of(Component.translatable("wheel.saturn.tooltip.stale", value.id().toString()));
        }
        int option = this.layout.optionAt(mouseX, mouseY, this.scroll, this.options.size());
        return option < 0 ? List.of() : this.options.get(option).tooltip(player);
    }

    void save(Minecraft minecraft) {
        if (this.saved || minecraft.player == null || minecraft.getConnection() == null) return;
        this.saved = true;
        WheelContent.save(this.draft);
    }
}
