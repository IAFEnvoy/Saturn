package com.iafenvoy.saturn.screen.wheel;

import com.iafenvoy.saturn.data.IconReference;
import com.sighs.apricityui.element.Item;
import com.sighs.apricityui.init.Element;
import org.jspecify.annotations.Nullable;

import java.util.Objects;

public final class WheelAuiIcon {
    private final Item item;
    private final Element texture;
    private final Element name;
    private @Nullable IconReference shown;

    public WheelAuiIcon(Item item, Element texture, Element name) {
        this.item = item;
        this.texture = texture;
        this.name = name;
    }

    public void show(@Nullable IconReference icon, String label) {
        if (!Objects.equals(this.shown, icon)) {
            this.shown = icon;
            if (icon != null && icon.item().isPresent()) {
                this.item.setIngredientStack(icon.item().orElseThrow().create());
                WheelAuiScreen.flag(this.item, "hidden", false);
            } else {
                this.item.clearDrivenState(Item.Source.INGREDIENT);
                WheelAuiScreen.flag(this.item, "hidden", true);
            }
            if (icon != null && icon.texture().isPresent()) {
                this.texture.setAttribute("src", icon.texture().orElseThrow().toString());
                WheelAuiScreen.flag(this.texture, "hidden", false);
            } else {
                this.texture.removeAttribute("src");
                WheelAuiScreen.flag(this.texture, "hidden", true);
            }
            WheelAuiScreen.flag(this.name, "hidden", icon != null);
        }
        WheelAuiScreen.text(this.name, label);
    }
}
