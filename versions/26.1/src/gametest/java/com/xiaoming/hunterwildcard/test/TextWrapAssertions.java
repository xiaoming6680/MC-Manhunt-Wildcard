package com.xiaoming.hunterwildcard.test;

import com.google.gson.JsonObject;
import com.xiaoming.hunterwildcard.client.console.Ui;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.Font;

/**
 * How the mod's Chinese strings wrap in {@link Ui#wrap}, which the console, the HUD cards and the tutorial share. An
 * opening quote or bracket stays with the text it opens: in the tutorial's last step a line ending 单击「 with
 * 开始对局」 on the next read as a stray mark. Every Chinese string, wrapped at a range of widths, has no line but its
 * last ending on one. The strings are read from the JAR, so every key is checked whatever the game language is.
 */
final class TextWrapAssertions {
    /** The marks that open: the same set {@link Ui#wrap} keeps off a line's end. */
    private static final String OPENING = "（「『《〈【“‘(";

    private TextWrapAssertions() {
    }

    static void run(ClientGameTestContext c) {
        JsonObject zh = CardTextAssertions.load("zh_cn");
        c.runOnClient(client -> {
            Font font = client.font;
            List<String> stray = new ArrayList<>();
            for (String key : zh.keySet()) {
                String text = zh.get(key).getAsString();
                for (int max = 80; max <= 320; max += 10) {
                    List<String> lines = Ui.wrap(font, text, max, 200);
                    for (int i = 0; i < lines.size() - 1; i++) {
                        String line = lines.get(i);
                        if (!line.isEmpty() && OPENING.indexOf(line.charAt(line.length() - 1)) >= 0) {
                            stray.add(key + " at " + max + ": " + line + " / " + lines.get(i + 1));
                        }
                    }
                }
            }
            if (!stray.isEmpty()) {
                throw new AssertionError(stray.size() + " lines end on an opening mark, e.g. "
                        + stray.subList(0, Math.min(5, stray.size())));
            }
        });
    }
}
