#!/usr/bin/env python3
"""Dibuja el icono de VideoSenda (el sendero de Senda que termina en un botón de reproducir).

Solo hace falta ejecutarlo si cambia el dibujo. Necesita Pillow. Con el archivo de la letra Roboto
como argumento, también hace la imagen ancha de fastlane.
"""
import math
import pathlib
import sys

from PIL import Image, ImageDraw, ImageFont

RES = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/res"
BACK, TRAIL, PLAY, WHITE = "#0F3833", "#F5EFE2", "#F59C62", "#FFFFFF"
# En una cuadrícula de 108, como los iconos adaptables. OUTLINE es el contorno del sendero, cortado
# en paralelo al triángulo.
OUTLINE = [
    (43.06, 40.09), (42.98, 40.14), (42.91, 40.21), (42.84, 40.34), (42.81, 40.48), (42.81, 40.57),
    (42.83, 40.67), (42.87, 40.75), (42.93, 40.83), (43.26, 41.21), (43.63, 41.59), (43.99, 41.93),
    (44.38, 42.26), (44.77, 42.57), (45.17, 42.86), (45.58, 43.13), (46, 43.4), (46.42, 43.64),
    (47.2, 44.05), (47.71, 44.3), (48.58, 44.69), (49.43, 45.04), (50.38, 45.39), (52.18, 46.01),
    (56.63, 47.43), (57.87, 47.86), (58.66, 48.16), (59.78, 48.62), (60.48, 48.94), (61.11, 49.27),
    (61.41, 49.44), (61.97, 49.78), (62.47, 50.13), (62.89, 50.47), (63.09, 50.66), (63.27, 50.83),
    (63.58, 51.18), (63.72, 51.37), (63.96, 51.74), (64.15, 52.11), (64.24, 52.32), (64.37, 52.75),
    (64.43, 52.99), (64.51, 53.52), (64.53, 53.82), (64.54, 54.14), (64.53, 54.46), (64.5, 54.76),
    (64.46, 55.04), (64.41, 55.3), (64.27, 55.78), (64.08, 56.24), (63.84, 56.67), (63.69, 56.9),
    (63.36, 57.32), (63.16, 57.54), (62.7, 57.99), (62.18, 58.42), (61.88, 58.64), (61.24, 59.09),
    (60.53, 59.52), (59.75, 59.96), (58.91, 60.38), (58.01, 60.8), (57.08, 61.22), (56.1, 61.64),
    (51.37, 63.54), (49.71, 64.24), (48.61, 64.72), (47.56, 65.22), (46.97, 65.51), (45.94, 66.04),
    (44.89, 66.64), (43.86, 67.28), (43.27, 67.68), (42.37, 68.34), (41.8, 68.81), (41.41, 69.14),
    (40.96, 69.56), (40.42, 70.1), (39.99, 70.57), (39.58, 71.06), (39.19, 71.57), (38.81, 72.11),
    (38.46, 72.66), (38.13, 73.24), (37.83, 73.84), (37.56, 74.45), (37.37, 74.94), (37.15, 75.59),
    (36.97, 76.25), (36.77, 77.12), (36.66, 77.81), (36.58, 78.53), (36.54, 79.11), (36.52, 79.85),
    (36.53, 80.18), (36.57, 80.52), (36.64, 80.85), (36.75, 81.18), (36.82, 81.36), (36.98, 81.66),
    (37.16, 81.95), (37.37, 82.22), (37.61, 82.46), (37.87, 82.68), (38.15, 82.88), (38.45, 83.04),
    (38.74, 83.17), (39.06, 83.28), (39.39, 83.36), (39.73, 83.4), (40.1, 83.41), (40.58, 83.36),
    (40.77, 83.32), (41.08, 83.23), (41.42, 83.1), (41.85, 82.87), (42.15, 82.66), (42.51, 82.33),
    (42.64, 82.19), (42.83, 81.94), (42.94, 81.78), (43.11, 81.48), (43.24, 81.17), (43.35, 80.84),
    (43.42, 80.53), (43.45, 80.34), (43.51, 79.11), (43.55, 78.73), (43.61, 78.36), (43.69, 78.02),
    (43.78, 77.68), (43.89, 77.37), (44, 77.07), (44.14, 76.76), (44.44, 76.21), (44.62, 75.92),
    (45.02, 75.4), (45.25, 75.12), (45.74, 74.61), (46.02, 74.35), (46.62, 73.85), (46.95, 73.6),
    (47.65, 73.11), (48.03, 72.87), (48.82, 72.4), (49.67, 71.94), (51.03, 71.27), (51.98, 70.83),
    (53.48, 70.19), (57.7, 68.49), (59.32, 67.83), (60.92, 67.12), (61.94, 66.64), (62.5, 66.36),
    (63.48, 65.84), (63.98, 65.56), (64.55, 65.22), (65.05, 64.9), (65.93, 64.3), (66.4, 63.95),
    (66.87, 63.58), (67.31, 63.19), (67.84, 62.7), (68.26, 62.26), (68.67, 61.81), (69.05, 61.33),
    (69.42, 60.83), (69.77, 60.31), (70.08, 59.77), (70.29, 59.36), (70.56, 58.78), (70.79, 58.2),
    (71.06, 57.37), (71.22, 56.74), (71.34, 56.09), (71.41, 55.6), (71.47, 54.93), (71.49, 54.05),
    (71.47, 53.41), (71.44, 52.93), (71.34, 52.13), (71.23, 51.53), (71.13, 51.1), (70.91, 50.33),
    (70.71, 49.78), (70.55, 49.39), (70.21, 48.68), (70.02, 48.33), (69.73, 47.85), (69.3, 47.22),
    (68.96, 46.78), (68.7, 46.47), (68.22, 45.95), (67.84, 45.57), (67.43, 45.2), (66.7, 44.61),
    (66.26, 44.29), (65.83, 43.99), (64.93, 43.44), (64.02, 42.94), (63.09, 42.48), (62.15, 42.07),
    (61.2, 41.68), (60.26, 41.33), (58.36, 40.68), (53.92, 39.26), (52.73, 38.85), (51.98, 38.57),
    (50.96, 38.14), (50.35, 37.85), (50.07, 37.71), (49.56, 37.42), (49.33, 37.27), (48.93, 37),
    (48.84, 36.96), (48.75, 36.93), (48.61, 36.93), (48.52, 36.95), (48.43, 36.99),
]
TRIANGLE = [(40.94, 23.85), (40.94, 36.76), (52.27, 30.24)]
ROUND = 1.62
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

    d.polygon([((x - x0) * k, (y - y0) * k) for x, y in OUTLINE], fill=trail)
    points = [((x - x0) * k, (y - y0) * k) for x, y in TRIANGLE]
    d.polygon(points, fill=play)
    d.line(points + points[:2], fill=play, width=round(ROUND * 2 * k), joint="curve")
    for x, y in TRIANGLE:
        dot(x, y, ROUND, play)
    return img.resize((size, size), Image.LANCZOS)


TIGHT = (18, 18, 72)
for name, scale in {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}.items():
    mip, res = RES / f"mipmap-{name}", RES / f"drawable-{name}"
    draw(round(108 * scale)).save(mip / "ic_launcher_foreground.png")
    draw(round(48 * scale), TIGHT, back=BACK, radius=0.22).save(mip / "ic_launcher.png")
    for icon in ("ic_newpipe_triangle_white", "ic_newpipe_update"):
        draw(round(24 * scale), TIGHT, WHITE, WHITE).save(res / f"{icon}.png")
draw(192, TIGHT, back=BACK, radius=0.22).save(
    RES.parents[3] / "fastlane/metadata/android/en-US/images/icon.png")
banner = Image.new("RGBA", (320, 180), BACK)
logo = draw(150, TIGHT)
banner.alpha_composite(logo, (85, 15))
banner.save(RES / "mipmap-xhdpi/newpipe_tv_banner.png")
draw(288, (24, 18, 66)).save(RES / "drawable-nodpi/videosenda_logo.png")

# El fondo del encabezado del menú: curvas como la del sendero, en verdes apenas más claros
W, H = 1134, 671
header = Image.new("RGB", (W * 2, H * 2), BACK)
d = ImageDraw.Draw(header)
for height, wave, thick, color in ((90, 90, 130, "#133F39"), (330, 110, 110, "#174740"), (590, 80, 150, "#133F39")):
    for i in range(-thick, W + thick, 2):
        x, y = i * 2, (height + wave * math.sin(i / W * 2 * math.pi + height / 130)) * 2
        d.ellipse((x - thick, y - thick, x + thick, y + thick), fill=color)
header.resize((W, H), Image.LANCZOS).save(RES / "drawable-nodpi/background_header.png", optimize=True)

if len(sys.argv) > 1:
    wide = Image.new("RGBA", (1024, 500), BACK)
    wide.alpha_composite(draw(340, TIGHT), (39, 80))
    font = ImageFont.truetype(sys.argv[1], 104)
    font.set_variation_by_axes([700, 100])
    ImageDraw.Draw(wide).text((339, 250), "VideoSenda", TRAIL, font, anchor="lm")
    wide.convert("RGB").save(RES.parents[3] / "fastlane/metadata/android/en-US/images/featureGraphic.png")
