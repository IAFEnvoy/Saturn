package com.iafenvoy.saturn.screen.information;

import com.iafenvoy.saturn.data.information.InformationGroup;
import com.iafenvoy.saturn.data.information.model.InformationDocument;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Renders caller-supplied rows, without resolving a player, requesting data or writing a save.
 */
public final class PlayerInformationScreen extends Screen {
    private final @Nullable Screen parent;
    private final InformationDocument document;
    private final Set<Holder<InformationGroup>> selectedGroups;
    private final List<Line> lines = new ArrayList<>();
    private int scroll;

    public PlayerInformationScreen(@Nullable Screen parent, InformationDocument document) {
        this(parent, document, Set.of());
    }

    /**
     * An empty selection shows all groups and ungrouped rows.
     */
    public PlayerInformationScreen(@Nullable Screen parent, InformationDocument document, Set<Holder<InformationGroup>> groups) {
        super(Component.translatable("screen.saturn.player_information"));
        this.parent = parent;
        this.document = document;
        this.selectedGroups = Set.copyOf(groups);
    }

    @Override
    protected void init() {
        this.lines.clear();
        for (InformationScreenLine row : InformationScreenLine.collect(this.document, this.selectedGroups)) {
            int color = switch (row.appearance()) {
                case NORMAL -> 0xFFE0E4EC;
                case HEADING -> 0xFFFFD24A;
                case POSITIVE -> 0xFF55FF55;
                case WARNING -> 0xFFFFAA00;
            };
            for (FormattedCharSequence line : this.font.split(row.text(), Math.max(20, this.width - 48)))
                this.lines.add(new Line(line, row.tooltip(), color));
        }
        this.scroll = Math.clamp(this.scroll, 0, this.maximumScroll());
        this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> this.onClose())
                .bounds(this.width / 2 - 60, this.height - 28, 120, 20).build());
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics, mouseX, mouseY, partialTick);
        graphics.fill(12, 28, this.width - 12, this.height - 36, 0xCC10151D);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, 12, 0xFFFFFFFF);
        graphics.enableScissor(16, 32, this.width - 16, this.height - 40);
        for (int index = 0; index < this.lines.size(); index++) {
            int y = 34 + index * 13 - this.scroll;
            if (y + 13 < 32 || y > this.height - 40) continue;
            Line line = this.lines.get(index);
            graphics.drawString(this.font, line.text, 24, y, line.color);
            if (mouseX >= 16 && mouseX < this.width - 16 && mouseY >= Math.max(32, y) && mouseY < Math.min(this.height - 40, y + 13))
                line.tooltip.ifPresent(tooltip -> graphics.renderTooltip(this.font, tooltip, mouseX, mouseY));
        }
        graphics.disableScissor();
        for (Renderable renderable : this.renderables) renderable.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        this.scroll = Math.clamp(this.scroll - (int) Math.round(scrollY * 26), 0, this.maximumScroll());
        return true;
    }

    private int maximumScroll() {
        return Math.max(0, this.lines.size() * 13 - Math.max(0, this.height - 76));
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private record Line(FormattedCharSequence text, Optional<Component> tooltip, int color) {
    }
}
