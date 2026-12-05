package com.iafenvoy.saturn.screen.information;

import com.iafenvoy.saturn.data.information.InformationGroup;
import com.iafenvoy.saturn.data.information.InformationText;
import com.iafenvoy.saturn.data.information.model.InformationDocument;
import com.iafenvoy.saturn.data.information.model.InformationEntry;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

record InformationScreenLine(Component text, Optional<Component> tooltip, Appearance appearance) {
    static List<InformationScreenLine> collect(InformationDocument document, Set<Holder<InformationGroup>> groups) {
        List<InformationScreenLine> lines = new ArrayList<>();
        for (Holder<InformationGroup> group : document.groups()) {
            if (!groups.isEmpty() && !groups.contains(group)) continue;
            lines.add(new InformationScreenLine(group.value().title(), Optional.empty(), Appearance.HEADING));
            addRows(lines, document.rows(group));
        }
        if (groups.isEmpty()) {
            List<InformationEntry> ungrouped = document.rows().stream().filter(row -> row.groups().isEmpty()).toList();
            if (!ungrouped.isEmpty()) {
                lines.add(new InformationScreenLine(Component.translatable("info.saturn.group.ungrouped"), Optional.empty(), Appearance.HEADING));
                addRows(lines, ungrouped);
            }
        }
        if (lines.isEmpty())
            lines.add(new InformationScreenLine(Component.translatable("info.saturn.empty"), Optional.empty(), Appearance.NORMAL));
        return List.copyOf(lines);
    }

    private static void addRows(List<InformationScreenLine> lines, List<InformationEntry> rows) {
        for (InformationEntry row : rows) {
            Appearance appearance = switch (row.tone()) {
                case NORMAL -> Appearance.NORMAL;
                case POSITIVE -> Appearance.POSITIVE;
                case WARNING -> Appearance.WARNING;
            };
            Optional<Component> tooltip = row.tooltip();
            for (Component text : InformationText.lines(row))
                lines.add(new InformationScreenLine(text, tooltip, appearance));
        }
    }

    enum Appearance {
        NORMAL, HEADING, POSITIVE, WARNING
    }
}
