#!/usr/bin/env python3
"""Escribe un ZIP inventado como el de Google Takeout, con listas antes que las suscripciones."""
import sys
import zipfile

YT = "Takeout/YouTube y YouTube Music"
HORA = "2026-12-01T10:20:30+00:00"
CABECERA = "ID de vídeo,Marca de tiempo de creación del vídeo de la lista de reproducción\n"
CANALES = [("UCLA_DiR1FfKNvjuUpBHmylQ", "NASA"), ("UCSMOQeBJ2RAnuFungnQOxLg", "Blender")]


def lista(*videos):
    return CABECERA + "".join(f"{v},{HORA}\n" for v in videos)


with zipfile.ZipFile(sys.argv[1], "w") as z:
    z.writestr(f"{YT}/listas de reproducción/listas de reproducción.csv",
               "ID de lista,Título original,Visibilidad\nPL123,Prueba,Privada\n")
    z.writestr(f"{YT}/listas de reproducción/Ver más tarde-vídeos.csv",
               lista("aqz-KE-bpKQ", "jNQXAC9IVRw", "dQw4w9WgXcQ", "noexiste000"))
    z.writestr(f"{YT}/listas de reproducción/Favoritos-vídeos.csv", lista("9bZkp7q19f0"))
    z.writestr(f"{YT}/suscripciones/suscripciones.csv", "ID del canal,URL del canal,Título del canal\n" + "".join(
        f"{c},http://www.youtube.com/channel/{c},{n}\n" for c, n in CANALES))
