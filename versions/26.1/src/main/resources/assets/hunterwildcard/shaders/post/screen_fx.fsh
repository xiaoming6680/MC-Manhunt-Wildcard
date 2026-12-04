#version 330

// Screen effects over the world (the HUD is drawn after them): the kill flash, the hit of a wildcard's face and the
// heavy turning points of the round.
// Their strengths change every frame, but the uniforms of a post chain are fixed when it loads, so they come from the
// 3x1 texture ParamsSampler that ScreenFx writes each frame (0..1 per channel):
//   pixel 0: r = punch (zoom-in and colour split of the kill), g = lime grade, b = dark edges
//   pixel 1: r, g = shake (0.5 is still), b = white flash
//   pixel 2: r = the dip after the flash, g = red and blue swapped

uniform sampler2D InSampler;
uniform sampler2D ParamsSampler;

in vec2 texCoord;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

out vec4 fragColor;

// Ui.LIME, Ui.INK and Ui.PAPER. The lime grade maps the dark parts to ink and the bright parts to lime, so the view
// keeps its light and shade instead of turning into one flat colour.
const vec3 Lime = vec3(0.831, 1.0, 0.165);
const vec3 Ink = vec3(0.039, 0.039, 0.063);
const vec3 Paper = vec3(0.929, 0.922, 0.894);
const vec3 Luma = vec3(0.299, 0.587, 0.114);
const int Taps = 12;

vec3 split(vec2 uv, vec2 shift) {
    return vec3(texture(InSampler, uv + shift).r, texture(InSampler, uv).g, texture(InSampler, uv - shift).b);
}

void main() {
    vec4 kill = texelFetch(ParamsSampler, ivec2(0, 0), 0);
    vec4 hit = texelFetch(ParamsSampler, ivec2(1, 0), 0);
    vec4 after = texelFetch(ParamsSampler, ivec2(2, 0), 0);
    float punch = kill.r;
    float tint = kill.g;
    float edges = kill.b;
    float white = hit.b;
    float dark = after.r;
    float swapRB = after.g;

    // Distances in screen heights, so the darkened edges stay round on any window.
    float aspect = OutSize.x / OutSize.y;
    vec2 d = texCoord - 0.5;
    float r = length(vec2(d.x * aspect, d.y));
    vec2 dir = r > 0.0001 ? d / r : vec2(0.0);

    // The view is pushed toward the centre and shaken (at most 1.5 % of the screen height), then settles.
    vec2 shake = (hit.rg - 0.5) * 2.0 * 0.015 * vec2(1.0 / aspect, 1.0);
    vec2 uv = 0.5 + d * (1.0 - 0.06 * punch) + shake;

    // Colour fringes grow toward the edges.
    vec2 shift = dir * r * 0.015 * punch;

    vec3 color;
    float streak = 0.06 * punch;
    if (streak > 0.001) {
        // Zoom blur: the picture smeared toward the centre, as if it rushed in from the middle of the screen.
        color = vec3(0.0);
        for (int i = 0; i < Taps; i++) {
            float t = float(i) / float(Taps - 1);
            color += split(0.5 + (uv - 0.5) * (1.0 - streak * t), shift);
        }
        color /= float(Taps);
    } else {
        color = split(uv, shift);
    }

    // The sides trade colours: red for blue, for a frame or two when the rules change.
    color = mix(color, color.bgr, swapRB);

    float l = dot(color, Luma);
    color = mix(color, mix(Ink, Lime, smoothstep(0.02, 0.85, l)), tint);

    // Right after a strike the view dips darker for a moment, so the flash stands out against what follows.
    color *= 1.0 - dark;
    // The white of a lightning strike: the view is overexposed and lifted toward paper white. The bright parts burn
    // out first; the dark parts keep their shapes until the flash is near its peak.
    color = color * (1.0 + 1.5 * white) + Paper * 0.5 * white;

    color *= 1.0 - edges * smoothstep(0.35, 1.0, r);
    fragColor = vec4(min(color, vec3(1.0)), 1.0);
}
