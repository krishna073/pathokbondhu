#!/usr/bin/env python3
"""Regenerate legacy launcher PNGs: black-gold logo (v1.2, Krishna's pick).
Near-black navy gradient, thin gold inner ring, cream open book, gold lines/spine.
Adaptive icon is the vector in res/drawable/ic_launcher_foreground.xml."""
from PIL import Image, ImageDraw
import os
base = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'app/src/main/res')

def icon(size, path, round_=False):
    S = size * 4
    img = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    grad = Image.new('RGB', (S, S))
    gd = ImageDraw.Draw(grad)
    for y in range(S):
        t = y / S
        gd.line([(0, y), (S, y)], fill=(int(10 + 20 * t), int(15 + 26 * t), int(22 + 37 * t)))
    mask = Image.new('L', (S, S), 0)
    md = ImageDraw.Draw(mask)
    if round_:
        md.ellipse([0, 0, S, S], fill=255)
    else:
        md.rounded_rectangle([0, 0, S, S], radius=int(S * 0.22), fill=255)
    img.paste(grad, (0, 0), mask)
    d = ImageDraw.Draw(img)
    gold = (212, 175, 55, 255)
    cream = (255, 248, 220, 255)
    inset = int(S * 0.055) if not round_ else int(S * 0.10)
    d.rounded_rectangle([inset, inset, S - inset, S - inset],
                        radius=int(S * 0.185) if not round_ else int(S * 0.42),
                        outline=gold, width=max(2, S // 110))
    cx, cy = S // 2, int(S * 0.525)
    bw, bh = int(S * 0.29), int(S * 0.135)
    d.polygon([(cx, cy - int(bh * 0.55)), (cx - bw, cy - bh),
               (cx - bw, cy + bh), (cx, cy + int(bh * 0.55))], fill=cream)
    d.polygon([(cx, cy - int(bh * 0.55)), (cx + bw, cy - bh),
               (cx + bw, cy + bh), (cx, cy + int(bh * 0.55))], fill=cream)
    d.line([(cx, cy - int(bh * 0.55)), (cx, cy + int(bh * 0.55))],
           fill=(160, 120, 30, 255), width=max(2, S // 90))
    for i in range(3):
        y = cy - int(bh * 0.55) + i * int(S * 0.075)
        d.line([(cx - int(bw * 0.78), y), (cx - int(bw * 0.22), y + int(S * 0.028))],
               fill=gold, width=max(2, S // 70))
        d.line([(cx + int(bw * 0.22), y + int(S * 0.028)), (cx + int(bw * 0.78), y)],
               fill=gold, width=max(2, S // 70))
    img.resize((size, size), Image.LANCZOS).save(path)

for dens, sz in {'mdpi': 48, 'hdpi': 72, 'xhdpi': 96, 'xxhdpi': 144, 'xxxhdpi': 192}.items():
    os.makedirs(f'{base}/mipmap-{dens}', exist_ok=True)
    icon(sz, f'{base}/mipmap-{dens}/ic_launcher.png')
    icon(sz, f'{base}/mipmap-{dens}/ic_launcher_round.png', round_=True)
print('icons done')
