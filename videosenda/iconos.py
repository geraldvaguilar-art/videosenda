#!/usr/bin/env python3
"""Dibuja el icono de VideoSenda (el sendero de Senda que termina en un botón de reproducir).

Solo hace falta ejecutarlo si cambia el dibujo. Necesita Pillow.
"""
import pathlib

from PIL import Image, ImageDraw

RES = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/res"
BACK, TRAIL, PLAY, WHITE = "#123C3A", "#F3EBDD", "#F2B880", "#FFFFFF"
# En una cuadrícula de 108, como los iconos adaptables
CURVES = [((38, 82), (38, 66), (66, 73), (66, 63)), ((66, 63), (66, 54), (49, 60), (49, 53))]
TRIANGLE = [(43, 25), (43, 43), (59, 34)]
WIDTH, ROUND = 7, 3
SS = 8


def draw(size, box=(0, 0, 108), trail=TRAIL, play=PLAY, back=None, radius=0):
    x0, y0, side = box
    k = size * SS / side
    img = Image.new("RGBA", (size * SS, size * SS), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    if back:
        d.rounded_rectangle((0, 0, size * SS - 1, size * SS - 1), radius * size * SS, fill=back)

    def dot(x, y, r, color):
        x, y, r = (x - x0) * k, (y - y0) * k, r * k
        d.ellipse((x - r, y - r, x + r, y + r), fill=color)

    for p in CURVES:
        for i in range(601):
            t = i / 600
            w = ((1 - t) ** 3, 3 * t * (1 - t) ** 2, 3 * t * t * (1 - t), t ** 3)
            dot(sum(a * q[0] for a, q in zip(w, p)), sum(a * q[1] for a, q in zip(w, p)),
                WIDTH / 2, trail)
    points = [((x - x0) * k, (y - y0) * k) for x, y in TRIANGLE]
    d.polygon(points, fill=play)
    d.line(points + points[:2], fill=play, width=round(ROUND * 2 * k), joint="curve")
    for x, y in TRIANGLE:
        dot(x, y, ROUND, play)
    return img.resize((size, size), Image.LANCZOS)


TIGHT = (18, 19, 70)
for name, scale in {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}.items():
    mip, res = RES / f"mipmap-{name}", RES / f"drawable-{name}"
    draw(round(108 * scale)).save(mip / "ic_launcher_foreground.png")
    draw(round(48 * scale), TIGHT, back=BACK, radius=0.22).save(mip / "ic_launcher.png")
    for icon in ("ic_newpipe_triangle_white", "ic_newpipe_update"):
        draw(round(24 * scale), TIGHT, WHITE, WHITE).save(res / f"{icon}.png")
banner = Image.new("RGBA", (320, 180), BACK)
logo = draw(150, TIGHT)
banner.alpha_composite(logo, (85, 15))
banner.save(RES / "mipmap-xhdpi/newpipe_tv_banner.png")
