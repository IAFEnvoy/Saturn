package com.iafenvoy.saturn.compat.jade;

import com.iafenvoy.saturn.Saturn;
import com.iafenvoy.saturn.data.resource.Resource;
import com.iafenvoy.saturn.data.resourcebar.ResourceBarContext.Layout;
import com.iafenvoy.saturn.registry.SaturnResourceKeys;
import com.iafenvoy.saturn.screen.resourcebar.ResourceBarOverlay;
import com.iafenvoy.saturn.screen.resourcebar.ResourceBarRenderState;
import com.iafenvoy.saturn.util.DefinitionText;
import com.iafenvoy.saturn.util.TooltipText;
import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceKey;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import snownee.jade.impl.ObjectDataCenter;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IEntityComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.ui.BoxStyle;
import snownee.jade.api.ui.IElementHelper;
import snownee.jade.impl.ui.BoxElement;
import snownee.jade.overlay.OverlayRenderer;
import snownee.jade.overlay.WailaTickHandler;

import java.util.List;

public enum EntityResourceBarComponentProvider implements IEntityComponentProvider {
    INSTANCE;

    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(Saturn.MOD_ID, "entity_resource_bars");

    @Override
    public void appendTooltip(ITooltip tooltip, EntityAccessor accessor, IPluginConfig config) {
        if (!(accessor.getRawEntity() instanceof LivingEntity entity)) return;
        List<ResourceBarRenderState> targetBars = ResourceBarOverlay.row(entity, Layout.TARGET_OVERLAY);
        if (targetBars.isEmpty()) return;

        ITooltip rows = IElementHelper.get().tooltip();
        HolderLookup.RegistryLookup<Resource> resources = entity.registryAccess().lookupOrThrow(SaturnResourceKeys.RESOURCE);
        for (ResourceBarRenderState bar : targetBars) add(rows, bar, resources.get(ResourceKey.create(SaturnResourceKeys.RESOURCE, bar.id())).isPresent());
        tooltip.add(IElementHelper.get().box(rows, BoxStyle.getTransparent()).tag(ID));
    }

    private static void add(ITooltip rows, ResourceBarRenderState bar, boolean registeredResource) {
        Component name = registeredResource ? DefinitionText.nameOrId(SaturnResourceKeys.RESOURCE, bar.id())
                : bar.name().orElseGet(() -> Component.literal(bar.id().toString()));
        // Jade tracks progress animations by element tag. Each resource and bar index needs its own tag.
        ResourceLocation tag = ID.withSuffix("/" + bar.id().getNamespace() + "/" + bar.id().getPath() + "/" + bar.index());
        IElementHelper elements = IElementHelper.get();
        rows.add(elements.progress((float) bar.percentage(), label(bar, name), elements.progressStyle(),
                BoxStyle.getNestedBox(), false).tag(tag));
    }

    private static Component label(ResourceBarRenderState bar, Component name) {
        String value = switch (bar.valueDisplay()) {
            case NONE -> "";
            case CURRENT -> TooltipText.number(bar.current());
            case CURRENT_AND_MAXIMUM -> TooltipText.number(bar.current()) + " / " + TooltipText.number(bar.maximum());
            case PERCENTAGE -> TooltipText.number(bar.percentage() * 100.0D) + "%";
        };
        return value.isEmpty() ? name : name.copy().append("  ").append(value);
    }

    public static boolean showingTargetBars() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen != null || !(minecraft.crosshairPickEntity instanceof LivingEntity target)) return false;
        WailaTickHandler handler = WailaTickHandler.instance();
        BoxElement box = handler.rootElement;
        return box != null && ObjectDataCenter.get() instanceof EntityAccessor entity
                && entity.getRawEntity() == target && !box.getTooltip().get(ID).isEmpty()
                && OverlayRenderer.shouldShow() && OverlayRenderer.shouldShowImmediately(box);
    }

    @Override
    public ResourceLocation getUid() {
        return ID;
    }
}
