# NARRADOR-IA-MX — OAXACA FC NARRATOR

Aplicación Android para acompañar partidos de FC Mobile con dos comentaristas originales en español mexicano.

## Estado: MVP Android 1.0
- Captura de pantalla autorizada por el usuario mediante MediaProjection.
- OCR local con Google ML Kit para leer el marcador.
- Detección inicial de cambios de marcador.
- Dos perfiles de narración generados con Android TextToSpeech (voces y tonos del dispositivo).
- No clona ni utiliza las voces reales de comentaristas o figuras públicas.

## Compilar APK
GitHub Actions compila el APK de depuración al hacer push a `main` o al ejecutarse manualmente.

1. Abre la pestaña **Actions**.
2. Selecciona **Build Android APK**.
3. Espera a que termine correctamente.
4. Descarga el artefacto `oaxaca-fc-narrator-debug`.

## Uso
1. Instala el APK en Android 8.0 o posterior.
2. Abre OAXACA FC NARRATOR y pulsa **Iniciar narración automática**.
3. Acepta el permiso de compartir/capturar pantalla.
4. Cambia a FC Mobile. La app analiza el texto visible y anuncia cambios de marcador.
5. Regresa a la app y pulsa **Detener narración** para terminar.

## Limitaciones de esta primera versión
El MVP detecta cambios de marcador mediante OCR. Todavía no identifica de forma fiable tiros, faltas, atajadas, posesión ni todos los eventos del juego. El resultado depende de que el marcador sea visible y legible. La narración es básica y usa las voces TTS disponibles en Android.

## Requisitos
Android 8.0+, conexión a internet para descargar dependencias durante la compilación. El análisis OCR se ejecuta localmente.

Build workflow: Android SDK setup installs platform-tools explicitly.
