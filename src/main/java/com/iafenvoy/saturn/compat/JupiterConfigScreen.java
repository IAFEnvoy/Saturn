package com.iafenvoy.saturn.compat;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableCommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.iafenvoy.jupiter.compat.forgeconfigspec.NightConfigHolder;
import com.iafenvoy.jupiter.config.ConfigSide;
import com.iafenvoy.jupiter.config.container.AbstractConfigContainer;
import com.iafenvoy.jupiter.render.screen.JupiterScreen;
import com.iafenvoy.saturn.Saturn;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@ApiStatus.Internal
public final class JupiterConfigScreen {
    private JupiterConfigScreen() {
    }

    public static Screen create(Screen parent) {
        return JupiterScreen.getConfigScreen(parent, new LocalConfig(), true);
    }

    private static final class LocalConfig extends AbstractConfigContainer {
        private final List<NightConfigHolder> files = new ArrayList<>();

        private LocalConfig() {
            super(ResourceLocation.fromNamespaceAndPath(Saturn.MOD_ID, "config"), Component.translatable("config.saturn.title"));
            List<ModConfig> configs = ModConfigs.getModConfigs(Saturn.MOD_ID);
            for (ModConfig config : configs)
                if (config.getType() == ModConfig.Type.CLIENT)
                    this.addTabs(config, ConfigSide.CLIENT, "wheel", "resource_bars");
            for (ModConfig config : configs)
                if (config.getType() == ModConfig.Type.COMMON) this.addTabs(config, ConfigSide.COMMON, "commands");
        }

        private void addTabs(ModConfig config, ConfigSide side, String... names) {
            IConfigSpec.ILoadedConfig loaded = config.getLoadedConfig();
            if (loaded == null || !(config.getSpec() instanceof ModConfigSpec spec)) return;
            List<Section> sections = new ArrayList<>();
            NightConfigHolder holder = new NightConfigHolder(Saturn.MOD_ID, side, config.getFileName(),
                    spec.getSpec(), loaded.config(), () -> saveFile(config, spec, sections));
            for (String name : names) {
                UnmodifiableConfig defaults = spec.getSpec().get(name);
                CommentedConfig original = CommentedConfig.copy(loaded.config().<CommentedConfig>get(name));
                CommentedConfig draft = CommentedConfig.copy(original);
                sections.add(new Section(name, original, draft));
                this.configTabs.add(holder.buildGroup(name, Component.translatable("config.saturn." + name), defaults, draft));
            }
            this.files.add(holder);
        }

        private static void saveFile(ModConfig config, ModConfigSpec spec, List<Section> sections) {
            IConfigSpec.ILoadedConfig loaded = config.getLoadedConfig();
            if (loaded == null) return;
            boolean changed = false;
            for (Section section : sections) changed |= section.applyTo(loaded.config());
            if (changed) {
                // Jupiter writes through NightConfig, so invalidate the NeoForge value caches before firing Reloading.
                spec.afterReload();
                loaded.save();
            }
        }

        @Override
        public String getPath() {
            return "config/";
        }

        @Override
        public void init() {
        }

        @Override
        public void load() {
        }

        @Override
        public void save() {
            this.files.forEach(NightConfigHolder::save);
        }
    }

    private record Section(String name, UnmodifiableCommentedConfig original, CommentedConfig draft) {
        boolean applyTo(CommentedConfig config) {
            CommentedConfig target = config.get(this.name);
            boolean changed = false;
            for (CommentedConfig.Entry entry : this.draft.entrySet()) {
                String key = entry.getKey();
                Object value = entry.getValue();
                if (Objects.equals(value, this.original.get(key)) || Objects.equals(value, target.get(key))) continue;
                target.set(key, value);
                changed = true;
            }
            return changed;
        }
    }
}
