"""Makes the three key sounds from plain math: short, fading tones. Usage: make_sounds.py <out dir>"""
import sys, wave, numpy as np
SR = 48000  # what phones play at: other rates miss Android's fast path
def tone(ms, parts, attack):
    t = np.arange(int(SR * ms / 1000)) / SR
    x = sum(a * np.exp(-t / (tau / 1000)) * np.sin(2 * np.pi * f * t + p) for f, a, tau, p in parts)
    x *= np.minimum(1, t / (attack / 1000))
    x *= np.minimum(1, (t[-1] - t) / 0.001)  # no click at the end
    return np.concatenate([x / abs(x).max() * 0.38, np.zeros(SR // 10)])  # some phones cut off very short sounds
SOUNDS = {
    "key_click": tone(6, [(1800, 1, 1.1, 1.2), (3300, .15, .5, 0)], .08),
    "key_delete": tone(15, [(750, 1, 2.0, 0), (560, .5, 2.4, 0), (1290, .2, 1.4, 0)], 2.0),
    "key_modifier": tone(19, [(1350, 1, 1.5, .4), (980, .3, 2.0, 0), (1650, .06, 6, 0)], .5),
}
for name, x in SOUNDS.items():
    with wave.open(f"{sys.argv[1]}/{name}.wav", "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
        w.writeframes((x * 32767).astype("<i2").tobytes())
