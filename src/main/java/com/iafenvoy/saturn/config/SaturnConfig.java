package com.iafenvoy.saturn.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * The NeoForge specs for Saturn's command aliases, resource bars and wheel settings.
 */
public final class SaturnConfig {
    public static final ModConfigSpec COMMON_SPEC;
    public static final ModConfigSpec.BooleanValue INFORMATION_ROOT;
    public static final ModConfigSpec.BooleanValue PROFILER_ROOT;
    public static final ModConfigSpec.BooleanValue ABILITY_ROOT;
    public static final ModConfigSpec.BooleanValue TRIGGERS_ROOT;
    public static final ModConfigSpec.BooleanValue RESOURCE_ROOT;
    public static final ModConfigSpec.BooleanValue REGISTRIES_ROOT;
    public static final ModConfigSpec.BooleanValue ATTACHMENT_ROOT;

    public static final ModConfigSpec CLIENT_SPEC;
    public static final ModConfigSpec.BooleanValue SHOW_NAMES;
    public static final ModConfigSpec.BooleanValue ICONS_IN_CENTER;

    public static final ModConfigSpec.BooleanValue WHEEL_HOLD;
    public static final ModConfigSpec.BooleanValue WHEEL_SCROLL_SWITCH;
    public static final ModConfigSpec.BooleanValue WHEEL_WRAP_PAGES;

    static {
        ModConfigSpec.Builder common = new ModConfigSpec.Builder();
        common.comment("Whether each node is also registered at the top level, next to /saturn.",
                        "A literal another mod already owns at that level is skipped, with one log line.")
                .push("commands");
        INFORMATION_ROOT = root(common, "information");
        PROFILER_ROOT = root(common, "profiler");
        ABILITY_ROOT = root(common, "ability");
        TRIGGERS_ROOT = root(common, "triggers");
        RESOURCE_ROOT = root(common, "resource");
        REGISTRIES_ROOT = root(common, "registries");
        ATTACHMENT_ROOT = root(common, "attachment");
        common.pop();
        COMMON_SPEC = common.build();

        ModConfigSpec.Builder client = new ModConfigSpec.Builder();
        client.comment("How the resource bars are drawn.").push("resource_bars");
        SHOW_NAMES = client.comment("Draw the resource name beside each bar.")
                .translation("config.saturn.resource_bars.show_names")
                .define("show_names", true);
        ICONS_IN_CENTER = client.comment("Draw the two icon slots in the middle of the fill instead of on its sides.")
                .translation("config.saturn.resource_bars.icons_in_center")
                .define("icons_in_center", false);
        client.pop();
        client.push("wheel");
        WHEEL_HOLD = client.comment("Hold the wheel key to keep it open; false toggles it on each press.")
                .translation("config.saturn.wheel.hold").define("hold", true);
        WHEEL_SCROLL_SWITCH = client.comment("Turn wheel pages with the mouse wheel.")
                .translation("config.saturn.wheel.scroll_switch").define("scroll_switch", true);
        WHEEL_WRAP_PAGES = client.comment("Wrap from the last wheel page to the first.")
                .translation("config.saturn.wheel.wrap_pages").define("wrap_pages", true);
        client.pop();
        CLIENT_SPEC = client.build();
    }

    private SaturnConfig() {
    }

    private static ModConfigSpec.BooleanValue root(ModConfigSpec.Builder builder, String command) {
        return builder.comment("Register /" + command + " as well as /saturn " + command + ".")
                .translation("config.saturn.commands." + command)
                .define(command, true);
    }
}
