#!/usr/bin/env python3
"""Escribe un historial inventado, con canales conocidos, para probar la importación."""
import datetime
import json
import sys

CANALES = [
    ("NASA", "UCLA_DiR1FfKNvjuUpBHmylQ", 1, 9),
    ("Kurzgesagt – In a Nutshell", "UCsXVk37bltHxD1rDPwtNM8Q", 2, 8),
    ("Veritasium", "UCHnyfMqiRRG1u-2MsSQLbXA", 3, 7),
    ("TED", "UCAuUUnT6oDeKwE6v1NGQxug", 4, 5),
    ("3Blue1Brown", "UCYO_jab_esuFRV4b17AJtAw", 60, 6),
    ("Blender", "UCSMOQeBJ2RAnuFungnQOxLg", 90, 6),
]
VIDEOS = ["aqz-KE-bpKQ", "jNQXAC9IVRw", "dQw4w9WgXcQ", "9bZkp7q19f0"]
ahora = datetime.datetime.now(datetime.timezone.utc)
historial = []
for canal, (nombre, clave, dias, veces) in enumerate(CANALES):
    for vez in range(veces):
        video = VIDEOS[canal] if vez == 0 and canal < len(VIDEOS) else f"prueba{canal:02}{vez:03}"
        hora = ahora - datetime.timedelta(days=dias + vez)
        historial.append({
            "header": "YouTube",
            "title": f"Has visto {video}",
            "titleUrl": f"https://www.youtube.com/watch?v={video}",
            "subtitles": [{"name": nombre, "url": f"https://www.youtube.com/channel/{clave}"}],
            "time": hora.strftime("%Y-%m-%dT%H:%M:%S.000Z"),
        })
json.dump(historial, open(sys.argv[1], "w", encoding="utf-8"), ensure_ascii=False)
print(len(historial))
