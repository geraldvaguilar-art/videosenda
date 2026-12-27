#!/usr/bin/env python3
"""Pone el nombre VideoSenda en los textos de la app, en todos los idiomas.

Se ejecuta antes de compilar y no se guarda el resultado: así los archivos de textos siguen
iguales a los de NewPipe y sus novedades entran sin conflictos.
"""
import pathlib
import re

ROOT = pathlib.Path(__file__).resolve().parent.parent

# Estos hablan de NewPipe o de su equipo de verdad, así que se quedan como están.
KEEP = {
    "api23_requirement_dialog_message",
    "api23_requirement_dialog_title",
    "contribution_encouragement",
    "donation_encouragement",
    "import_settings_vulnerable_format",
    "kao_dialog_warning",
    "privacy_policy_encouragement",
    "privacy_policy_title",
    "start_accept_privacy_policy",
    "website_encouragement",
}
STRING = re.compile(r'(<string name="([^"]+)"[^>]*>)(.*?)(</string>)', re.S)


def rename(match):
    start, name, text, end = match.groups()
    if name in KEEP or name == "github_url":
        return match.group(0)
    return start + text.replace("NewPipe", "VideoSenda") + end


changed = 0
for base in ("app/src/main/res", "shared/src/commonMain/composeResources"):
    for path in sorted((ROOT / base).glob("values*/strings.xml")):
        old = path.read_text(encoding="utf-8")
        new = STRING.sub(rename, old)
        if new != old:
            path.write_text(new, encoding="utf-8")
            changed += 1
print(f"Textos cambiados en {changed} archivos.")
