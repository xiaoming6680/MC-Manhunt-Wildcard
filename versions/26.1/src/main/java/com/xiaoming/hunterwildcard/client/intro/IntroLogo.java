package com.xiaoming.hunterwildcard.client.intro;

import com.xiaoming.hunterwildcard.HunterWildcardMod;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * The mod's title (MANHUNT in stone blocks, WILDCARD on a lime card), drawn by scripts/make_title_assets.py as two
 * layers on one canvas of {@link #W} x {@link #H} units (4 texels each, padded to 256 x 64 like the vanilla title):
 * the letters alone and the card alone, the card drawn over the letters giving the whole title. They live in the
 * mod's namespace, so a resource pack replacing the vanilla title does not change the tutorial or the title screen.
 */
public final class IntroLogo {
    public static final int W = 256;
    public static final int H = 51;
    /**
     * The card's lime face on the canvas, in units. Its outline reaches 1.5 units further out; below the face, the
     * underside and the outline take 4 units.
     */
    public static final float CARD_X = 77.0F;
    public static final float CARD_Y = 30.5F;
    public static final float CARD_W = 101.0F;
    public static final float CARD_FACE_H = 16.5F;

    private static final Identifier LETTERS = texture("title_letters");
    private static final Identifier CARD = texture("title_card");

    private IntroLogo() {
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(HunterWildcardMod.MOD_ID, "textures/gui/intro/" + name + ".png");
    }

    /** The letters with the canvas's top left at (x, y), {@code k} GUI pixels per unit, tinted by {@code color}. */
    public static void letters(GuiGraphicsExtractor g, float x, float y, float k, int color) {
        draw(g, LETTERS, x, y, k, color);
    }

    /** The card (lime face, outline and sides) with the canvas's top left at (x, y). */
    public static void card(GuiGraphicsExtractor g, float x, float y, float k, int color) {
        draw(g, CARD, x, y, k, color);
    }

    private static void draw(GuiGraphicsExtractor g, Identifier texture, float x, float y, float k, int color) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(k, k);
        g.blit(RenderPipelines.GUI_TEXTURED, texture, 0, 0, 0.0F, 0.0F, W, H, W, 64, color);
        g.pose().popMatrix();
    }
}
