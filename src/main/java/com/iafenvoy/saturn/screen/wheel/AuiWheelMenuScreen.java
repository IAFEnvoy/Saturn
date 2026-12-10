package com.iafenvoy.saturn.screen.wheel;

import com.iafenvoy.saturn.api.wheel.WheelMenuEntry;
import com.iafenvoy.saturn.data.IconReference;
import com.iafenvoy.saturn.registry.SaturnKeyMappings;
import com.iafenvoy.saturn.render.IconRenderer;
import com.sighs.apricityui.element.Item;
import com.sighs.apricityui.init.Document;
import com.sighs.apricityui.init.Element;
import com.sighs.apricityui.layout.Position;
import com.sighs.apricityui.render.Base;
import com.sighs.apricityui.render.Rect;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;

final class AuiWheelMenuScreen extends WheelAuiScreen implements WheelMenuController.SectorHitTest {
    private static final int RING_BOX = 208;
    private static final int ARC_SEGMENTS = 5;
    private static final double SECTOR_GAP = 0.6;
    private static final int CONTENT_WIDTH = 40, CONTENT_HEIGHT = 20;
    private static final WheelGeometry.Ring GEOMETRY = WheelGeometry.ring(RING_BOX, RING_BOX, 1);

    private record Sector(Element root, WheelAuiIcon icon, Element sheet, Element accent) {
    }

    private final List<Sector> cells = new ArrayList<>(WheelGeometry.SECTORS);
    private Element ring, sectors, centre, title, note, page;
    private int shownPage = -1;
    private boolean turn;

    AuiWheelMenuScreen() {
        super("wheel", "screen.saturn.wheel");
    }

    @Override
    protected void bind(Document document) {
        this.ring = require(document, "ring");
        this.sectors = require(document, "sectors");
        this.centre = require(document, "centre");
        this.title = require(document, "title");
        this.note = require(document, "note");
        this.page = require(document, "page");
        this.cells.clear();
        this.shownPage = -1;
        for (int slot = 0; slot < WheelGeometry.SECTORS; slot++) {
            Element root = require(document, "sector-" + slot);
            Element content = require(document, "content-" + slot);
            style(root, "clip-path", sectorPolygon(slot));
            double angle = WheelGeometry.sectorCentre(slot);
            pixels(content, "left", (int) Math.round(GEOMETRY.x(angle, GEOMETRY.iconRadius())) - CONTENT_WIDTH / 2);
            pixels(content, "top", (int) Math.round(GEOMETRY.y(angle, GEOMETRY.iconRadius())) - CONTENT_HEIGHT / 2);
            String iconId = "icon-" + slot;
            if (!(require(document, iconId) instanceof Item item))
                throw new NoSuchElementException(iconId + " must be an item element");
            this.cells.add(new Sector(root, new WheelAuiIcon(item,
                    require(document, "texture-" + slot), require(document, "name-" + slot)),
                    require(document, "sheet-" + slot), require(document, "accent-" + slot)));
        }
    }

    private static String sectorPolygon(int slot) {
        double from = WheelGeometry.sectorStart(slot) + SECTOR_GAP;
        double to = WheelGeometry.sectorStart(slot) + WheelGeometry.SECTOR_DEGREES - SECTOR_GAP;
        List<String> points = new ArrayList<>(2 * (ARC_SEGMENTS + 1));
        for (int i = 0; i <= ARC_SEGMENTS; i++)
            points.add(point(from + (to - from) * i / ARC_SEGMENTS, GEOMETRY.outerRadius()));
        for (int i = 0; i <= ARC_SEGMENTS; i++)
            points.add(point(to + (from - to) * i / ARC_SEGMENTS, GEOMETRY.innerRadius()));
        return "polygon(" + String.join(", ", points) + ")";
    }

    private static String point(double angle, double radius) {
        return Math.round(GEOMETRY.x(angle, radius)) + "px " + Math.round(GEOMETRY.y(angle, radius)) + "px";
    }

    @Override
    public void extractRenderState(@NonNull GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if (!this.pageReady()) {
            super.extractRenderState(graphics, mouseX, mouseY, partialTick);
            return;
        }
        WheelSelectionState.State state = WheelMenuController.state();
        List<WheelPage> pages = state.pages();
        int pageIndex = state.page();
        Player player = this.minecraft.player;
        List<@Nullable WheelMenuEntry> entries = WheelMenuContent.sectors(pages, pageIndex);
        int shown = pageIndex >= 0 && pageIndex < pages.size() ? pages.get(pageIndex).shown() : 0;
        double fit = Mth.clamp(WheelGeometry.ring(this.width, this.height, 1).scale(), 0.1, 1);
        style(this.ring, "transform", "scale(" + fit + ")");
        int pointed = WheelMenuController.pointedSector(mouseX, mouseY);
        for (int i = 0; i < this.cells.size(); i++)
            this.showSector(this.cells.get(i), entries.get(i), i < shown, pointed == i || WheelMenuController.armed(i), player, partialTick);

        WheelMenuEntry entry = pointed == WheelMenuContent.NONE ? null : entries.get(pointed);
        flag(this.centre, "empty", entry == null);
        if (entry != null) {
            long remaining = entry.cooldownTicks(player);
            text(this.title, IconRenderer.fit(this.font, entry.title().getString(), 110));
            text(this.note, IconRenderer.fit(this.font, (remaining > 0
                    ? Component.translatable("wheel.saturn.cooldown", WheelDuration.seconds(remaining))
                    : WheelMenuController.useHint())
                    .getString(), 110));
        }
        if (pageIndex != this.shownPage) {
            this.turn = !this.turn;
            flag(this.sectors, "turn-a", this.turn);
            flag(this.sectors, "turn-b", !this.turn);
            this.shownPage = pageIndex;
        }
        String hint = Component.translatable("wheel.saturn.page_hint", pageIndex + 1, pages.size(),
                state.pageSource().displayName(), SaturnKeyMappings.WHEEL_PREVIOUS.get().getTranslatedKeyMessage(),
                SaturnKeyMappings.WHEEL_NEXT.get().getTranslatedKeyMessage()).getString();
        text(this.page, IconRenderer.fit(this.font, hint, this.width - 24));
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        if (entry != null) {
            List<Component> lines = entry.tooltip(player);
            if (!lines.isEmpty()) graphics.setComponentTooltipForNextFrame(this.font, lines, mouseX, mouseY);
        }
    }

    private void showSector(Sector cell, @Nullable WheelMenuEntry entry, boolean visible, boolean pointed,
                            @Nullable Player player, float partialTick) {
        flag(cell.root(), "hidden", !visible);
        if (!visible) return;
        flag(cell.root(), "empty", entry == null);
        flag(cell.root(), "selected", entry != null && pointed);
        IconReference icon = entry == null ? null : entry.icon().orElse(null);
        cell.icon().show(icon, entry == null || icon != null ? "" : IconRenderer.fit(this.font, entry.title().getString(), CONTENT_WIDTH - 4));
        flag(cell.accent(), "hidden", entry == null);
        if (entry != null) style(cell.accent(), "background-color", color(entry.accentColor()));
        long remaining = entry == null ? 0 : entry.cooldownTicks(player);
        boolean unusable = entry != null && remaining <= 0 && !entry.usable(player);
        flag(cell.root(), "cooling", remaining > 0);
        flag(cell.root(), "unusable", unusable);
        if (entry == null || (remaining <= 0 && !unusable)) return;
        long length = entry.cooldownLength(player);
        double fraction = remaining <= 0 || length <= 0 ? 1 : Mth.clamp((remaining - partialTick) / length, 0, 1);
        int width = icon == null ? CONTENT_WIDTH : IconRenderer.ICON_SIZE;
        int height = icon == null ? CONTENT_HEIGHT : IconRenderer.ICON_SIZE;
        int rows = (int) Math.ceil(height * fraction);
        pixels(cell.sheet(), "left", (CONTENT_WIDTH - width) / 2);
        pixels(cell.sheet(), "top", (CONTENT_HEIGHT - height) / 2 + height - rows);
        pixels(cell.sheet(), "width", width);
        pixels(cell.sheet(), "height", rows);
    }

    @Override
    public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != 0 || !this.pageReady()) return false;
        return WheelMenuController.click(event.x(), event.y());
    }

    @Override
    public int sectorAt(double mouseX, double mouseY) {
        Document document = this.getLinkedDocument();
        if (document == null || !this.pageReady()) return WheelMenuContent.NONE;
        Rect bounds = Rect.of(this.sectors);
        if (!bounds.isDisplayed()) return WheelMenuContent.NONE;
        Position mouse = document.screenToDocumentPosition(new Position(mouseX, mouseY));
        double[] local = Base.toLocalPoint(this.sectors, mouse.x, mouse.y);
        double x = local[0] - bounds.position.x - bounds.box.getMarginLeft();
        double y = local[1] - bounds.position.y - bounds.box.getMarginTop();
        return GEOMETRY.sectorAt(x, y);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (!WheelMenuController.scrollTurnsPages() || dy == 0) return false;
        WheelMenuController.stepPage(dy > 0 ? -1 : 1);
        return true;
    }

    @Override
    public void removed() {
        WheelMenuController.screenRemoved(this);
        super.removed();
    }
}
