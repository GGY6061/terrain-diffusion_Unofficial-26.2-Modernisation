#!/usr/bin/env python3
"""Synthesise the wind, foliage and sand ambience of terrain-diffusion-mc.

Writes mono 44.1 kHz Ogg Vorbis files to
src/main/resources/assets/terrain-diffusion-mc/sounds/weather/. Everything is
built from seeded random noise (no recorded audio), so every run produces the
same sounds.

Requirements: Python 3.9+, numpy, and an ``ffmpeg`` binary with libvorbis on
PATH (it encodes the files and decodes them again for the checks). From the
repository root:

    python3 scripts/generate_wind_sounds.py

The sounds
----------
wind_breeze (14 s loop)
    Light air: noise sloped a little steeper than pink, high-passed at 90 Hz
    and low-passed so that it is 30 dB down by 2.5 kHz. Its level breathes in
    slow waves (0.05 to 0.3 Hz) with gentle swells and flutter on top, and the
    low-pass cutoff glides between 400 Hz and 1.1 kHz with the waves, so the
    stronger moments are also a little brighter.

wind_moderate (13 s loop)
    Pink noise high-passed at 200 Hz under a low-pass that glides between
    1.2 and 3.5 kHz, so most of its energy lies between 200 Hz and 3 kHz.
    Slow waves, gust-scale swells and flutter move the level (subtly), and an
    independent slow curve makes the spectral tilt wander. A barely-there
    whistle (a 30 Hz wide band, Q 22 to 33, gliding between 650 Hz and 1 kHz
    with the wind speed) only rises out of the rush in the stronger swells.

wind_strong (15 s loop)
    Full rush from 30 Hz to 8 kHz in three layers whose turbulence is only
    partly shared, as in real gusts: a brown-noise body below 250 Hz with its
    own buffets, a broadband rush whose cutoff opens (2 to 7 kHz) with the
    gusts, and an airy 2.5 to 8 kHz edge with quick, fine flutter. Deeper and
    faster modulation than the lighter winds.

wind_gale (16 s loop)
    Storm and summit wind: a deep brown-noise rumble under 150 Hz, buffeted by
    large, quick level swings; a bright, turbulent broadband rush; and two
    resonant howls (noise through narrow band-passes, Q 17 to 39) whose
    centres wander through 500 to 900 Hz and 850 to 1400 Hz. Like aeolian
    tones, the howls rise in pitch as the wind speeds up, and swell with it.

wind_gust_swell (5.2 s, one-shot, not a loop)
    A single gust, starting and ending in digital silence: a 1.6 s swell, a
    brief peak, then a 2.9 s decay. The rush passes through a low-pass that
    opens with the envelope (250 Hz up to 6.5 kHz), so the gust brightens as
    it grows; turbulent flutter and a low body follow the envelope. Peak
    -3 dBFS.

leaves_rustle (10 s loop)
    A canopy in a breeze: about 1000 tiny ticks per second, each a short burst
    of band-passed noise (eight bands from 1.6 to 7.5 kHz, decays of 1 to
    2.5 ms, log-normal random sizes) fired at random times. Their rate and
    size swell irregularly and they come in quick clusters, over a soft 1.2 to
    6 kHz wash; the whole is kept within about 1 to 9 kHz.

grass_whistle (11 s loop)
    Wind through grass or reeds: band-passed hiss (about 1.5 to 6 kHz) that
    swishes in slow waves, its band brightening at each crest, plus a faint,
    nearly pure whistle near 2.2 kHz that surfaces three times per loop and
    bends in pitch.

sand_hiss (9 s loop)
    Blowing sand (saltation): fine 3 to 12 kHz hiss and a dense patter of
    tiny grain impacts (about 3000 per second, bursts decaying in 0.1 to
    0.17 ms). The impact rate climbs steeply with the irregular gusting,
    because sand flux grows much faster than wind speed.

How it is made
--------------
All filtering is done in the frequency domain (zero-phase, circular), all
modulation curves are random but made of whole cycles over the loop, impulse
trains are convolved circularly (bursts near the end ring on into the start)
and the whistle oscillators are retuned by a fraction of a percent so their
phase completes whole turns. Each loop is therefore exactly periodic, so
Minecraft can loop the decoded buffer with no click. A "morph" between copies
of one noise filtered at several cutoffs gives the time-varying filters, and
the narrow whistles are complex baseband noise shifted up by a
phase-continuous oscillator (the same as noise through a high-Q band-pass
whose centre moves).

Everything is band-limited to 25 Hz to 15 kHz, so the game can shift the pitch
by about +-25 % with nothing falling below hearing or aliasing. The loops are
mastered to -18 dBFS RMS through a look-ahead peak limiter that wraps around
the loop; if Vorbis coding error still pushes a decoded peak over -1 dBFS,
the loop is limited again to a lower ceiling and re-encoded. Each loop is
finally rotated to start at its quietest moment, so the first playback starts
gently and the joint never falls on a burst.

After encoding, every file is decoded again and checked: same sample count,
no time offset, peak level, and the loop joint: the high-frequency energy of
the 5 ms window across the joint (as if the file were played twice in a row)
is divided by the median of the windows within 0.25 s, and that ratio is
ranked against the same ratio for every other window of the loop. A rank
above the 99th percentile fails.
"""
import subprocess
import sys
from pathlib import Path

import numpy as np
from numpy.lib.stride_tricks import sliding_window_view

FS = 44100
OUT_DIR = (Path(__file__).resolve().parent.parent
           / "src/main/resources/assets/terrain-diffusion-mc/sounds/weather")
VORBIS_QUALITY = "4"
LOOP_RMS_DB = -18.0
LOOP_PEAK_LIMIT_DB = -1.0  # on the decoded file
LOOP_CEILING_DB = -2.5  # first limiter ceiling; Vorbis coding error adds to the peaks
GUST_PEAK_DB = -3.0


# ---------------------------------------------------------------------------
# Small helpers
# ---------------------------------------------------------------------------

def db(level):
    """Decibels to a linear gain (works on arrays)."""
    return 10.0 ** (np.asarray(level) / 20.0)


def rms(x):
    return float(np.sqrt(np.mean(np.square(x))))


def unit(x):
    """Scale to unit RMS."""
    return x / rms(x)


def squash(s):
    """Map an unbounded control value smoothly onto 0..1 (0 -> 0.5)."""
    return 0.5 + 0.5 * np.tanh(s)


def glide(lo, hi, s):
    """Frequency between lo and hi Hz (geometric), steered by control s."""
    return lo * (hi / lo) ** squash(s)


# ---------------------------------------------------------------------------
# Filter responses: functions of frequency (Hz) returning a magnitude gain
# ---------------------------------------------------------------------------

def lowpass(fc, order=2):
    return lambda f: 1.0 / np.sqrt(1.0 + (f / fc) ** (2 * order))


def highpass(fc, order=2):
    return lambda f: (f / fc) ** order / np.sqrt(1.0 + (f / fc) ** (2 * order))


def bandpass(lo, hi, order=2):
    return lambda f: highpass(lo, order)(f) * lowpass(hi, order)(f)


def tilt(exponent, ref=1000.0):
    """Power-law amplitude slope: -0.5 is pink noise, -1.0 brown noise."""
    return lambda f: (np.maximum(f, 1.0) / ref) ** exponent


def sweep(lo, hi, steps=8):
    """Low-passes with cutoffs spaced geometrically from lo to hi, for morph()."""
    return [lowpass(fc) for fc in np.geomspace(lo, hi, steps)]


# ---------------------------------------------------------------------------
# Periodic building blocks (everything wraps around the loop length n)
# ---------------------------------------------------------------------------

def filt(x, *responses):
    """Zero-phase circular filter: multiply the spectrum of x by each response."""
    f = np.fft.rfftfreq(len(x), 1.0 / FS)
    spectrum = np.fft.rfft(x)
    for response in responses:
        spectrum = spectrum * response(f)
    return np.fft.irfft(spectrum, len(x))


def noise(n, rng, *responses):
    """Gaussian noise shaped by the responses, periodic over n samples, unit RMS."""
    return unit(filt(rng.standard_normal(n), *responses))


def wander(n, rng, lo, hi):
    """Smooth random control curve with 1/f energy between lo and hi Hz.

    Zero mean, unit RMS, made of whole cycles over the n samples."""
    return noise(n, rng, bandpass(lo, hi), tilt(-0.5))


def morph(x, responses, position):
    """Time-varying filter: crossfade between copies of x filtered by each
    response (ordered dark to bright) at position (0..1, one value per sample).

    The copies are levelled to unit RMS, so only the tone changes; levels are
    always set explicitly by the callers."""
    bank = np.stack([unit(filt(x, response)) for response in responses])
    p = np.clip(position, 0.0, 1.0) * (len(responses) - 1)
    i = np.minimum(p.astype(int), len(responses) - 2)
    frac = p - i
    cols = np.arange(len(x))
    return bank[i, cols] * (1.0 - frac) + bank[i + 1, cols] * frac


def whistle(rng, centre, bandwidth):
    """Narrow band of noise around a moving centre (Hz, one value per sample).

    Equivalent to white noise through a resonant band-pass (Lorentzian peak,
    Q = centre / bandwidth) whose centre follows `centre`: complex baseband
    noise, low-passed to half the bandwidth, shifted up by a phase-continuous
    oscillator. The oscillator is retuned very slightly so it completes a
    whole number of cycles over the loop. Unit RMS."""
    n = len(centre)
    f = np.fft.fftfreq(n, 1.0 / FS)
    baseband = np.fft.fft(rng.standard_normal(n) + 1j * rng.standard_normal(n))
    baseband = np.fft.ifft(baseband / np.sqrt(1.0 + (2.0 * f / bandwidth) ** 2))
    cycles = np.concatenate(([0.0], np.cumsum(centre[:-1]))) / FS
    total = cycles[-1] + centre[-1] / FS
    cycles *= np.round(total) / total
    return unit(np.real(baseband * np.exp(2j * np.pi * cycles)))


def grains(rng, rate, carrier, decay_ms, sigma):
    """Bursts of `carrier` noise fired at random times.

    Events arrive at `rate` (events per second, one value per sample); each
    opens a gate with a 0.1 ms attack and an exponential decay, scaled by a
    log-normal random size. The gate train is a circular convolution, so a
    burst near the end of the loop rings on into its start."""
    n = len(rate)
    hits = rng.random(n) < rate / FS
    train = np.zeros(n)
    train[hits] = rng.lognormal(0.0, sigma, np.count_nonzero(hits))
    t = np.arange(n) / FS
    kernel = np.exp(-t / (decay_ms / 1000.0)) * np.minimum(1.0, t / 0.0001)
    gate = np.fft.irfft(np.fft.rfft(train) * np.fft.rfft(kernel), n)
    return carrier * gate


def bumps(n, rng, count, width_s):
    """`count` raised-cosine bumps (peak 1) spread around the loop, wrapping."""
    t = np.arange(n)
    out = np.zeros(n)
    centres = (np.arange(count) + rng.uniform(-0.25, 0.25, count)) * n / count
    for centre, width in zip(centres, rng.uniform(*width_s, count) * FS):
        distance = np.abs((t - centre + n / 2) % n - n / 2)
        out += np.where(distance < width / 2, 0.5 + 0.5 * np.cos(2 * np.pi * distance / width), 0.0)
    return out


def limit(x, ceiling, window_ms):
    """Look-ahead peak limiter that wraps around the loop.

    The gain is the running minimum of ceiling/|x| over the window, smoothed by
    a Hann window of the same length; every smoothed value is an average of
    minima that each cover the sample itself, so no peak can exceed the
    ceiling. Both steps wrap around the loop."""
    need = np.minimum(1.0, ceiling / np.maximum(np.abs(x), 1e-12))
    h = int(FS * window_ms / 2000)
    hold = sliding_window_view(np.concatenate((need[-h:], need, need[:h])), 2 * h + 1).min(axis=1)
    taper = np.hanning(2 * h + 3)[1:-1]
    gain = np.convolve(np.concatenate((hold[-h:], hold, hold[:h])), taper / taper.sum(), mode="valid")
    return x * gain


def master_loop(x, limiter_ms, ceiling_db):
    """Band-limit to 25 Hz to 15 kHz, set -18 dBFS RMS, limit peaks, remove DC.

    Finally the loop is rotated to start at its quietest moment (smoothed over
    about 0.1 s): the first playback starts gently and the loop joint never
    falls on a loud burst."""
    x = filt(x, highpass(25.0), lowpass(15000.0, 4))
    gain = db(LOOP_RMS_DB) / rms(x)
    for _ in range(3):  # limiting costs a little level, so aim again
        y = limit(x * gain, db(ceiling_db), limiter_ms)
        gain *= db(LOOP_RMS_DB) / rms(y)
    y = y - y.mean()
    return np.roll(y, -int(np.argmin(filt(np.square(y), lowpass(5.0)))))


# ---------------------------------------------------------------------------
# The sounds
# ---------------------------------------------------------------------------

def wind_breeze(n, rng):
    slow = wander(n, rng, 0.05, 0.3)
    gusts = wander(n, rng, 0.3, 1.2)
    flutter = wander(n, rng, 2.0, 8.0)
    air = noise(n, rng, tilt(-0.6), highpass(90.0), lowpass(2000.0))
    # The cutoff opens a little in the swells: louder air is also brighter.
    air = morph(air, sweep(400.0, 1100.0), squash(0.6 * slow + 0.2 * gusts))
    return air * db(3.0 * slow + 1.2 * gusts + 0.6 * flutter)


def wind_moderate(n, rng):
    slow = wander(n, rng, 0.05, 0.35)
    drift = wander(n, rng, 0.05, 0.25)  # spectral tilt wanders on its own too
    gusts = wander(n, rng, 0.35, 1.5)
    flutter = wander(n, rng, 2.0, 10.0)
    rush = noise(n, rng, tilt(-0.5), highpass(200.0))
    rush = morph(rush, sweep(1200.0, 3500.0), squash(0.5 * slow + 0.4 * drift + 0.2 * gusts))
    rush *= db(2.5 * slow + 1.2 * gusts + 0.8 * flutter)
    # Barely-there whistle: its pitch follows the wind speed, and it only
    # rises out of the rush in the stronger swells.
    speed = slow + 0.3 * gusts
    tone = whistle(rng, glide(650.0, 1000.0, 0.6 * speed + 0.2 * wander(n, rng, 0.1, 0.6)), 30.0)
    return rush + tone * db(-19.0 + 3.0 * slow + 3.0 * wander(n, rng, 0.05, 0.4))


def wind_strong(n, rng):
    slow = wander(n, rng, 0.05, 0.3)
    gusts = wander(n, rng, 0.3, 1.5)
    # Body: the low end swells with the same big waves but has its own buffets.
    body = noise(n, rng, tilt(-1.0), bandpass(30.0, 250.0))
    body *= db(3.0 * slow + 2.0 * wander(n, rng, 0.3, 2.0) + 1.2 * wander(n, rng, 1.5, 6.0))
    # Rush: broadband, its cutoff opening with the gusts.
    rush = noise(n, rng, tilt(-0.4), highpass(30.0), lowpass(8000.0, 4))
    rush = morph(rush, sweep(2000.0, 7000.0), squash(0.6 * slow + 0.4 * gusts))
    rush *= db(3.0 * slow + 2.0 * gusts + 1.5 * wander(n, rng, 2.0, 12.0))
    # Edge: airy top with quicker, finer turbulence.
    edge = noise(n, rng, bandpass(2500.0, 8000.0))
    edge *= db(3.0 * slow + 2.0 * gusts + 2.0 * wander(n, rng, 5.0, 20.0))
    return db(-4.0) * body + rush + db(-9.0) * edge


def wind_gale(n, rng):
    slow = wander(n, rng, 0.05, 0.3)
    gusts = wander(n, rng, 0.3, 1.5)
    # Rumble: brown noise under 150 Hz, buffeted by large, quick level swings.
    rumble = noise(n, rng, tilt(-1.0), highpass(25.0), lowpass(150.0, 4))
    rumble *= db(3.0 * slow + 4.0 * wander(n, rng, 0.4, 3.0))
    # Rush: bright and turbulent.
    rush = noise(n, rng, tilt(-0.35), highpass(40.0), lowpass(9000.0, 4))
    rush = morph(rush, sweep(2500.0, 8000.0), squash(0.3 + 0.6 * slow + 0.4 * gusts))
    rush *= db(3.0 * slow + 2.0 * gusts + 2.0 * wander(n, rng, 2.0, 14.0))
    # Howl: two resonant bands; like an aeolian tone, their pitch rises with
    # the wind speed, and each also drifts and swells on its own.
    speed = slow + 0.4 * gusts
    howls = np.zeros(n)
    for lo, hi, bandwidth, level in ((500.0, 900.0, 30.0, -10.0), (850.0, 1400.0, 36.0, -14.0)):
        centre = glide(lo, hi, 0.6 * speed + 0.4 * wander(n, rng, 0.05, 0.4) + 0.05 * wander(n, rng, 3.0, 8.0))
        swell = 3.0 * slow + 3.0 * wander(n, rng, 0.05, 0.5) + 1.5 * wander(n, rng, 2.0, 10.0)
        howls += whistle(rng, centre, bandwidth) * db(level + swell)
    return db(-2.0) * rumble + rush + howls


def wind_gust_swell(n, rng):
    t = np.arange(n) / FS
    lead, rise, hold, decay = 0.1, 1.6, 0.35, 2.9
    up = np.clip((t - lead) / rise, 0.0, 1.0)
    down = np.clip((t - lead - rise - hold) / decay, 0.0, 1.0)
    envelope = (0.5 - 0.5 * np.cos(np.pi * up)) ** 2 * np.exp(-1.5 * down) * (0.5 + 0.5 * np.cos(np.pi * down))
    # The low-pass opens with the envelope: the gust brightens as it swells.
    rush = noise(n, rng, tilt(-0.5), highpass(30.0), lowpass(12000.0, 4))
    rush = morph(rush, sweep(250.0, 6500.0), envelope ** 0.7)
    body = noise(n, rng, tilt(-1.0), bandpass(30.0, 200.0))
    turbulence = db(envelope * (2.0 * wander(n, rng, 2.0, 10.0) + 1.5 * wander(n, rng, 0.5, 2.0)))
    gust = (rush + db(-8.0) * body * envelope ** 0.5) * envelope * turbulence
    return gust * (db(GUST_PEAK_DB) / np.max(np.abs(gust)))


def leaves_rustle(n, rng):
    swell = unit(wander(n, rng, 0.08, 0.5) + 0.5 * wander(n, rng, 0.5, 2.0))
    clusters = wander(n, rng, 6.0, 30.0)  # leaves flick in quick clusters
    rate = 900.0 * np.exp(0.5 * swell + 0.3 * clusters)  # events per second, all bands
    centres = np.geomspace(1600.0, 7500.0, 8)
    ticks = np.zeros(n)
    for fc in centres:
        carrier = noise(n, rng, bandpass(fc / 1.3, fc * 1.3))
        # Lower bursts ring a little longer (about 2.5 ms down to 1 ms).
        ticks += grains(rng, rate / len(centres), carrier, 2.2 * (2000.0 / fc) ** 0.6, 0.35)
    ticks = filt(ticks, highpass(1000.0), lowpass(9000.0))  # the sharp gates spread energy beyond the bands
    wash = noise(n, rng, bandpass(1200.0, 6000.0)) * np.exp(0.5 * swell)
    return unit(ticks) * np.exp(0.15 * swell) + db(-12.0) * wash


def grass_whistle(n, rng):
    waves = wander(n, rng, 0.1, 0.45)  # waves of wind running through the grass
    sway = wander(n, rng, 0.8, 3.0)
    hiss = noise(n, rng, highpass(900.0), lowpass(9000.0))
    bands = [bandpass(fc / 1.7, fc * 1.7) for fc in np.geomspace(2000.0, 4200.0, 8)]
    hiss = morph(hiss, bands, squash(0.8 * waves + 0.3 * sway))
    hiss *= db(3.0 * waves + 1.2 * sway + 0.6 * wander(n, rng, 5.0, 15.0))
    # Thin whistle: a nearly pure tone (5 Hz wide) that surfaces a few times
    # per loop, wandering in pitch.
    pitch = 2200.0 * 2.0 ** (0.2 * wander(n, rng, 0.15, 1.0) + 0.06 * waves)
    tone = whistle(rng, pitch, 5.0) * bumps(n, rng, 3, (1.5, 3.0))
    return hiss + tone * db(-10.0 + 3.0 * waves)


def sand_hiss(n, rng):
    gusts = unit(wander(n, rng, 0.1, 0.6) + 0.6 * wander(n, rng, 0.6, 3.0))
    hiss = noise(n, rng, highpass(3000.0), lowpass(12000.0, 4))
    hiss *= db(2.5 * gusts + 1.0 * wander(n, rng, 4.0, 20.0))
    # Grain impacts: the rate climbs steeply with the gusts (saltation flux
    # grows much faster than wind speed).
    rate = 2500.0 * np.exp(0.7 * gusts)
    centres = np.geomspace(4500.0, 11000.0, 6)
    patter = np.zeros(n)
    for fc in centres:
        carrier = noise(n, rng, bandpass(fc / 1.25, fc * 1.25))
        patter += grains(rng, rate / len(centres), carrier, 0.15 * (6000.0 / fc) ** 0.5, 0.5)
    patter = filt(patter, highpass(2500.0))  # the sharp gates spread a little energy down low
    return db(-2.0) * hiss + unit(patter)


# name, seconds, seed, recipe, limiter window in ms (None: a one-shot, not a loop).
# The limiter's gain moves over about one window: 10 ms for the winds, slow
# enough not to distort their low end; 3 ms for the textures above 1 kHz, so
# it ducks only the loudest ticks themselves and not the sound around them.
SOUNDS = (
    ("wind_breeze", 14.0, 1101, wind_breeze, 10.0),
    ("wind_moderate", 13.0, 1102, wind_moderate, 10.0),
    ("wind_strong", 15.0, 1103, wind_strong, 10.0),
    ("wind_gale", 16.0, 1104, wind_gale, 10.0),
    ("wind_gust_swell", 5.2, 1105, wind_gust_swell, None),
    ("leaves_rustle", 10.0, 1106, leaves_rustle, 3.0),
    ("grass_whistle", 11.0, 1107, grass_whistle, 3.0),
    ("sand_hiss", 9.0, 1108, sand_hiss, 3.0),
)


# ---------------------------------------------------------------------------
# Encoding and checks
# ---------------------------------------------------------------------------

def encode(x, path):
    subprocess.run(
        ["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(FS), "-ac", "1", "-i", "pipe:0",
         "-c:a", "libvorbis", "-q:a", VORBIS_QUALITY, "-map_metadata", "-1",
         "-fflags", "+bitexact", "-flags", "+bitexact", str(path)],
        input=x.astype(np.float32).tobytes(), check=True)


def decode(path):
    result = subprocess.run(["ffmpeg", "-v", "error", "-i", str(path), "-f", "f32le", "-ac", "1", "pipe:1"],
                            capture_output=True, check=True)
    return np.frombuffer(result.stdout, np.float32).astype(np.float64)


def lag(reference, decoded):
    """Time offset (samples) of decoded against reference, by circular cross-correlation."""
    c = np.fft.irfft(np.fft.rfft(decoded) * np.conj(np.fft.rfft(reference)), len(reference))
    k = int(np.argmax(c))
    return k if k < len(c) // 2 else k - len(c)


def seam(x, window_ms=5.0, context_s=0.25):
    """Click measure at the loop joint, i.e. between the last and first sample.

    The high-passed signal (sample-to-sample difference, taken circularly, as
    if the loop were concatenated with itself) is summed in 5 ms windows, one
    of them centred on the joint. Each window is divided by the median of the
    windows within +-0.25 s. Returns that ratio at the joint and the
    percentile it ranks at among the same ratio for every other window."""
    w = int(FS * window_ms / 1000)
    energy = np.square(x - np.roll(x, 1))  # energy[0] is the joint
    energy = np.roll(energy, w // 2)
    windows = energy[: len(x) // w * w].reshape(-1, w).sum(axis=1)  # windows[0] straddles the joint
    k = int(context_s * 1000 / window_ms)
    context = sliding_window_view(np.concatenate((windows[-k:], windows, windows[:k])), 2 * k + 1)
    ratio = windows / np.median(context, axis=1)
    return ratio[0], 100.0 * np.mean(ratio[1:] < ratio[0])


def to_db(value):
    return 20.0 * np.log10(value) if value > 0 else -np.inf


def encode_loop(x, limiter_ms, path):
    """Master and encode a loop. If the coding error pushed a decoded peak over
    the limit, master it again with the ceiling lowered by the excess."""
    ceiling = LOOP_CEILING_DB
    while True:
        y = master_loop(x, limiter_ms, ceiling)
        encode(y, path)
        excess = to_db(np.max(np.abs(decode(path)))) - LOOP_PEAK_LIMIT_DB
        if excess <= 0.0:
            return y
        ceiling -= excess + 0.25


def check(name, loops, intended, path):
    """Decode the file, print its measurements, and return False if a check fails."""
    decoded = decode(path)
    problems = []
    if len(decoded) != len(intended):
        problems.append(f"decoded {len(decoded)} samples, expected {len(intended)}")
        decoded = np.resize(decoded, len(intended))
    offset = lag(intended, decoded)
    if offset:
        problems.append(f"decoded audio is offset by {offset} samples")
    peak = to_db(np.max(np.abs(decoded)))
    spectrum = np.abs(np.fft.rfft(decoded)) ** 2
    centroid = float(np.sum(np.fft.rfftfreq(len(decoded), 1.0 / FS) * spectrum) / np.sum(spectrum))
    if loops:
        ratio, rank = seam(decoded)
        joint = f"{ratio:5.2f} (p{rank:3.0f})"
        if peak > LOOP_PEAK_LIMIT_DB:
            problems.append(f"peak {peak:.2f} dBFS")
        if rank > 99.0:
            problems.append("click at the loop joint")
    else:
        edges = max(rms(decoded[: FS // 20]), rms(decoded[-FS // 20:]))
        joint = f"first/last 50 ms {to_db(edges):.0f} dBFS"
        if edges > db(-60.0):
            problems.append("does not start and end in silence")
    print(f"{name:16s} {len(decoded) / FS:5.2f} s {len(decoded):7d} {path.stat().st_size / 1024:6.1f} KB "
          f"{to_db(rms(decoded)):6.1f} {peak:6.1f} {centroid:7.0f} Hz  {joint}"
          + "".join(f"  !! {p}" for p in problems))
    return not problems


def main():
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    print(f"writing to {OUT_DIR}")
    print(f"{'sound':16s} {'length':>7s} {'samples':>7s} {'size':>9s} {'RMS':>6s} {'peak':>6s} "
          f"{'centroid':>10s}  loop joint: ratio (rank)")
    ok = True
    for name, seconds, seed, recipe, limiter_ms in SOUNDS:
        x = recipe(int(round(seconds * FS)), np.random.default_rng(seed))
        path = OUT_DIR / f"{name}.ogg"
        loops = limiter_ms is not None
        if loops:
            x = encode_loop(x, limiter_ms, path)
        else:
            encode(x, path)
        ok &= check(name, loops, x, path)
    if not ok:
        sys.exit("some checks failed")


if __name__ == "__main__":
    main()
