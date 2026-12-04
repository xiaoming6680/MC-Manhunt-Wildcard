"""Generates the textures and sounds of the mod's world effects (teleport bursts, the bomb fuse) and two HUD cues.

Writes, under versions/26.1/src/main/resources/assets/hunterwildcard:
    textures/effect/fx_soft.png   soft band profile across u, for columns, rings and streaks
    textures/effect/fx_dot.png    a round soft dot, for points of light
    sounds/fx/blink_out.ogg       a player vanishing: a swell pulled upwards that stops short
    sounds/fx/blink_in.ogg        a player appearing: a bright pop falling into a low thump
    sounds/fx/bomb_beep.ogg       one beep of a thrown bomb's fuse
    sounds/ui/riser.ogg           five seconds rising to a wildcard's reveal, cut off at the top
    sounds/ui/impact.ogg          the hit of a wildcard's face and of a turning point of the round

Everything is synthesised here, so the files carry no third-party rights. The sounds are mono so that Minecraft
places them in the world (stereo files play without distance or direction); the HUD cues play without a position.
New sounds go after the old ones in main(), so the random numbers each old sound draws stay the same.

Usage:
    python -I scripts/make_fx_assets.py <ffmpeg.exe>

Needs numpy, scipy and Pillow.
"""
import os
import subprocess
import sys
import tempfile
import wave

import numpy as np
from PIL import Image
from scipy import signal

RATE = 48000
RNG = np.random.default_rng(20261203)
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "versions", "26.1", "src", "main", "resources",
                    "assets", "hunterwildcard")


def n_of(seconds):
    return int(round(RATE * seconds))


def t_axis(seconds):
    return np.arange(n_of(seconds)) / RATE


def chirp(f0, f1, seconds, curve=1.0):
    """A sine sweeping from f0 to f1 Hz; curve > 1 stays near f0 longer."""
    t = t_axis(seconds)
    frac = (t / seconds) ** curve
    freq = f0 + (f1 - f0) * frac
    return np.sin(2 * np.pi * np.cumsum(freq) / RATE)


def band_noise(seconds, low, high):
    sos = signal.butter(4, [low, high], btype="bandpass", fs=RATE, output="sos")
    return signal.sosfilt(sos, RNG.standard_normal(n_of(seconds)))


def swept_noise(seconds, f0, f1, q=4.0):
    """White noise through a band-pass whose centre sweeps from f0 to f1, processed in short blocks."""
    noise = RNG.standard_normal(n_of(seconds))
    out = np.zeros_like(noise)
    block = 256
    zi = None
    for start in range(0, len(noise), block):
        frac = start / len(noise)
        centre = f0 * (f1 / f0) ** frac
        width = centre / q
        sos = signal.butter(2, [max(30, centre - width / 2), min(RATE / 2 - 100, centre + width / 2)],
                            btype="bandpass", fs=RATE, output="sos")
        if zi is None:
            zi = np.zeros((sos.shape[0], 2))
        out[start:start + block], zi = signal.sosfilt(sos, noise[start:start + block], zi=zi)
    return out


def room(x, seconds=0.35, wet=0.16):
    """A short decaying-noise convolution tail, so the sounds do not end dry in the open."""
    t = t_axis(seconds)
    impulse = RNG.standard_normal(len(t)) * np.exp(-t / (seconds / 5))
    impulse = signal.sosfilt(signal.butter(2, 5000, fs=RATE, output="sos"), impulse)
    impulse /= np.sqrt(np.sum(impulse ** 2))
    tail = signal.fftconvolve(x, impulse)
    out = np.zeros(len(tail))
    out[:len(x)] += x
    return out + wet * tail


def finish(x, peak_db):
    x = x - np.mean(x)
    fade = n_of(0.004)
    x[:fade] *= np.linspace(0, 1, fade)
    x[-fade:] *= np.linspace(1, 0, fade)
    return x / np.max(np.abs(x)) * 10 ** (peak_db / 20)


def blink_out():
    """A swell pulled upwards that stops short: rising filtered air, a rising tone, a tick where it vanishes."""
    length = 0.42
    t = t_axis(length)
    swell = (t / length) ** 2.2
    air = swept_noise(length, 350, 4200, q=3.0) * swell
    tone = chirp(260, 1300, length, curve=1.8) * swell * 0.35
    tone += chirp(520, 2600, length, curve=1.8) * swell * 0.12
    body = air + tone
    # The swell stops abruptly where the player is gone, then a short bright tick.
    cut = n_of(length - 0.012)
    body[cut:] *= np.linspace(1, 0, len(body) - cut)
    tick_len = 0.03
    tick = band_noise(tick_len, 2500, 7000) * np.exp(-t_axis(tick_len) / 0.006) * 0.9
    out = np.zeros(n_of(length + tick_len))
    out[:len(body)] += body
    start = n_of(length - 0.006)
    out[start:start + len(tick)] += tick[:len(out) - start]
    return finish(room(out), -3.0)


def blink_in():
    """A bright pop falling into a low thump: a noise crack, a falling shimmer, a short sub drop."""
    length = 0.5
    t = t_axis(length)
    crack = band_noise(length, 1800, 9000) * np.exp(-t / 0.012) * 1.2
    fall = chirp(1500, 320, length, curve=0.45)
    shimmer = np.sin(2 * np.pi * np.cumsum(np.full(len(t), 7.0)) / RATE)
    fall = fall * (1 + 0.25 * shimmer) * np.exp(-t / 0.11) * 0.5
    fall += chirp(3000, 640, length, curve=0.45) * np.exp(-t / 0.07) * 0.15
    sub = chirp(110, 45, length, curve=0.6) * np.exp(-t / 0.09) * 0.8
    sub *= np.minimum(1, t / 0.004)
    air = swept_noise(length, 3500, 500, q=2.5) * np.exp(-t / 0.1) * 0.35
    return finish(room(crack + fall + sub + air), -3.0)


def bomb_beep():
    """One fuse beep at A5 with soft upper partials; the game raises its pitch as the fuse burns."""
    length = 0.11
    t = t_axis(length)
    f = 880.0
    tone = np.sin(2 * np.pi * f * t) + 0.3 * np.sin(2 * np.pi * 2 * f * t) + 0.12 * np.sin(2 * np.pi * 3 * f * t)
    env = np.minimum(1, t / 0.002) * np.exp(-t / 0.045)
    return finish(room(tone * env, seconds=0.15, wet=0.1), -6.0)


def riser():
    """Five seconds of rising tension: filtered air sweeping up, a climbing tone and its fifth, a sub swell and a
    tremolo that speeds up from 4 to 24 pulses a second; it stops dead at the top, where the card's face hits."""
    length = 5.0
    t = t_axis(length)
    p = t / length
    air = swept_noise(length, 250, 7000, q=3.0) * p ** 2.5
    tone = chirp(110, 880, length, curve=2.0)
    tone += 0.5 * chirp(165, 1320, length, curve=2.0)
    tone += 0.25 * chirp(220, 1760, length, curve=2.0)
    tone *= 0.32 * p ** 2.0
    sub = np.sin(2 * np.pi * np.cumsum(40 + 25 * p) / RATE) * 0.35 * p ** 1.5
    rate = 4 + 20 * p ** 1.6
    tremolo = 0.65 + 0.35 * np.sin(2 * np.pi * np.cumsum(rate) / RATE)
    out = (air + tone) * tremolo + sub
    cut = n_of(length - 0.02)
    out[cut:] *= np.linspace(1, 0, len(out) - cut)
    return finish(out, -4.0)


def impact():
    """A hit: a noise crack, a body thump and a sub drop, air falling away and a bright chord ringing out."""
    length = 1.2
    t = t_axis(length)
    crack = band_noise(length, 1500, 9000) * np.exp(-t / 0.012) * 1.3
    thump = chirp(220, 80, length, curve=0.5) * np.exp(-t / 0.06) * 0.9
    sub = chirp(90, 38, length, curve=0.6) * np.exp(-t / 0.25) * np.minimum(1, t / 0.004)
    air = swept_noise(length, 6000, 600, q=2.5) * np.exp(-t / 0.15) * 0.3
    chord = sum(np.sin(2 * np.pi * f * t) + 0.5 * np.sin(2 * np.pi * f * 1.003 * t) for f in (880.0, 1318.5, 1760.0))
    chord *= np.minimum(1, t / 0.01) * np.exp(-t / 0.45) * 0.07
    body = np.tanh(1.6 * (crack + thump + sub + air)) + chord
    return finish(room(body, seconds=0.6, wet=0.22), -2.0)


def write_ogg(ffmpeg, samples, path):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    pcm = (np.clip(samples, -1, 1) * 32767).astype("<i2")
    with tempfile.TemporaryDirectory() as tmp:
        wav_path = os.path.join(tmp, "sound.wav")
        with wave.open(wav_path, "wb") as wav:
            wav.setnchannels(1)
            wav.setsampwidth(2)
            wav.setframerate(RATE)
            wav.writeframes(pcm.tobytes())
        subprocess.run([ffmpeg, "-y", "-loglevel", "error", "-i", wav_path, "-c:a", "libvorbis", "-q:a", "5",
                        "-map_metadata", "-1", path], check=True, timeout=60)


def save_alpha(alpha, path):
    """White everywhere, the shape in the alpha channel: the game blends by alpha and tints with the vertex colour."""
    value = np.round(np.clip(alpha, 0, 1) * 255).astype(np.uint8)
    white = np.full_like(value, 255)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    Image.fromarray(np.stack([white, white, white, value], axis=-1), "RGBA").save(path, optimize=True)


def soft_band(path):
    """Across u: clear at both edges, opaque in the middle with a denser core; the same in every row."""
    width, height = 128, 4
    u = (np.arange(width) + 0.5) / width
    profile = 0.55 * np.sin(np.pi * u) ** 2 + 0.45 * np.exp(-((u - 0.5) / 0.12) ** 2)
    profile[0] = profile[-1] = 0.0
    save_alpha(np.repeat(profile[None, :], height, axis=0), path)


def soft_dot(path):
    """A round dot: a dense core fading out to clear well inside the square."""
    size = 64
    c = (np.arange(size) + 0.5) / size * 2 - 1
    r = np.sqrt(c[None, :] ** 2 + c[:, None] ** 2)
    dot = 0.6 * np.exp(-(r / 0.22) ** 2) + 0.4 * np.clip(1 - r, 0, 1) ** 2.5
    save_alpha(np.where(r < 1, dot, 0.0), path)


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    ffmpeg = sys.argv[1]
    soft_band(os.path.join(ROOT, "textures", "effect", "fx_soft.png"))
    soft_dot(os.path.join(ROOT, "textures", "effect", "fx_dot.png"))
    for name, make in (("blink_out", blink_out), ("blink_in", blink_in), ("bomb_beep", bomb_beep)):
        write_ogg(ffmpeg, make(), os.path.join(ROOT, "sounds", "fx", name + ".ogg"))
    for name, make in (("riser", riser), ("impact", impact)):
        write_ogg(ffmpeg, make(), os.path.join(ROOT, "sounds", "ui", name + ".ogg"))
    print("Wrote 2 textures and 5 sounds under", os.path.normpath(ROOT))


if __name__ == "__main__":
    main()
