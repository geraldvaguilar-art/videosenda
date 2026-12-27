# VideoSenda

App de código abierto para ver videos en Android, basada en [NewPipe](https://github.com/TeamNewPipe/NewPipe). Le agrega una portada con videos elegidos según lo que ves, calculada en tu propio teléfono y sin vincular ninguna cuenta.

Las versiones publicadas están en [Releases](https://github.com/geraldvaguilar-art/VideoSenda/releases).

## En qué se diferencia de NewPipe

- Se abre en «Para ti»: videos nuevos de los canales que más ves, relacionados con lo que miras y de canales que tenías olvidados. Puedes importar tu historial de YouTube desde Google Takeout.
- Nombre, icono e identificador propios (`app.senda.video`), así que se puede instalar junto a NewPipe.
- Los informes de error no se envían al equipo de NewPipe.
- No busca actualizaciones de NewPipe ni muestra sus avisos.

La versión de NewPipe que usa está en [`videosenda/base.txt`](videosenda/base.txt). El historial de este repositorio conserva el de NewPipe, y nuestros cambios van encima.

## Compilar

Con JDK 21 y el SDK de Android:

```
python3 videosenda/marca.py
./gradlew assembleRelease
```

El primer paso cambia el nombre en los textos y modifica esos archivos en tu copia; no guardes esos cambios en un commit.

## Licencia y créditos

VideoSenda es software libre con licencia [GPL-3.0 o posterior](LICENSE), igual que NewPipe. Casi todo el código es obra de [Team NewPipe](https://github.com/TeamNewPipe) y sus colaboradores. Modificada desde diciembre de 2026.

Es un proyecto independiente. No está hecho ni respaldado por Team NewPipe, YouTube ni Google. «NewPipe» es una marca de NewPipe e.V. Si VideoSenda falla, avisa [aquí](https://github.com/geraldvaguilar-art/VideoSenda/issues) y no en NewPipe.

*VideoSenda is an unofficial fork of NewPipe, licensed under GPL-3.0-or-later. Please do not report its bugs to the NewPipe team.*
