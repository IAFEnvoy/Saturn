package com.iafenvoy.saturn.screen.information;

import com.iafenvoy.saturn.api.playerview.PlayerView;
import com.iafenvoy.saturn.data.information.InformationGroup;
import com.iafenvoy.saturn.data.information.PlayerInformation;
import com.iafenvoy.saturn.data.information.model.InformationContext;
import com.iafenvoy.saturn.data.information.model.InformationDocument;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Holder;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

public final class PlayerInformationScreens {
    private PlayerInformationScreens() {
    }

    public static Screen create(@Nullable Screen parent, PlayerView view) {
        return create(parent, PlayerInformation.collectAll(view), Set.of());
    }

    public static Screen create(@Nullable Screen parent, PlayerView view, Holder<InformationGroup> group) {
        return create(parent, PlayerInformation.collect(view, group), Set.of(group));
    }

    public static Screen create(@Nullable Screen parent, PlayerView view, InformationContext context, Set<Holder<InformationGroup>> groups) {
        return create(parent, groups.isEmpty() ? PlayerInformation.collectAll(view, context) : PlayerInformation.collect(view, context, groups), groups);
    }

    /**
     * An empty selection shows all groups and ungrouped rows.
     */
    public static Screen create(@Nullable Screen parent, InformationDocument document, Set<Holder<InformationGroup>> groups) {
        return ModList.get().isLoaded("apricityui") ? Apricity.create(parent, document, groups)
                : new PlayerInformationScreen(parent, document, groups);
    }

    // Resolve the optional screen class only after the installed-mod check.
    private static final class Apricity {
        private static Screen create(@Nullable Screen parent, InformationDocument document, Set<Holder<InformationGroup>> groups) {
            return new AuiPlayerInformationScreen(parent, document, groups);
        }
    }
}
