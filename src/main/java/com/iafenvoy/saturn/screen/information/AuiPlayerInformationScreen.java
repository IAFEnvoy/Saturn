package com.iafenvoy.saturn.screen.information;

import com.iafenvoy.saturn.Saturn;
import com.iafenvoy.saturn.data.information.InformationGroup;
import com.iafenvoy.saturn.data.information.model.InformationDocument;
import com.sighs.apricityui.init.Document;
import com.sighs.apricityui.init.Element;
import com.sighs.apricityui.layout.Position;
import com.sighs.apricityui.screen.ApricityScreen;
import com.sighs.apricityui.style.Cursor;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HexFormat;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

final class AuiPlayerInformationScreen extends ApricityScreen {
    private final @Nullable Screen parent;
    private final List<InformationScreenLine> lines;
    private final Map<Element, Component> tooltips = new IdentityHashMap<>();
    private @Nullable Document boundDocument;
    private long boundGeneration;

    AuiPlayerInformationScreen(@Nullable Screen parent, InformationDocument document, Set<Holder<InformationGroup>> groups) {
        super("saturn/information/information.html");
        this.parent = parent;
        this.lines = InformationScreenLine.collect(document, groups);
        this.setShowDefaultBackground(true);
    }

    @Override
    public Component getTitle() {
        return Component.translatable("screen.saturn.player_information");
    }

    @Override
    protected void init() {
        super.init();
        this.bind();
    }

    private @Nullable Document bind() {
        Document document = this.getLinkedDocument();
        if (document == null || !document.isActive()) return null;
        long generation = document.getRefreshGeneration();
        if (document == this.boundDocument && generation == this.boundGeneration) return document;
        this.boundDocument = document;
        this.boundGeneration = generation;
        this.tooltips.clear();

        Element rows = document.getElementById("information-rows");
        Element done = document.getElementById("information-done");
        if (rows == null || done == null) {
            Saturn.LOGGER.warn("Missing rows or Done button in the AUI information page");
            return document;
        }
        done.addEventListener("click", _ -> this.onClose());
        for (InformationScreenLine line : this.lines) {
            Element row = new Element(document, "div");
            row.setAttribute("class", "information-row information-" + line.appearance().name().toLowerCase(Locale.ROOT));
            line.text().visit((style, text) -> {
                if (!text.isEmpty()) addText(row, style, text);
                return Optional.empty();
            }, Style.EMPTY);
            line.tooltip().ifPresent(tooltip -> this.tooltips.put(row, tooltip));
            rows.appendChild(row);
        }
        return document;
    }

    private static void addText(Element row, Style style, String text) {
        Element span = new Element(row.getOwnerDocument(), "span");
        span.setTextContent(text);
        if (style.getColor() != null)
            span.setInlineStyleProperty("color", "#" + HexFormat.of().toHexDigits(style.getColor().getValue(), 6));
        if (style.isBold()) span.setInlineStyleProperty("font-weight", "bold");
        if (style.isItalic()) span.setInlineStyleProperty("font-style", "italic");
        if (style.isUnderlined() || style.isStrikethrough()) {
            String decoration = (style.isUnderlined() ? "underline " : "") + (style.isStrikethrough() ? "line-through" : "");
            span.setInlineStyleProperty("text-decoration-line", decoration.trim());
        }
        row.appendChild(span);
    }

    @Override
    public void extractRenderState(@NotNull GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        Document document = this.bind();
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        // Leave pending layout to AUI's render pass so tooltip hover never forces an opening-time commit.
        if (document == null || this.tooltips.isEmpty()) return;
        if (document.getLayout().hasPendingCommit() || document.getLayout().needsInitialFullCommit()) return;
        Position pointer = document.screenToDocumentPosition(new Position(mouseX, mouseY));
        for (Element hit = document.hitTest(pointer); hit != null; hit = hit.getParentElement()) {
            Component tooltip = this.tooltips.get(hit);
            if (tooltip != null) {
                graphics.setTooltipForNextFrame(this.font, tooltip, mouseX, mouseY);
                break;
            }
        }
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }

    @Override
    public void removed() {
        this.boundDocument = null;
        this.tooltips.clear();
        super.removed();
        Cursor.resetToDefault();
    }
}
