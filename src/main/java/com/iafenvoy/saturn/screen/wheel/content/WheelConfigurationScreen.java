package com.iafenvoy.saturn.screen.wheel.content;

import com.iafenvoy.saturn.api.wheel.WheelMenuEntry;
import com.iafenvoy.saturn.registry.SaturnKeyMappings;
import com.iafenvoy.saturn.render.IconRenderer;
import com.iafenvoy.saturn.runtime.wheel.WheelLayout;
import com.iafenvoy.saturn.screen.wheel.WheelConfigurationLayout;
import com.iafenvoy.saturn.screen.wheel.WheelScreens;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

import java.util.List;

public final class WheelConfigurationScreen extends Screen {
    private static final int CELL = WheelConfigurationLayout.CELL, STEP = WheelConfigurationLayout.STEP;
    private final WheelConfigurationState state = new WheelConfigurationState(Minecraft.getInstance().player);

    public WheelConfigurationScreen() {
        super(Component.translatable("screen.saturn.wheel_configuration"));
    }

    public static boolean open() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) return false;
        minecraft.setScreen(WheelScreens.configuration());
        return true;
    }

    @Override
    protected void init() {
        this.state.resize(this.width, this.height);
        this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> this.onClose())
                .bounds(this.width / 2 - 40, this.height - 26, 80, 20).build());
    }

    // In-game UI: the translucent gradient rather than the blurred menu background, so the configured wheel keeps
    // the game readable behind it.
    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderTransparentBackground(graphics);
        WheelConfigurationLayout layout = this.state.layout();
        IconRenderer.renderName(graphics, this.font, this.title, this.width / 2, 12, this.width - 12);
        if (!layout.compact())
            IconRenderer.renderName(graphics, this.font, Component.translatable("wheel.saturn.configuration_hint"), this.width / 2, 28, this.width - 12);
        graphics.enableScissor(layout.left(), layout.top(), layout.left() + layout.columns() * STEP, layout.bottom());
        for (int i = 0; i < this.state.options().size(); i++) {
            int y = layout.top() + i / layout.columns() * STEP - this.state.scroll();
            if (y + CELL <= layout.top() || y >= layout.bottom()) continue;
            this.cell(graphics, this.state.options().get(i), layout.left() + i % layout.columns() * STEP, y, this.state.selected(i), false);
        }
        graphics.disableScissor();
        if (this.state.maximumScroll() > 0) {
            int x = this.state.scrollbarX();
            int thumb = this.state.thumbHeight();
            int y = layout.top() + this.state.thumbOffset();
            graphics.fill(x, layout.top(), x + 3, layout.bottom(), 0x80303A48);
            graphics.fill(x, y, x + 3, y + thumb, 0xFFB0B8C8);
        }
        if (this.state.options().isEmpty())
            IconRenderer.renderName(graphics, this.font, Component.translatable("wheel.saturn.pool.empty"), this.width / 2, layout.top() + 12, this.width - 16);
        for (int i = 0; i < WheelLayout.SLOTS; i++) {
            int x = layout.left() + i % layout.columns() * STEP, y = layout.slotY(i);
            this.cell(graphics, this.state.entry(i), x, y, false, this.state.stale(i));
            graphics.drawString(this.font, Integer.toString(i + 1), x + 1, y + 1, 0xFFB0B8C8, true);
            KeyMapping key = SaturnKeyMappings.WHEEL_SLOTS.get(i).get();
            if (!layout.compact() && !key.isUnbound())
                IconRenderer.renderName(graphics, this.font, key.getTranslatedKeyMessage(), x + CELL / 2, y + CELL + 6, CELL);
        }
        List<Component> lines = this.state.tooltip(this.minecraft.player, mouseX, mouseY);
        if (!lines.isEmpty()) graphics.renderComponentTooltip(this.font, lines, mouseX, mouseY);
        for (Renderable renderable : this.renderables) renderable.render(graphics, mouseX, mouseY, partialTick);
    }

    private void cell(GuiGraphics graphics, WheelMenuEntry entry, int x, int y, boolean selected, boolean stale) {
        graphics.fill(x, y, x + CELL, y + CELL, 0xD018202C);
        graphics.renderOutline(x, y, CELL, CELL, selected ? 0xFFFFD24A : stale ? 0xFFE07070 : 0xFF586278);
        if (entry == null) return;
        IconRenderer.renderOrName(graphics, this.font, entry.icon(), entry.title(), x, y, CELL);
        graphics.fill(x + 1, y + CELL - 3, x + CELL - 1, y + CELL - 1, entry.accentColor());
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return super.mouseClicked(mouseX, mouseY, button) || this.state.click(mouseX, mouseY, button);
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
        return this.state.scroll(y, dy);
    }

    @Override
    public void removed() {
        this.state.save(this.minecraft);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
