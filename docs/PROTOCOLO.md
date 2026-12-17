# Protocolo presentador ↔ remoto

Fuente de verdad: [`Protocol.kt`](../app/src/main/java/com/frc/multimedia/connection/Protocol.kt),
[`Frames.kt`](../app/src/main/java/com/frc/multimedia/connection/Frames.kt),
[`Messages.kt`](../app/src/main/java/com/frc/multimedia/connection/Messages.kt) y
[`ConnectionManager.kt`](../app/src/main/java/com/frc/multimedia/connection/ConnectionManager.kt).
Si este documento y el código discrepan, manda el código: corrige el documento.

## Transporte

- **Bluetooth clásico RFCOMM (SPP)**, UUID `00001101-0000-1000-8000-00805F9B34FB`.
- El **presentador es el servidor** (`listenUsingRfcommWithServiceRecord("Adoro", …)`); el
  **remoto es el cliente** y se conecta a un dispositivo emparejado.
- La capa de datos se abstrae con la interfaz `Link` (`input`, `output`, `peerName`,
  `close`). Hay dos implementaciones: `BluetoothLink` (real, en `Link.kt`) y `TcpLink`
  (TCP en `127.0.0.1`; es privada de `LoopbackSelfTest.kt` y solo sirve para esa prueba).

## Trama

```
┌───────────────┬────────┬───────────────┐
│ longitud (4B) │ tipo   │ payload       │
│ big-endian    │ (1B)   │ longitud bytes│
└───────────────┴────────┴───────────────┘
```

- Cabecera de 5 bytes (`Protocol.HEADER`). `longitud` es el tamaño del payload.
- El lector corta la conexión si `longitud < 0` o `longitud > Protocol.MAX_FRAME` (**1 MiB**;
  antes 16 MiB). Lo mayor que se envía es un trozo de archivo (64 KiB + cabecera) o una
  miniatura JPEG en Base64 (decenas de KiB). Un extremo tampoco envía tramas mayores: las
  descarta y lo registra. No cambia el formato, así que `Protocol.VERSION` sigue en 1.
- Salvo los tipos binarios (`FILE_CHUNK`), el payload es **JSON UTF‑8** compacto
  (`AdoroJson.wire`, `kotlinx.serialization`).
- Las escrituras se serializan con un mutex: una trama completa cada vez.

## Tipos de mensaje

| # | Constante | Sentido | Payload |
|---|---|---|---|
| 1 | `HELLO` | remoto → presentador | `HelloMessage(appVersion, deviceName)` |
| 2 | `STATE` | presentador → remoto | `StateMessage` |
| 3 | `CMD` | remoto → presentador | `CommandMessage(command, arg?)` |
| 4 | `FILE_OFFER` | remoto → presentador | `FileOfferMessage` |
| 5 | `FILE_CHUNK` | remoto → presentador | binario (ver abajo) |
| 6 | `FILE_ACK` | presentador → remoto | `FileAckMessage(transferId, offset)` |
| 7 | `FILE_END` | remoto → presentador | `FileEndMessage(transferId)` |
| 8 | `FILE_DONE` | presentador → remoto | `FileDoneMessage` |
| 9 | `THUMB` | presentador → remoto | `ThumbMessage` (JPEG en base64) |
| 10 | `PING` | ambos | vacío |
| 11 | `PONG` | ambos | vacío |
| 12 | `ERROR` | presentador → remoto | texto UTF‑8 plano |
| 13 | `FILE_ABORT` | remoto → presentador | `FileEndMessage(transferId)` |
| 14 | `FILE_READY` | presentador → remoto | `FileReadyMessage` |

Un mensaje en sentido contrario al de la tabla se ignora. Hasta que la conexión está
`CONNECTED`, solo se procesan `HELLO` (en el presentador) y `STATE` (en el remoto).

## Conexión y mantenimiento del enlace

1. El remoto abre el socket y envía **`HELLO`** (`appVersion = Protocol.VERSION`, hoy `1`, y
   el modelo del teléfono).
2. El presentador comprueba `appVersion`; si coincide, comprueba además que el remoto sea el
   **vinculado** (ver abajo). Si lo es, marca la conexión como establecida y responde con
   **`STATE`**.
3. El remoto da la conexión por establecida al recibir un `STATE` **válido**.
4. Si en **8 s** (`handshakeTimeoutMillis`) no se completa, se cierra con estado `ERROR`.
5. Una vez conectado, cada **5 s** se envía `PING` y el otro lado responde `PONG`. Un fallo
   de escritura o de lectura cierra el enlace.
6. **Reconexión automática (solo remoto, si el ajuste está activo)**: reintenta con espera
   `min(1000 ms · 2ⁿ, 15 s)`, con `n` limitado a 4. Si Bluetooth está apagado queda en
   espera («Reconexión en espera…») y reintenta al encenderlo. El presentador no reconecta:
   vuelve a escuchar en el servidor RFCOMM (reintento cada 1,2 s tras un error).
7. `HELLO` con una `appVersion` distinta se ignora y la conexión termina por tiempo de espera.
8. **Remoto vinculado** (solo presentador): la dirección Bluetooth del primer remoto que
   saluda queda guardada (`TrustedRemoteStore`, `SharedPreferences` `adoro_trust`). Cualquier
   otro dispositivo que salude después se rechaza: el presentador cierra el enlace sin enviar
   `STATE` y avisa en la portada (como mucho una vez por minuto). El protocolo no cambia: el
   remoto rechazado solo ve que la conexión se corta. Se desvincula con Ajustes → **Olvidar
   remoto**. Sin dirección (bucle local de la autoprueba) no se comprueba nada.

## Estado (`STATE`)

El presentador envía el estado completo cada vez que cambia (contenido, diapositiva, fondo,
negro, escala de texto). El remoto nunca decide el estado: lo recibe.

`StateMessage`: `contentType`, `contentId`, `title`, `slideIndex`, `slideCount`,
`backgroundId`, `black`, `song?`, `file?`, `textScale`.

- `contentType` ∈ `SONG`, `PDF`, `PPTX`, `IMAGE` o **`NONE`** (nada proyectado; en ese caso
  `contentId` vacío, `slideCount = 0` y `slideIndex = 0`; si no, el remoto lo rechaza).
- Para `SONG`, el mensaje lleva la canción entera (`song`): el remoto puede mostrarla aunque
  no la tenga en su catálogo. Para `PDF`/`PPTX`/`IMAGE` lleva los metadatos (`file`), no el
  archivo.
- El remoto rechaza (y no da la conexión por buena con) un estado con `contentId` que no
  coincide con el contenido, o con `slideCount < 1`.
- `textScale` se limita a `1.0–1.3` en el remoto.

## Comandos (`CMD`)

`CommandMessage(command, arg)`. Un comando desconocido o con argumento no interpretable se
descarta en silencio. Definidos en `core/model/Command.kt` (`wireName` / `wireArg` /
`fromWire`) y aplicados en un único sitio, `Command.applyTo` (`data/projection/CommandApplier.kt`).

| `command` | `arg` | Efecto |
|---|---|---|
| `NEXT` / `PREVIOUS` | — | Diapositiva siguiente / anterior (sin efecto en los extremos) |
| `GOTO` | índice (entero) | Salta a esa diapositiva |
| `SELECT_SONG` | id de canción | Proyecta la canción; si no existe → `ERROR` al remoto |
| `SELECT_FILE` | id de archivo | Proyecta el archivo; si no existe se ignora |
| `BACKGROUND` | id de fondo | Cambia el fondo de las canciones |
| `BLACK` / `UNBLACK` | — | Pantalla negra superpuesta / quitar |
| `COVER` | — | Vuelve a la diapositiva 0 |
| `CHORUS` | — | Salta al coro de la canción actual |
| `BACK_TO_LIST` | — | Deja de proyectar y vuelve al reposo |

`TYPE_ERROR` solo se envía para `SongMissing`; es el único fallo de comando que se notifica.

## Miniaturas (`THUMB`)

- Solo **presentador → remoto**: el remoto nunca recibe archivos completos.
- JPEG de **480 px de ancho máximo** (`ThumbnailStore.MAX_WIDTH`), en base64, de la diapositiva
  actual. Se envía al cambiar de diapositiva o contenido y se guarda en la caché del remoto
  (`cacheDir/thumbnails`).
- PDF e imágenes se generan de forma nativa; las de **PPTX se capturan del `WebView`** y
  llegan después (hasta entonces el remoto muestra un marcador).

## Transferencia de archivos (remoto → presentador)

```
remoto                                   presentador
  │── FILE_OFFER (id, nombre, tipo,        │
  │              tamaño, nº diap., SHA-256)►│  valida la oferta
  │◄───────────────── FILE_READY ──────────│  ready=false + fileId  → ya lo tiene
  │                                        │  ready=true            → envía
  │── FILE_CHUNK ×4 (ventana 256 KiB) ────►│
  │◄──────────────── FILE_ACK (offset) ────│  uno por trozo recibido
  │── FILE_CHUNK … ───────────────────────►│
  │── FILE_END ───────────────────────────►│  importa y verifica
  │◄───────────────── FILE_DONE ───────────│  success, fileId | error
  │── CMD SELECT_FILE(fileId) ────────────►│  proyecta el archivo
```

- **Oferta**: `FileOfferMessage(transferId, name, type, size, slideCount, hash)`. El
  presentador la rechaza con `FILE_DONE(success=false)` si el `transferId` no mide 1–128
  caracteres, `size ≤ 0`, el tipo no es soportado o `hash` no son 64 caracteres hex.
- **Límites** (`ContentLimits`): máximo **150 MB** por archivo y **100 MB** de espacio libre que
  se reservan siempre al sistema. El presentador comprueba el tamaño y el espacio (cuenta dos
  copias: caché + biblioteca) antes de aceptar y rechaza con `FILE_DONE(success=false, error)`
  sin recibir ningún trozo; el remoto muestra ese motivo. Si el archivo ya existe en la
  biblioteca no se exige espacio. Los mismos límites valen al importar desde el propio teléfono.
- **Deduplicación**: si el presentador ya tiene un archivo con ese SHA-256, tipo y tamaño,
  responde `FILE_READY(ready=false, fileId)` y **no se transfiere nada**; el remoto manda
  directamente `SELECT_FILE`. El remoto espera `FILE_READY` hasta **2,5 s**; si no llega (un
  presentador antiguo) envía los trozos igualmente.
- **Trozo** (`FILE_CHUNK`, binario): `longitud del id (4B) · id (UTF‑8) · offset (8B) ·
  datos`. `CHUNK_SIZE` = 64 KiB; el id mide 1–128 bytes.
- **Ventana**: se envían hasta `WINDOW_BYTES` = 4 trozos (256 KiB) antes de esperar el acuse.
  El presentador solo acepta trozos contiguos (`offset == recibido`); uno fuera de rango
  aborta la transferencia y envía `FILE_DONE(success=false)`.
- **Acuse y reintentos**: espera de hasta **20 s** por ventana; si vence, reintenta hasta 3
  veces reanudando desde el último `offset` confirmado; a la cuarta falla («El presentador
  dejó de responder»).
- **Fin**: `FILE_END` → el presentador copia el archivo a su biblioteca y responde
  `FILE_DONE`. El remoto espera hasta 20 s. Cualquier error del remoto envía `FILE_ABORT`;
  el presentador borra el parcial.
- El archivo parcial vive en `cacheDir/incoming/` hasta completarse.

## Compatibilidad

- `Protocol.VERSION = 1`. Cambiar el formato de trama o de un mensaje existente obliga a
  subir la versión; añadir campos **opcionales con valor por defecto** a un mensaje
  JSON no (el parser usa `ignoreUnknownKeys`).
- `FILE_READY` (14) se añadió después: es retrocompatible porque el remoto envía los trozos
  si no recibe respuesta.
- No cambies los valores numéricos de los tipos ni los `wireName` de los comandos.
- Al añadir un mensaje o comando nuevo: constante en `Protocol`, clase `@Serializable` en
  `Messages.kt`, manejo en `handleMessage`, y caso en `CommandTest`/`MessagesTest`/`FramesTest`
  y en `LoopbackSelfTest`.

## Probar sin dos teléfonos

- **Ajustes → Diagnóstico → Probar conexión local**: ejecuta `LoopbackSelfTest`
  (enlace local, sincronización de estado, comandos, miniatura, transferencia de archivo,
  apertura automática, un solo remoto, reconexión y reconexión automática) con presentador y
  remoto en el mismo teléfono sobre un `TcpLink` en `127.0.0.1`. Por eso la app declara el
  permiso `INTERNET`: no sale tráfico a ninguna red.
- **Ajustes → Diagnóstico → Simular control remoto**: abre la interfaz del remoto sobre el
  mismo teléfono, sin Bluetooth.
- Lo que **no** cubren: emparejamiento, alcance y reconexión del enlace RFCOMM real. Pendiente
  en [PRUEBAS.md](../PRUEBAS.md) §5.
