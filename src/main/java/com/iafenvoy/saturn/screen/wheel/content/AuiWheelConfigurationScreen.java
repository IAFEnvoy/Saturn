package com.iafenvoy.saturn.screen.wheel.content;

import com.iafenvoy.saturn.api.wheel.WheelMenuEntry;
import com.iafenvoy.saturn.data.IconReference;
import com.iafenvoy.saturn.registry.SaturnKeyMappings;
import com.iafenvoy.saturn.render.IconRenderer;
import com.iafenvoy.saturn.runtime.wheel.WheelLayout;
import com.iafenvoy.saturn.screen.wheel.WheelAuiIcon;
import com.iafenvoy.saturn.screen.wheel.WheelAuiScreen;
import com.iafenvoy.saturn.screen.wheel.WheelConfigurationLayout;
import com.sighs.apricityui.element.Item;
import com.sighs.apricityui.element.Texture;
import com.sighs.apricityui.init.Document;
import com.sighs.apricityui.init.Element;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public final class AuiWheelConfigurationScreen extends WheelAuiScreen {
    private static final int CELL = WheelConfigurationLayout.CELL, STEP = WheelConfigurationLayout.STEP;
    private final WheelConfigurationState state = new WheelConfigurationState(Minecraft.getInstance().player);
    private final List<Cell> poolCells = new ArrayList<>();
    private final List<AssignedCell> slots = new ArrayList<>();
    private Element pool, title, hint, empty, track, thumb, done;

    public AuiWheelConfigurationScreen() {
        super("wheel_config", "screen.saturn.wheel_configuration");
        // The configuration page is an in-game screen: the translucent gradient, never the blurred menu background.
        this.setShowDefaultBackground(true);
    }

    @Override
    protected void init() {
        super.init();
        this.state.resize(this.width, this.height);
    }

    @Override
    protected void bind(Document document) {
        this.pool = require(document, "pool");
        this.title = require(document, "title");
        this.hint = require(document, "hint");
        this.empty = require(document, "empty");
        this.track = require(document, "track");
        this.thumb = require(document, "thumb");
        this.done = require(document, "done");
        Element assigned = require(document, "slots");
        this.poolCells.clear();
        this.slots.clear();
        for (int i = 0; i < WheelLayout.SLOTS; i++) {
            Cell cell = new Cell(document, assigned);
            text(cell.append(document, "number"), Integer.toString(i + 1));
            this.slots.add(new AssignedCell(cell, cell.append(document, "key")));
        }
        this.done.addEventListener("click", event -> this.onClose());
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (!this.pageReady()) {
            super.render(graphics, mouseX, mouseY, partialTick);
            return;
        }
        WheelConfigurationLayout layout = this.state.layout();
        text(this.title, this.getTitle().getString());
        text(this.hint, IconRenderer.fit(this.font, Component.translatable("wheel.saturn.configuration_hint").getString(), this.width - 16));
        flag(this.hint, "hidden", layout.compact());
        flag(this.empty, "hidden", !this.state.options().isEmpty());
        pixels(this.empty, "top", layout.top() + 6);
        pixels(this.done, "left", this.width / 2 - 40);
        pixels(this.done, "top", this.height - 26);
        this.writePool(this.getLinkedDocument());
        for (int i = 0; i < WheelLayout.SLOTS; i++) {
            AssignedCell slot = this.slots.get(i);
            this.showCell(slot.cell(), this.state.entry(i), layout.x(i), layout.slotY(i), false, this.state.stale(i));
            KeyMapping key = SaturnKeyMappings.WHEEL_SLOTS.get(i).get();
            text(slot.key(), layout.compact() || key.isUnbound() ? ""
                    : IconRenderer.fit(this.font, key.getTranslatedKeyMessage().getString(), CELL));
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        List<Component> lines = this.state.tooltip(this.minecraft.player, mouseX, mouseY);
        if (!lines.isEmpty()) graphics.renderComponentTooltip(this.font, lines, mouseX, mouseY);
    }

    private void writePool(Document document) {
        WheelConfigurationLayout layout = this.state.layout();
        int columns = layout.columns();
        int band = layout.bottom() - layout.top();
        pixels(this.pool, "left", layout.left());
        pixels(this.pool, "top", layout.top());
        pixels(this.pool, "width", columns * STEP);
        pixels(this.pool, "height", band);
        int first = this.state.scroll() / STEP * columns;
        int end = Math.min(this.state.options().size(), ((this.state.scroll() + band + STEP - 1) / STEP) * columns);
        int visible = Math.max(0, end - first);
        while (this.poolCells.size() < visible) this.poolCells.add(new Cell(document, this.pool));
        for (int i = 0; i < this.poolCells.size(); i++) {
            Cell cell = this.poolCells.get(i);
            flag(cell.root, "hidden", i >= visible);
            if (i >= visible) continue;
            int index = first + i;
            this.showCell(cell, this.state.options().get(index), index % columns * STEP, index / columns * STEP - this.state.scroll(),
                    this.state.selected(index), false);
        }
        flag(this.track, "hidden", this.state.maximumScroll() == 0);
        if (this.state.maximumScroll() > 0) {
            pixels(this.track, "left", this.state.scrollbarX());
            pixels(this.track, "top", layout.top());
            pixels(this.track, "height", band);
            pixels(this.thumb, "top", this.state.thumbOffset());
            pixels(this.thumb, "height", this.state.thumbHeight());
        }
    }

    private void showCell(Cell cell, @Nullable WheelMenuEntry entry, int x, int y, boolean chosen, boolean stale) {
        pixels(cell.root, "left", x);
        pixels(cell.root, "top", y);
        flag(cell.root, "selected", chosen);
        flag(cell.root, "stale", stale);
        IconReference icon = entry == null ? null : entry.icon().orElse(null);
        cell.icon.show(icon, stale ? "?" : entry == null || icon != null ? ""
                : IconRenderer.fit(this.font, entry.title().getString(), CELL - 2));
        flag(cell.accent, "hidden", entry == null);
        if (entry != null) style(cell.accent, "background-color", color(entry.accentColor()));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return (this.pageReady() && this.state.click(mouseX, mouseY, button)) || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        return this.state.drag(mouseY) || super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        this.state.release();
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        return this.pageReady() && this.state.scroll(y, dy);
    }

    @Override
    public void renderBackground(@NotNull GuiGraphics graphics, int x, int y, float partialTick) {
        this.renderTransparentBackground(graphics);
    }

    @Override
    public void removed() {
        super.removed();
        this.state.save(this.minecraft);
    }

    private record AssignedCell(Cell cell, Element key) {
    }

    private static final class Cell {
        private final Element root, accent;
        private final WheelAuiIcon icon;

        private Cell(Document document, Element parent) {
            this.root = document.createElement("div");
            this.root.setClassName("cell");
            Item item = new Item(document);
            item.setClassName("icon hidden");
            item.setAttribute("interactive", "none");
            this.root.appendChild(item);
            Texture texture = new Texture(document);
            texture.setClassName("icon hidden");
            this.root.appendChild(texture);
            this.icon = new WheelAuiIcon(item, texture, this.append(document, "name"));
            this.accent = this.append(document, "accent hidden");
            parent.appendChild(this.root);
        }

        private Element append(Document document, String className) {
            Element child = document.createElement("div");
            child.setClassName(className);
            return this.root.appendChild(child);
        }
    }
}
