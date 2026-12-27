from math import exp, pi, sin
from pathlib import Path
from struct import pack
import wave

rate = 24000
sounds = {
    "chime": [(0, 523.25), (0.117, 783.99)],
    "bloom": [(0, 392), (0.047, 493.88), (0.091, 587.33)],
    "wood": [(0, 440), (0.135, 329.63)],
    "drop": [(0, 659.25)],
}


def pluck(t, hz):
    if t < 0:
        return 0
    phase = 2 * pi * hz * t
    body = sin(phase) + 0.3 * sin(phase * 2.003) + 0.09 * sin(phase * 3.01)
    tap = 0.24 * sin(phase * 4.12) * exp(-48 * t)
    return (body + tap) * (1 - exp(-340 * t)) * exp(-10 * t)


def render(notes):
    length = notes[-1][0] + 0.345
    samples = []
    for frame in range(int(rate * length)):
        t = frame / rate
        value = sum(pluck(t - start, hz) for start, hz in notes)
        samples.append(value * min(1, (length - t) / 0.032))
    scale = 23800 / max(map(abs, samples))
    return b"".join(pack("<h", round(value * scale)) for value in samples)


out = Path(__file__).resolve().parents[1] / "assets" / "sounds"
out.mkdir(exist_ok=True)
for name, notes in sounds.items():
    with wave.open(str(out / f"{name}.wav"), "wb") as file:
        file.setparams((1, 2, rate, 0, "NONE", ""))
        file.writeframes(render(notes))
