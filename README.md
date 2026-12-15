# Adoro

App Android para **proyectar canciones y presentaciones en un proyector de pared usando un
teléfono con salida de vídeo**, y **controlarlo a distancia desde otro teléfono**. Pensada para
el culto: sin internet, sin ordenador y con el teléfono como único equipo.

```
┌─────────────┐  USB-C → HDMI   ┌──────────────────┐
│ Presentador │ ───────────────►│ Proyector de pared│
│ (teléfono)  │                 └──────────────────┘
└──────▲──────┘
       │ Bluetooth (RFCOMM)
┌──────┴──────┐
│   Remoto    │  siguiente / anterior / coro / fondo / reposo / enviar archivo
│ (teléfono)  │
└─────────────┘
```

## Qué hace

- **Canciones**: catálogo de fábrica de 160 canciones (estrofas y coro), búsqueda sin
  distinguir acentos, editor para crear o corregir canciones y exportar/importar el catálogo
  en JSON. Siempre se proyectan en 4:3 (letterbox).
- **Contenido importado**: PPTX, PDF, JPG y PNG, a todo el ancho del proyector. No hay Word.
- **Control remoto por Bluetooth**: un teléfono presenta, otro controla. El remoto ve una
  miniatura de lo que se proyecta y puede **enviar archivos** al presentador.
- **Funciona en solitario**: el presentador se maneja desde su propia pantalla; el remoto es
  opcional.
- **Pantalla de reposo**: cuando no hay nada proyectado se muestra el logo, pantalla negra o se
  cierra la señal.
- **Sin red en runtime**: todo es local; Bluetooth solo se usa para el mando.

## Qué necesitas

| Pieza | Requisito |
|---|---|
| Teléfono presentador | Android 8.0+ (API 26) **con salida de vídeo por USB‑C (DisplayPort Alt Mode)** |
| Cable/adaptador | USB‑C → HDMI que soporte DP Alt Mode. Los que solo funcionan con portátiles **no valen** |
| Proyector | Entrada HDMI. 4:3 o 16:9, la app lo detecta |
| Teléfono remoto (opcional) | Android 8.0+ con Bluetooth |

Detalles, pruebas realizadas y qué hacer si «Sin señal»: [docs/HARDWARE.md](docs/HARDWARE.md).

## Uso rápido

1. Instala el APK en los dos teléfonos y ábrela.
2. En el teléfono que va al proyector elige **Presentador**; en el otro, **Remoto**.
3. Conecta el cable al proyector (entrada HDMI correcta) y elige una canción o un archivo.
4. Para el mando: empareja los teléfonos en Bluetooth y pulsa **Conectar** en el remoto.

Guía completa para quien lo maneja en el culto: [docs/GUIA-USO.md](docs/GUIA-USO.md).

## Documentación

| Documento | Contenido |
|---|---|
| [docs/GUIA-USO.md](docs/GUIA-USO.md) | Manejo diario y solución de problemas |
| [docs/HARDWARE.md](docs/HARDWARE.md) | Teléfonos, cables, proyectores y diagnóstico de la salida de vídeo |
| [docs/ARQUITECTURA.md](docs/ARQUITECTURA.md) | Cómo está construida la app (capas, estado, almacenamiento) |
| [docs/PROTOCOLO.md](docs/PROTOCOLO.md) | Protocolo Bluetooth presentador ↔ remoto |
| [docs/DESARROLLO.md](docs/DESARROLLO.md) | Entorno, compilación, pruebas, firma y entrega |
| [PRUEBAS.md](PRUEBAS.md) | Registro vivo de verificaciones y pendientes de hardware real |
| [CHANGELOG.md](CHANGELOG.md) | Historial de versiones |
| [AGENTS.md](AGENTS.md) | Reglas y trampas para agentes de IA (Claude Code, OpenCode…) |

## Pila técnica

Kotlin 2.4 · Jetpack Compose (Material 3) · AGP 9.5 · JDK 17 · `minSdk 26` /
`compileSdk 37` · DataStore · kotlinx.serialization · Coil · WebView local para PPTX.
Paquete `com.frc.multimedia`, un solo módulo `:app`, sin Hilt ni Room.

## Licencias de terceros

El renderizador PPTX incluido en `app/src/main/assets/pptx/` conserva su licencia y avisos
(`LICENSE-pptx-renderer.txt`, `THIRD_PARTY_NOTICES.md`).
