package com.iafenvoy.saturn.screen.wheel;

import com.iafenvoy.saturn.Saturn;
import com.sighs.apricityui.init.Document;
import com.sighs.apricityui.init.Element;
import com.sighs.apricityui.screen.ApricityScreen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.NonNull;

import java.util.NoSuchElementException;

public abstract class WheelAuiScreen extends ApricityScreen {
    private Document boundDocument;
    private long boundGeneration;
    private boolean bound;

    private final Component title;

    protected WheelAuiScreen(String page, String titleKey) {
        super("saturn/wheel/" + page + ".html");
        this.title = Component.translatable(titleKey);
    }

    @Override
    public @NonNull Component getTitle() {
        return this.title;
    }

    protected abstract void bind(Document document);

    protected final boolean pageReady() {
        Document document = this.getLinkedDocument();
        if (document == null || !document.isActive()) return false;
        long generation = document.getRefreshGeneration();
        if (document != this.boundDocument || generation != this.boundGeneration) {
            this.boundDocument = document;
            this.boundGeneration = generation;
            this.bound = false;
            try {
                this.bind(document);
                this.bound = true;
            } catch (NoSuchElementException exception) {
                Saturn.LOGGER.warn("Could not bind the wheel page: {}", exception.getMessage());
            }
        }
        return this.bound;
    }

    public static Element require(Document document, String id) {
        Element element = document.getElementById(id);
        if (element == null) throw new NoSuchElementException(id);
        return element;
    }

    public static void style(Element element, String property, String value) {
        if (!value.equals(element.getInlineStylePropertyValue(property)))
            element.setInlineStyleProperty(property, value);
    }

    public static void pixels(Element element, String property, int value) {
        style(element, property, value + "px");
    }

    public static void text(Element element, String value) {
        if (!value.equals(element.getTextContent())) element.setTextContent(value);
    }

    public static void flag(Element element, String name, boolean state) {
        if (element.getClassList().contains(name) != state) element.getClassList().toggle(name, state);
    }

    public static String color(int argb) {
        return "rgba(" + (argb >> 16 & 255) + "," + (argb >> 8 & 255) + "," + (argb & 255)
                + "," + ((argb >>> 24) / 255.0) + ")";
    }

    // Wheel geometry and input use Minecraft GUI coordinates.
    @Override
    public final boolean handleViewportZoom(boolean zoomIn) {
        return false;
    }

    @Override
    public final boolean resetViewportZoom() {
        return false;
    }

    @Override
    public final boolean isInGameUi() {
        return true;
    }

    @Override
    public void removed() {
        this.boundDocument = null;
        this.bound = false;
        super.removed();
    }
}
