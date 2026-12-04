package com.xiaoming.hunterwildcard.client.title;

import com.xiaoming.hunterwildcard.client.intro.IntroLogo;

/**
 * Where the settled title screen puts things, for a screen of {@code w} by {@code h} GUI pixels: the marquee along the
 * top, the logo, the horizon just under it with the floor below, the button column standing on the floor and the footer
 * along the bottom.
 *
 * @param k       GUI pixels per logo unit, in quarter steps so the logo's unit grid stays even
 * @param logoX   left of the logo canvas
 * @param logoY   top of the logo canvas
 * @param horizon the horizon line
 * @param colX    left of the button column
 * @param colW    width of the button column
 * @param rowsY   top of the first button row
 */
record TitleLayout(int w, int h, float k, float logoX, float logoY, int horizon, int colX, int colW, int rowsY) {
    static final int MARQUEE_H = 11;
    static final int ROW_H = 18;
    static final int ROW_GAP = 4;

    static TitleLayout of(int w, int h) {
        float fit = Math.min((w - 48) / (float) IntroLogo.W, h * 0.27F / IntroLogo.H);
        float k = Math.clamp((float) Math.floor(fit * 4) / 4.0F, 0.75F, 1.75F);
        float logoX = Math.round(w / 2.0F - IntroLogo.W * k / 2);
        float logoY = Math.max(MARQUEE_H + 6, Math.round(h * 0.08F));
        int horizon = Math.round(logoY + IntroLogo.H * k) + 8;
        int colW = Math.min(200, Math.round(w * 0.44F));
        int colX = w / 2 - colW / 2;
        return new TitleLayout(w, h, k, logoX, logoY, horizon, colX, colW, horizon + 10);
    }

    float logoBottom() {
        return logoY + IntroLogo.H * k;
    }

    /** The lime face of the logo's card: {x, y, width, height}. */
    int[] card() {
        return new int[]{Math.round(logoX + IntroLogo.CARD_X * k), Math.round(logoY + IntroLogo.CARD_Y * k),
                Math.round(IntroLogo.CARD_W * k), Math.round(IntroLogo.CARD_FACE_H * k)};
    }

    /** Top of button row {@code i}. */
    int rowY(int i) {
        return rowsY + i * (ROW_H + ROW_GAP);
    }

    /** Top of the footer's two lines. */
    int footerY() {
        return h - 22;
    }
}
