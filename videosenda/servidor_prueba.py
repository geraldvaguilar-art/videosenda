#!/usr/bin/env python3
"""Sirve los videos de prueba al emulador, porque YouTube no deja reproducir en GitHub.

Lo que se pide queda en pedidos.txt, para saber qué audio y qué subtítulos usó la app.
"""
import http.server
import os
import re
import time
from urllib.parse import parse_qs, urlparse

SEGUNDOS = 180
usados, negados = set(), set()


def negado(enlace):
    """Al crear el archivo «negar», los enlaces ya usados dejan de servir, como hace YouTube."""
    if os.path.exists("negar"):
        negados.update(usados)
        os.remove("negar")
    return enlace in negados


def subtitulos(consulta):
    idioma = consulta.get("tlang", consulta["lang"])[0]
    texto = {"es": "Subtítulo en español", "en": "English subtitle"}[idioma]
    return (f'<tt xmlns="http://www.w3.org/ns/ttml"><body><div>'
            f'<p begin="00:00:00.000" end="00:03:00.000">{texto}</p></div></body></tt>').encode()


class Servidor(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        self.rfile.read(int(self.headers.get("Content-Length") or 0))
        with open("pedidos.txt", "a", encoding="utf-8") as pedidos:
            pedidos.write(self.path + "\n")
        if negado(self.path):
            self.send_error(403)
            return
        usados.add(self.path)
        url = urlparse(self.path)
        archivo = os.path.basename(url.path)
        if archivo == "subtitulos":
            datos, tipo = subtitulos(parse_qs(url.query)), "application/ttml+xml"
        elif archivo in ("video.mp4", "solo.mp4", "en.m4a", "es.m4a"):
            with open(archivo, "rb") as contenido:
                datos, tipo = contenido.read(), "audio/mp4" if archivo.endswith("m4a") else "video/mp4"
        else:
            self.send_error(404)
            return
        rango = re.match(r"bytes=(\d+)-(\d*)", self.headers.get("Range") or "")
        inicio = int(rango[1]) if rango else 0
        fin = int(rango[2]) if rango and rango[2] else len(datos) - 1
        parte = datos[inicio:fin + 1]
        self.send_response(206 if rango else 200)
        self.send_header("Content-Type", tipo)
        self.send_header("Accept-Ranges", "bytes")
        self.send_header("Content-Length", str(len(parte)))
        if rango:
            self.send_header("Content-Range", f"bytes {inicio}-{inicio + len(parte) - 1}/{len(datos)}")
        self.end_headers()
        if self.command == "HEAD":
            return
        por_segundo = max(len(datos) // SEGUNDOS, 1024)
        try:
            # Medio minuto de golpe y el resto casi al ritmo del video, para poder cortarlo a la mitad
            for i in range(0, len(parte), por_segundo):
                if negado(self.path):
                    self.close_connection = True
                    return
                self.wfile.write(parte[i:i + por_segundo])
                if i > 30 * por_segundo:
                    time.sleep(0.6)
        except OSError:
            pass  # el reproductor cierra cuando ya tiene bastante

    do_POST = do_HEAD = do_GET


http.server.ThreadingHTTPServer(("127.0.0.1", 8000), Servidor).serve_forever()
