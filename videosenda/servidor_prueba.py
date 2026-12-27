#!/usr/bin/env python3
"""Sirve el video de prueba al emulador, porque YouTube no deja reproducir en GitHub."""
import http.server
import os
import re
import sys
import time

datos = open(sys.argv[1], "rb").read()
POR_SEGUNDO = len(datos) // 180
usados, negados = set(), set()


def negado(enlace):
    """Al crear el archivo «negar», los enlaces ya usados dejan de servir, como hace YouTube."""
    if os.path.exists("negar"):
        negados.update(usados)
        os.remove("negar")
    return enlace in negados


class Servidor(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        self.rfile.read(int(self.headers.get("Content-Length") or 0))
        if negado(self.path):
            self.send_error(403)
            return
        usados.add(self.path)
        rango = re.match(r"bytes=(\d+)-(\d*)", self.headers.get("Range") or "")
        inicio = int(rango[1]) if rango else 0
        fin = int(rango[2]) if rango and rango[2] else len(datos) - 1
        parte = datos[inicio:fin + 1]
        self.send_response(206 if rango else 200)
        self.send_header("Content-Type", "video/mp4")
        self.send_header("Content-Length", str(len(parte)))
        if rango:
            self.send_header("Content-Range", f"bytes {inicio}-{inicio + len(parte) - 1}/{len(datos)}")
        self.end_headers()
        try:
            # Medio minuto de golpe y el resto casi al ritmo del video, para poder cortarlo a la mitad
            for i in range(0, len(parte), POR_SEGUNDO):
                if negado(self.path):
                    self.close_connection = True
                    return
                self.wfile.write(parte[i:i + POR_SEGUNDO])
                if i > 30 * POR_SEGUNDO:
                    time.sleep(0.6)
        except OSError:
            pass  # el reproductor cierra cuando ya tiene bastante

    do_POST = do_GET


http.server.ThreadingHTTPServer(("127.0.0.1", 8000), Servidor).serve_forever()
