# Hardware y salida de vídeo

Adoro proyecta con una `android.app.Presentation`: una ventana en la **pantalla secundaria**
que Android expone cuando el teléfono detecta un monitor o proyector. La app **no pide
permisos ni muestra diálogos** para proyectar; solo puede aparecer el aviso del propio sistema
(«espejo de pantalla», Samsung DeX) en teléfonos con salida de vídeo por USB‑C.

> Esto implica que **la app no puede forzar la salida de vídeo**: si Android no ve una
> pantalla externa, no hay nada que pintar.

## Requisitos

| Pieza | Requisito |
|---|---|
| Presentador | Android 8.0+ y **puerto USB‑C con salida de vídeo (DisplayPort Alt Mode)**. No todos los teléfonos lo tienen; consulta las especificaciones del modelo |
| Adaptador / cable | USB‑C → HDMI con **DP Alt Mode**. Los adaptadores que solo funcionan con portátiles **no valen** |
| Proyector | Entrada HDMI. Se detecta si es 4:3 o 16:9 |
| Remoto | Cualquier teléfono con Bluetooth (no necesita salida de vídeo) |

Canciones: siempre 4:3 con letterbox. PPTX, PDF e imágenes: todo el ancho del proyector.

## Diagnóstico paso a paso

1. **Ajustes → Proyector**: tarjeta «Proyector detectado · 16:9» o «No se detecta proyector».
2. **Ajustes → Diagnóstico → Comprobar salida de vídeo**: lista las pantallas que ve
   Android y dice si el teléfono **sí** envía imagen o **no**.
3. Registro: `adb logcat -d | Select-String "AdoroProjection"` muestra qué pantallas ve
   Android y cuál se usa.

| Resultado | Interpretación | Qué hacer |
|---|---|---|
| «El teléfono NO ve ninguna pantalla externa» | El problema está **antes** de la app: adaptador o teléfono | Probar con un adaptador que ya funcione (p. ej. con Samsung DeX) o con otra fuente USB‑C; confirmar que el modelo admite salida de vídeo |
| «SÍ está enviando imagen» y el proyector no muestra nada | Problema de entrada o cable | Entrada HDMI del proyector, otro cable HDMI |
| «Salida de vídeo ocupada» | El sistema usa la pantalla (espejo, DeX) | Cerrar el espejo de pantalla |
| Detecta pantalla pero se queda en reposo | Normal: no hay nada proyectado | Elegir una canción |

## Qué se ha probado

Detalle completo en [PRUEBAS.md](../PRUEBAS.md).

| Equipo | Resultado |
|---|---|
| Emulador `Pixel_10_API_36` con pantalla virtual (`overlay_display_devices`) 1920×1080 y 800×600 | Proyección, reposo (Logo/Negra/Cerrar), reconexión de la pantalla: correctos |
| Samsung Galaxy S20 FE (`SM-G780G`, Android 13) | App, catálogo, importación de PDF/PPTX/imágenes y persistencia correctos; con el adaptador Knup `KP-AD119` y un proyector Epson **el sistema no registró ninguna pantalla externa** (SurfaceFlinger y DeX solo veían la integrada), aunque ese adaptador sí funcionaba con un portátil. No se pudo distinguir si falla el adaptador o el puerto del teléfono |

**Pendiente con hardware real**: probar con un adaptador/teléfono que se sepa compatible,
un proyector 4:3 de verdad y el modo «Cerrar» con señal HDMI real; y el enlace Bluetooth
entre dos teléfonos (emparejamiento, alcance y reconexión).

## Simular un proyector en el emulador

```powershell
adb shell settings put global overlay_display_devices 1920x1080/308    # activar
adb shell settings delete global overlay_display_devices               # quitar
```

El emulador de referencia es `Pixel_10_API_36` (1080×2424), con una pantalla parecida a la de
un teléfono real actual. No uses emuladores o teléfonos de pantalla pequeña (p. ej. el R36A)
para revisar la interfaz.

## Teléfono real por Wi‑Fi (adb inalámbrico)

```powershell
adb connect <ip>:<puerto>     # el puerto cambia cada vez que se reactiva la depuración
adb devices -l
```

La IP y el puerto salen en **Opciones de desarrollador → Depuración inalámbrica**.
