#!/usr/bin/env python3
"""Sirve el video de prueba al emulador, porque YouTube no deja reproducir en GitHub."""
import http.server
import re
import sys

datos = open(sys.argv[1], "rb").read()


class Servidor(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        self.rfile.read(int(self.headers.get("Content-Length") or 0))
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
            self.wfile.write(parte)
        except OSError:
            pass  # el reproductor cierra cuando ya tiene bastante

    do_POST = do_GET


http.server.ThreadingHTTPServer(("127.0.0.1", 8000), Servidor).serve_forever()
