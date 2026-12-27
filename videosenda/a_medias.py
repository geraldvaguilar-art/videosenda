#!/usr/bin/env python3
"""Pone un video a medias en la base de datos de prueba, porque YouTube no deja reproducir en GitHub."""
import sqlite3
import sys
import time

db = sqlite3.connect(sys.argv[1])
fila = {
    "uid": 9001, "service_id": 0, "url": "https://www.youtube.com/watch?v=aqz-KE-bpKQ",
    "title": "Big Buck Bunny 60fps 4K", "stream_type": "VIDEO_STREAM", "duration": 635,
    "uploader": "Blender", "uploader_url": "https://www.youtube.com/channel/UCSMOQeBJ2RAnuFungnQOxLg",
    "thumbnail_url": "https://i.ytimg.com/vi/aqz-KE-bpKQ/hqdefault.jpg",
}
db.execute(f"INSERT INTO streams ({','.join(fila)}) VALUES ({','.join('?' * len(fila))})", list(fila.values()))
db.execute("INSERT INTO stream_history (stream_id, access_date, repeat_count) VALUES (9001, ?, 1)", [int(time.time() * 1000)])
db.execute("INSERT INTO stream_state (stream_id, progress_time) VALUES (9001, 250000)")
db.commit()
db.execute("PRAGMA wal_checkpoint(TRUNCATE)")
db.close()
