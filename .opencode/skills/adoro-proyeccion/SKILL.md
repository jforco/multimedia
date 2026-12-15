---
name: Adoro Proyección
description: Detalles de la proyección a proyector (Presentation por USB-C/HDMI), el modo reposo (logo/negra/apagada) y las restricciones offline. Úsalo al tocar ProjectionManager, ProjectionScreen o la pantalla de reposo.
---

# Adoro · Proyección y reposo

## Arquitectura

- `projection/ProjectionManager.kt`: detecta la pantalla externa con `DisplayManager`
  (`DISPLAY_CATEGORY_PRESENTATION` y, como respaldo, cualquier pantalla secundaria) y
  muestra el contenido en un `android.app.Presentation` (`AdoroPresentation`).
- `projection/ProjectionScreen.kt`: pinta canción (4:3 letterbox), PDF/PPTX o imagen
  (ancho completo) y, cuando no hay contenido, la **pantalla de reposo** (`IdleScreen`).
- `ui/screens/ControlScreen.kt`: botón **«Reposo»** (comando `BACK_TO_LIST`) que deja de
  proyectar y vuelve al reposo. También lo puede pulsar el remoto (protocolo existente).
- `core/model/IdleMode.kt`: `LOGO` (por defecto), `BLACK`, `OFF`. Se persiste en DataStore
  y se refleja en `ProjectionState.idleMode` / `idleLogoPath`.
- `SettingsScreen`: Ajustes → Proyector → **Pantalla en reposo** (3 modos) y
  «Elegir imagen del logo» (se copia a `filesDir/idle` para que no caduque el permiso).
- Modo `OFF`: `ProjectionManager` cierra la ventana de proyección (el proyector queda sin
  señal); al volver a proyectar algo, la reabre.
- Ajustes → Diagnóstico → **Comprobar salida de vídeo**: lista las pantallas y dice si el
  teléfono envía imagen. Logcat: etiqueta `AdoroProjection`.

## Restricciones

- **Sin red en runtime**: el renderizador PPTX se sirve con `WebViewAssetLoader` y todo lo
  externo responde 403. Bluetooth solo para el control remoto.
- Las canciones siempre en 4:3; el contenido importado usa todo el ancho del proyector.
- `FLAG_KEEP_SCREEN_ON` mientras hay contenido proyectado (no requiere permiso).
- Simulación de proyector en emulador:
  `adb shell settings put global overlay_display_devices 1920x1080/308`.
