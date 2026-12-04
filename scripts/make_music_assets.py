"""Builds the private background-music pack from a folder of source tracks.

The music is third-party and must never be committed or published. This script writes it to private/bgm/ (ignored
by git); the 26.x builds add that folder to the mod's resources when it exists and -PnoBgm is not given, and
scripts/package-release.ps1 always builds without it.

Source files are matched by the number after "BGM" in their names (for example "SDVX_BGM_1_....m4a"):
    0 menu_intro    title screen entrance, plays once
    1 menu_loop     title screen loop
    2 lobby_in      lobby entrance and the start countdown
    3 defeat        round result, own side lost
    4 lobby_loop    lobby steps loop
    5 victory       round result, own side won

Writes, under private/bgm/assets/hunterwildcard_bgm:
    sounds.json             one streamed sound event per track
    sounds/<id>.ogg         Vorbis, stereo 44.1 kHz, gain-matched to TARGET_LUFS without clipping
    music/<id>.json         beat grid and energy envelopes the client uses to move the menus with the music

Usage:
    python -I scripts/make_music_assets.py <ffmpeg.exe> <source folder>

Needs numpy.
"""
import json
import os
import re
import subprocess
import sys

import numpy as np

RATE = 44100
ENVELOPE_RATE = 30
TARGET_LUFS = -17.0
PEAK_CEILING_DB = -1.0
TIMEOUT = 120
NAMESPACE = "hunterwildcard_bgm"
TRACKS = {
    0: ("menu_intro", False),
    1: ("menu_loop", True),
    2: ("lobby_in", True),
    3: ("defeat", False),
    4: ("lobby_loop", True),
    5: ("victory", False),
}
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "private", "bgm", "assets", NAMESPACE)
BANDS = {"low": (30, 150), "mid": (150, 2000), "high": (2000, 12000)}


def find_sources(folder):
    found = {}
    for name in sorted(os.listdir(folder)):
        match = re.search(r"BGM_?(\d)", name)
        if match and int(match.group(1)) in TRACKS:
            found[int(match.group(1))] = os.path.join(folder, name)
    missing = [TRACKS[i][0] for i in TRACKS if i not in found]
    if missing:
        raise SystemExit("Missing source tracks: " + ", ".join(missing))
    return found


def decode(ffmpeg, path):
    """Stereo float samples; ffmpeg honours the m4a edit list, so encoder padding is already trimmed."""
    result = subprocess.run([ffmpeg, "-v", "error", "-i", path, "-ac", "2", "-ar", str(RATE), "-f", "f32le", "-"],
                            capture_output=True, check=True, timeout=TIMEOUT)
    return np.frombuffer(result.stdout, dtype="<f4").reshape(-1, 2)


def loudness(ffmpeg, path):
    """Integrated loudness (LUFS) and true peak (dBTP) from ffmpeg's EBU R128 meter."""
    result = subprocess.run([ffmpeg, "-hide_banner", "-nostats", "-i", path, "-af", "ebur128=peak=true", "-f", "null",
                             "-"], capture_output=True, text=True, encoding="utf-8", errors="replace", check=True,
                            timeout=TIMEOUT)
    summary = result.stderr[result.stderr.rfind("Summary:"):]
    integrated = float(re.search(r"I:\s+(-?[\d.]+) LUFS", summary).group(1))
    peak = float(re.search(r"Peak:\s+(-?[\d.]+|-inf) dBFS", summary).group(1))
    return integrated, peak


def beat_grid(mono):
    """Tempo and first-beat time that best line up with the spectral flux peaks."""
    hop, size = 128, 1024
    frames = np.lib.stride_tricks.sliding_window_view(mono, size)[::hop] * np.hanning(size)
    spectrum = np.abs(np.fft.rfft(frames, axis=1))
    rises = np.maximum(0, np.diff(np.log1p(spectrum), axis=0))
    flux = rises.sum(axis=1)
    flux -= flux.mean()
    fps = RATE / hop
    end = len(flux) / fps

    def best_fit(curve, tempos, phases):
        best = (-np.inf, 0.0, 0.0)
        for bpm in tempos:
            period = 60 / bpm
            for offset in np.linspace(0, period, phases, endpoint=False):
                index = (np.arange(offset, end - 1e-6, period) * fps).astype(int)
                score = curve[index].mean()
                if score > best[0]:
                    best = (score, bpm, offset)
        return best[1], best[2]

    bpm, offset = best_fit(flux, np.arange(160.0, 190.0, 0.05), 48)
    return round(bpm, 2), round(kick_phase(mono, bpm, offset), 4)


def kick_phase(mono, bpm, fallback):
    """First-beat time from the kick drum alone: the whole-spectrum flux also peaks on off-beat bass and hi-hats.

    Finds the sharpest rises of the low-passed waveform and averages their position within the beat. Only clear
    kicks count, so the threshold starts high and is lowered until enough of them agree. The first quarter is left
    out: an entrance track opens with sound-effect hits that do not sit on the beat.
    """
    beat = 60 / bpm
    envelope = np.convolve(np.abs(lowpass(mono, 120)), np.ones(220) / 220, "same")
    rise = np.diff(envelope)
    peaks = np.where((rise[1:-1] >= rise[:-2]) & (rise[1:-1] >= rise[2:]))[0] + 1
    for strictness in (4.0, 3.5, 3.0):
        onsets, last = [], -RATE
        strong = peaks[(rise[peaks] > rise.mean() + strictness * rise.std()) & (peaks > len(mono) // 4)]
        for i in strong:
            if i - last > 0.15 * RATE:
                onsets.append(i / RATE)
                last = i
        if len(onsets) >= 3:
            mean = np.exp(2j * np.pi * (np.array(onsets) % beat) / beat).mean()
            if abs(mean) >= 0.7:
                return (np.angle(mean) % (2 * np.pi)) / (2 * np.pi) * beat
    return fallback


def envelopes(mono):
    """Per-band loudness at ENVELOPE_RATE frames per second, each scaled to 0-255 between its quiet and loud ends."""
    hop = RATE // ENVELOPE_RATE
    size = 2048
    padded = np.concatenate([np.zeros(size // 2), mono, np.zeros(size)])
    count = len(mono) // hop
    frames = np.stack([padded[i * hop:i * hop + size] for i in range(count)]) * np.hanning(size)
    spectrum = np.abs(np.fft.rfft(frames, axis=1)) ** 2
    freqs = np.fft.rfftfreq(size, 1 / RATE)
    result = {}
    for name, (lo, hi) in BANDS.items():
        band = 10 * np.log10(spectrum[:, (freqs >= lo) & (freqs < hi)].sum(axis=1) + 1e-12)
        quiet, loud = np.percentile(band, 5), np.percentile(band, 98)
        result[name] = np.clip(np.round((band - quiet) / max(loud - quiet, 1e-6) * 255), 0, 255).astype(int)
    return result


def kicks(low):
    """Times of sharp rises in the low band, at least 0.15 s apart: the logo pumps on these."""
    rise = np.maximum(0, np.diff(low.astype(float), prepend=low[0]))
    threshold = rise.mean() + rise.std()
    times, last = [], -1.0
    for i in range(1, len(rise) - 1):
        t = i / ENVELOPE_RATE
        if rise[i] > threshold and rise[i] >= rise[i - 1] and rise[i] >= rise[i + 1] and t - last >= 0.15:
            times.append(round(t, 3))
            last = t
    return times


def accents(total):
    """Times of the strongest rises in overall loudness, at least 0.25 s apart: the hits of an intro's sound effects."""
    rise = np.maximum(0, np.diff(total.astype(float), prepend=total[0]))
    threshold = rise.mean() + 2 * rise.std()
    times, last = [], -1.0
    for i in range(1, len(rise) - 1):
        t = i / ENVELOPE_RATE
        if rise[i] > threshold and rise[i] >= rise[i - 1] and rise[i] >= rise[i + 1] and t - last >= 0.25:
            times.append(round(t, 3))
            last = t
    return times


def bar_levels(signal, bpm, offset):
    beat = 60 / bpm
    levels = []
    start = offset
    while start + 4 * beat <= len(signal) / RATE:
        segment = signal[int(start * RATE):int((start + 4 * beat) * RATE)]
        levels.append(float(np.sqrt((segment ** 2).mean())))
        start += 4 * beat
    return levels


def lowpass(mono, cutoff=150):
    spectrum = np.fft.rfft(mono)
    spectrum[np.fft.rfftfreq(len(mono), 1 / RATE) > cutoff] = 0
    return np.fft.irfft(spectrum, len(mono))


def main_beat(mono, bpm, offset):
    """First beat of the first bar whose kick drum is at full strength: where an intro's lead-in ends."""
    bars = bar_levels(lowpass(mono), bpm, offset)
    full = 0.6 * np.median(bars)
    return 4 * next(i for i, value in enumerate(bars) if value >= full)


def handoff_beat(mono, bpm, offset):
    """First beat of the last bar still at full strength: an entrance track crossfades into its loop there."""
    bars = bar_levels(mono, bpm, offset)
    full = 0.8 * np.median(sorted(bars)[len(bars) // 2:])
    return 4 * max(i for i, value in enumerate(bars) if value >= full)


def build(ffmpeg, index, source):
    name, loops = TRACKS[index]
    samples = decode(ffmpeg, source)
    mono = samples.mean(axis=1)
    integrated, peak = loudness(ffmpeg, source)
    gain = min(TARGET_LUFS - integrated, PEAK_CEILING_DB - peak)
    ogg = os.path.join(OUT, "sounds", name + ".ogg")
    os.makedirs(os.path.dirname(ogg), exist_ok=True)
    subprocess.run([ffmpeg, "-y", "-v", "error", "-i", source, "-ac", "2", "-ar", str(RATE), "-af",
                    "volume=%.2fdB" % gain, "-c:a", "libvorbis", "-q:a", "5", "-map_metadata", "-1", ogg],
                   check=True, timeout=TIMEOUT)

    bpm, offset = beat_grid(mono)
    beat = 60 / bpm
    duration = len(mono) / RATE
    beats = duration / beat
    info = {
        "bpm": bpm,
        "offset": offset,
        "duration": round(duration, 4),
        "loop": loops,
        "loopBeats": int(round(beats)) if loops and abs(beats - round(beats)) < 0.02 else 0,
        "rate": ENVELOPE_RATE,
    }
    bands = envelopes(mono * 10 ** (gain / 20))
    info.update({band: values.tolist() for band, values in bands.items()})
    info["kicks"] = kicks(bands["low"])
    info["accents"] = accents(np.maximum.reduce([bands["low"], bands["mid"], bands["high"]]))
    if name == "menu_intro":
        # The entrance opens with two bars of sound-effect hits and two bars of a riser; the song proper starts at
        # mainBeat. The title screen builds itself over the lead-in and comes alive on that beat.
        info["mainBeat"] = main_beat(mono, bpm, offset)
        info["handoffBeat"] = handoff_beat(mono, bpm, offset)
    path = os.path.join(OUT, "music", name + ".json")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as file:
        json.dump(info, file, separators=(",", ":"))
    print("%-11s %6.2f s  %.2f BPM  first beat %.3f s  gain %+.1f dB  %s" % (
        name, duration, bpm, offset, gain, "loop %d beats" % info["loopBeats"] if loops else "once"))


def main():
    if len(sys.argv) != 3:
        raise SystemExit(__doc__)
    ffmpeg, folder = sys.argv[1], sys.argv[2]
    sources = find_sources(folder)
    for index in sorted(TRACKS):
        build(ffmpeg, index, sources[index])
    events = {TRACKS[i][0]: {"sounds": [{"name": NAMESPACE + ":" + TRACKS[i][0], "stream": True}]} for i in TRACKS}
    with open(os.path.join(OUT, "sounds.json"), "w", encoding="utf-8") as file:
        json.dump(events, file, indent=2)
        file.write("\n")


if __name__ == "__main__":
    main()
