#!/usr/bin/env python3
"""The /brag soundtrack for WiFi Doctor: 120 BPM, A major, drums + bass + pad + plucks + in-key effects.

Everything sits on one beat grid counted from the first frame: bars start at 1.0, 3.0, 5.0 ... seconds
(0-1 s is a two-beat pickup), so the reveal at 3.0 s and the scene cuts land on beats.
Writes a 44.1 kHz stereo WAV. Usage: music.py OUT.wav
"""
import sys
import wave

import numpy as np

SR = 44100
DUR = 21.0
N = int(SR * DUR)
BEAT = 0.5
BAR0 = 1.0  # first downbeat
rng = np.random.default_rng(7)

L = np.zeros(N)
R = np.zeros(N)
KL = np.zeros(N)
KR = np.zeros(N)


def midi(m):
    return 440.0 * 2 ** ((m - 69) / 12)


def t_of(bar, beat=0.0):
    return BAR0 + bar * 4 * BEAT + beat * BEAT


def add(sig, start, gain=1.0, pan=0.0, bus=None):
    i = int(round(start * SR))
    if i >= N:
        return
    sig = sig[: N - i]
    lg = gain * np.cos((pan + 1) * np.pi / 4)
    rg = gain * np.sin((pan + 1) * np.pi / 4)
    (bus or (L, R))[0][i:i + len(sig)] += sig * lg
    (bus or (L, R))[1][i:i + len(sig)] += sig * rg


def env(n, a=0.005, d=0.1, s=0.0, r=0.05, hold=None):
    """ADSR over n samples; `hold` = seconds before release (default: all of it)."""
    t = np.arange(n) / SR
    hold = (n / SR - r) if hold is None else hold
    e = np.where(t < a, t / max(a, 1e-6), s + (1 - s) * np.exp(-(t - a) / max(d, 1e-6)))
    rel = np.clip((t - hold) / max(r, 1e-6), 0, 1)
    return e * (1 - rel)


def fft_filter(x, lo=None, hi=None, q=1.0):
    """Gentle static band filter in the frequency domain (smooth 2nd-order-like slopes)."""
    X = np.fft.rfft(x)
    f = np.fft.rfftfreq(len(x), 1 / SR)
    g = np.ones_like(f)
    if hi:
        g *= 1 / np.sqrt(1 + (f / hi) ** (4 * q))
    if lo:
        g *= 1 / np.sqrt(1 + (lo / np.maximum(f, 1e-3)) ** (4 * q))
    return np.fft.irfft(X * g, len(x))


def saw(freq, n, detune=0.0, harmonics=24):
    t = np.arange(n) / SR
    out = np.zeros(n)
    f = freq * (1 + detune)
    for k in range(1, harmonics + 1):
        if f * k > 9000:
            break
        out += ((-1) ** (k + 1)) * np.sin(2 * np.pi * f * k * t + k * 0.3) / k
    return out * 0.55


def tri(freq, n):
    t = np.arange(n) / SR
    return 2 / np.pi * np.arcsin(np.sin(2 * np.pi * freq * t))


def sine(freq, n, phase=0.0):
    return np.sin(2 * np.pi * freq * np.arange(n) / SR + phase)


# ---------------- harmony ----------------
CHORDS = {  # bar -> (bass root, chord tones)
    0: (42, [54, 57, 61, 66]),   # F#m  (hook)
    1: (38, [50, 54, 57, 62]),   # D    (reveal)
    2: (45, [57, 61, 64, 69]),   # A
    3: (40, [52, 56, 59, 64]),   # E
    4: (42, [54, 57, 61, 66]),   # F#m
    5: (38, [50, 54, 57, 62]),   # D
    6: (45, [57, 61, 64, 69]),   # A
    7: (40, [52, 56, 59, 64]),   # E
    8: (38, [50, 54, 57, 62]),   # D    (outro)
    9: (45, [57, 61, 64, 69]),   # A    (final)
}
PICKUP = (42, [54, 57, 61, 66])


def chord_at(t):
    bar = int(np.floor((t - BAR0) / (4 * BEAT)))
    if bar < 0:
        return PICKUP
    return CHORDS[min(bar, 9)]


# ---------------- instruments ----------------
def kick(gain):
    n = int(0.45 * SR)
    t = np.arange(n) / SR
    f = 45 + 95 * np.exp(-t / 0.045)
    ph = 2 * np.pi * np.cumsum(f) / SR
    body = np.sin(ph) * np.exp(-t / 0.22)
    click = fft_filter(rng.standard_normal(n), lo=1500, hi=6000) * np.exp(-t / 0.004) * 0.25
    return (body + click) * gain


def clap(gain):
    n = int(0.35 * SR)
    t = np.arange(n) / SR
    noise = fft_filter(rng.standard_normal(n), lo=900, hi=5500)
    e = np.exp(-t / 0.09)
    for d in (0.0, 0.011, 0.022):
        e = e + 0.5 * np.exp(-np.maximum(t - d, 0) / 0.006) * (t >= d)
    return noise * e * gain * 0.35


def hat(gain, length=0.06):
    n = int(0.12 * SR)
    t = np.arange(n) / SR
    return fft_filter(rng.standard_normal(n), lo=7000, hi=14000) * np.exp(-t / length) * gain * 0.5


def pluck(m, gain, decay=0.28, bright=1.0):
    n = int((decay * 4 + 0.1) * SR)
    f = midi(m)
    x = 0.6 * tri(f, n) + 0.4 * saw(f, n, harmonics=8) * bright
    x = fft_filter(x, hi=3500 * bright + 600)
    return x * env(n, a=0.002, d=decay) * gain


def bell(m, gain, decay=0.9):
    n = int((decay * 4) * SR)
    f = midi(m)
    x = sine(f, n) + 0.35 * sine(f * 2.0, n) * np.exp(-np.arange(n) / SR / (decay * 0.4)) + 0.12 * sine(f * 3.01, n) * np.exp(-np.arange(n) / SR / (decay * 0.2))
    return x * env(n, a=0.003, d=decay) * gain


def pad(notes, start, length, gain, cutoff=1800):
    n = int((length + 0.6) * SR)
    x = np.zeros(n)
    for m in notes:
        for dt in (-0.004, 0.0, 0.004):
            x += saw(midi(m), n, detune=dt, harmonics=16)
    x = fft_filter(x, lo=120, hi=cutoff)
    e = env(n, a=0.25, d=10, s=1.0, r=0.5, hold=length)
    add(x * e * gain / len(notes), start, pan=-0.25)
    add(x * e * gain / len(notes), start + 0.012, pan=0.25)


def bass(m, gain, length):
    n = int((length + 0.05) * SR)
    f = midi(m)
    x = 0.8 * sine(f, n) + 0.45 * saw(f, n, harmonics=6)
    x = fft_filter(x, hi=700)
    return x * env(n, a=0.004, d=0.35, s=0.6, r=0.04, hold=length - 0.04) * gain


def swell(end, length, gain, lo=500, hi=7000):
    """A soft filtered-noise rise that peaks exactly on `end` (a cut)."""
    n = int(length * SR)
    t = np.arange(n) / SR
    x = fft_filter(rng.standard_normal(n), lo=lo, hi=hi)
    e = (t / length) ** 2.2
    add(x * e * gain, end - length, pan=-0.2)
    add(x * e * gain * 0.9, end - length + 0.007, pan=0.2)


# ---------------- arrangement ----------------
KICKS = []
FULL = (3.0, 19.0)  # drums play from the reveal to the final hit

# Drums.
b = -2
while True:
    t = BAR0 + b * BEAT
    if t >= DUR:
        break
    beat_in_bar = b % 4
    if FULL[0] <= t < FULL[1]:
        add(kick(0.85), t, bus=(KL, KR))
        KICKS.append(t)
        if beat_in_bar in (1, 3):
            add(clap(0.55), t, pan=0.05)
        add(hat(0.16), t + BEAT / 2, pan=0.3)
        add(hat(0.07, 0.03), t + BEAT / 4, pan=-0.3)
        add(hat(0.07, 0.03), t + 3 * BEAT / 4, pan=-0.3)
    elif 1.0 <= t < 3.0:
        # Hook: a muted heartbeat on 1 and 3, hats on the off-beats.
        if beat_in_bar in (0, 2):
            add(kick(0.45), t, bus=(KL, KR))
            KICKS.append(t)
        add(hat(0.08), t + BEAT / 2, pan=0.3)
    b += 1

# Final hit at 19.0.
add(kick(1.0), 19.0, bus=(KL, KR))
KICKS.append(19.0)

# Bass: 8ths from 3.0 to 19.0, root with an octave lift on the last 8th of each beat pair.
t = 3.0
while t < 19.0 - 1e-6:
    root, _ = chord_at(t)
    step = int(round((t - BAR0) / (BEAT / 2)))
    m = root + (12 if step % 4 == 3 else 0)
    add(bass(m, 0.30, BEAT / 2 - 0.02), t)
    t += BEAT / 2
# Hook bass: long F#
add(bass(42, 0.22, 1.9), 1.0)
add(bass(45, 0.5, 1.95), 19.0)

# Pads, one per bar.
for bar, (root, notes) in CHORDS.items():
    s = t_of(bar)
    if s >= DUR:
        continue
    length = 2.0 if bar < 9 else DUR - s - 0.3
    cutoff = 1100 if bar == 0 else (2200 if bar < 9 else 1600)
    pad(notes, s, length, 0.075 if bar else 0.085, cutoff)
pad(PICKUP[1], 0.0, 1.0, 0.07, 1100)

# Plucked arpeggio, 16ths, with a ping-pong dotted-8th delay (sent separately below).
DEL_L = np.zeros(N)
DEL_R = np.zeros(N)
t = 3.0
i = 0
pattern = [0, 1, 2, 3, 2, 1, 2, 3]
while t < 19.0 - 1e-6:
    _, notes = chord_at(t)
    m = notes[pattern[i % 8]] + 12
    g = 0.11 if i % 4 == 0 else 0.075
    add(pluck(m, g, decay=0.16), t, pan=0.35 if i % 2 else -0.35)
    add(pluck(m, g * 0.6, decay=0.16), t, bus=(DEL_L, DEL_R))
    t += BEAT / 4
    i += 1

# Hook: each network that lands on the chart is a pluck, climbing F#m (0.0 .. 1.5 s, on 8ths).
HOOK = [(0.0, 66), (0.25, 69), (0.5, 73), (0.75, 76), (1.0, 78), (1.25, 81), (1.5, 85)]
for s, m in HOOK:
    add(pluck(m, 0.26, decay=0.3, bright=0.9), s, pan=-0.2 + 0.07 * HOOK.index((s, m)))
    add(pluck(m, 0.14, decay=0.3), s, bus=(DEL_L, DEL_R))
# Soft 8ths after the stack lands, keeping time until the drop.
for k in range(8):
    s = 1.75 + k * 0.25 / 1.0 * 1.0
    if s >= 3.0:
        break
    m = [66, 73, 69, 73][k % 4] + 12
    add(pluck(m, 0.10, decay=0.18), s, pan=0.3 if k % 2 else -0.3)
# "Ch 6 · Moderate" chip at 2.0: a bell on the chord's fifth.
add(bell(73, 0.14), 2.0, pan=0.1)

# Lead motif: a bell phrase entering on each scene's downbeat (in key, on the grid).
MOTIF = {
    3.0: [(0, 74), (0.75, 73), (1.5, 69)],            # reveal, over D
    5.0: [(0, 76), (0.5, 73), (1.0, 69), (1.5, 71)],  # the fix, over A
    9.0: [(0, 73), (0.5, 76), (1.0, 78)],             # devices, over F#m
    13.0: [(0, 76), (0.75, 73), (1.5, 76)],           # tracker, over A
    17.0: [(0, 74), (0.5, 78), (1.0, 81)],            # outro, over D
}
for s0, notes in MOTIF.items():
    for dt, m in notes:
        add(bell(m, 0.075, decay=0.6), s0 + dt, pan=0.15)
        add(bell(m, 0.05, decay=0.6), s0 + dt, bus=(DEL_L, DEL_R))

# Effects, all on the grid and in key, mixed under the music.
for cut in (3.0, 5.0, 9.0, 13.0, 17.0):
    swell(cut, 0.5 if cut != 3.0 else 1.0, 0.05 if cut != 3.0 else 0.08)
# Tap on the tip (6.0) and the screen change.
add(pluck(81, 0.07, decay=0.05, bright=1.2), 6.0, pan=0.4)
add(pluck(88, 0.04, decay=0.08), 6.25, pan=0.45)
# Ghost hill and arrow (7.0) + chip (7.5).
add(bell(81, 0.06, decay=0.5), 7.0, pan=-0.3)
add(bell(85, 0.05, decay=0.5), 7.5, pan=-0.3)
# Device rows: tiny blips climbing the A major pentatonic on 16ths.
PENTA = [69, 71, 73, 76, 78, 81, 83, 85, 88]
for k, m in enumerate(PENTA):
    add(pluck(m + 12, 0.028, decay=0.05, bright=0.7), 9.5 + k * 0.125, pan=-0.5)
# Tracker pings (radar rings, every other beat).
for k in range(4):
    for off, m, pan in ((0.0, 76, 0.25), (0.5, 81, 0.6)):
        s = 13.2 + off + k * 1.0
        s = round(s / 0.25) * 0.25  # snap to the 16th grid
        if s < 17.0:
            add(bell(m + 12, 0.03, decay=0.35), s, pan=pan)
            add(bell(m + 12, 0.02, decay=0.35), s, bus=(DEL_L, DEL_R))
# Outro: Home slides to channel 1 (18.0 -> 18.8): a rising run, then the final chord at 19.0.
for k, m in enumerate([69, 71, 73, 76]):
    add(pluck(m + 12, 0.05, decay=0.12), 18.0 + k * 0.25, pan=-0.2)
for m in (57, 64, 69, 73, 76):
    add(bell(m + 12, 0.07, decay=1.6), 19.0, pan=(m - 66) / 30)
cn = int(1.8 * SR)
add(fft_filter(rng.standard_normal(cn), lo=4000, hi=12000) * np.exp(-np.arange(cn) / SR / 0.5) * 0.05, 19.0)

# ---------------- delay, sidechain, reverb, master ----------------
def delay(x, time, fb, taps=4):
    out = np.zeros_like(x)
    d = int(time * SR)
    g = 1.0
    for k in range(1, taps + 1):
        g *= fb
        if k * d >= len(x):
            break
        out[k * d:] += x[: len(x) - k * d] * g
    return out


dl = fft_filter(delay(DEL_L, 0.375, 0.45), lo=300, hi=5000)
dr = fft_filter(delay(DEL_R, 0.75, 0.45, taps=3), lo=300, hi=5000)
L += dl * 0.8
R += dr * 0.8 + delay(DEL_R, 0.375, 0.3, taps=1) * 0.3

# Sidechain: duck everything but the kick a little after each kick.
duck = np.ones(N)
tt = np.arange(N) / SR
for k in KICKS:
    i = int(k * SR)
    seg = tt[i:] - k
    duck[i:] = np.minimum(duck[i:], 1 - 0.35 * np.exp(-seg / 0.11))
L = L * duck + KL
R = R * duck + KR

# Reverb: convolution with a decaying, decorrelated noise tail (a small hall).
irn = int(1.6 * SR)
irt = np.arange(irn) / SR
ir_l = fft_filter(rng.standard_normal(irn), lo=200, hi=6000) * np.exp(-irt / 0.45)
ir_r = fft_filter(rng.standard_normal(irn), lo=200, hi=6000) * np.exp(-irt / 0.45)
ir_l /= np.sqrt(np.sum(ir_l ** 2))
ir_r /= np.sqrt(np.sum(ir_r ** 2))


def conv(x, ir):
    n = len(x) + len(ir)
    return np.fft.irfft(np.fft.rfft(x, n) * np.fft.rfft(ir, n), n)[: len(x)]


wet_src_l = fft_filter(L, lo=250)
wet_src_r = fft_filter(R, lo=250)
L = L + 0.22 * conv(wet_src_l, ir_l)
R = R + 0.22 * conv(wet_src_r, ir_r)

# Master: gentle high-pass, soft clip, fade the very end, normalise to -1 dBFS peak.
L = fft_filter(L, lo=30)
R = fft_filter(R, lo=30)
peak = max(np.abs(L).max(), np.abs(R).max())
L, R = L / peak * 1.25, R / peak * 1.25
L, R = np.tanh(L) / np.tanh(1.25), np.tanh(R) / np.tanh(1.25)
fade = np.clip((DUR - tt) / 0.6, 0, 1) ** 1.5
L *= fade
R *= fade
fi = np.clip(tt / 0.004, 0, 1)
L *= fi
R *= fi
peak = max(np.abs(L).max(), np.abs(R).max())
g = 10 ** (-1 / 20) / peak
data = np.stack([L * g, R * g], axis=1)
pcm = (np.clip(data, -1, 1) * 32767).astype(np.int16)
with wave.open(sys.argv[1], 'wb') as w:
    w.setnchannels(2)
    w.setsampwidth(2)
    w.setframerate(SR)
    w.writeframes(pcm.tobytes())
print('wrote', sys.argv[1], len(pcm) / SR, 's')
