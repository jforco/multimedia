# Arquitectura

App de un solo módulo (`:app`, paquete `com.frc.multimedia`) en Kotlin + Jetpack Compose.
Sin Hilt, sin Room: las dependencias se crean a mano y la persistencia es DataStore + JSON.

## Visión general

```
                    ┌────────────────────── MainActivity ──────────────────────┐
                    │ elige rol · ciclo de vida del presentador · teclas volumen│
                    └───────┬───────────────────────────────────────┬──────────┘
                            │                                       │
              ┌─────────────▼────────────┐              ┌───────────▼───────────┐
              │ UI (Compose)             │              │ ProjectionManager     │
              │ Role/Onboarding/Nav      │              │ DisplayManager →      │
              │ Home · Control · Ajustes │              │ AdoroPresentation     │
              └─────────────┬────────────┘              │ (ventana en proyector)│
                            │ AppViewModel              └───────────┬───────────┘
                            ▼                                       │ observa
              ┌──────────────────────────────────────────────────────▼─────────┐
              │ AppContainer (DI manual, singleton en AdoroApp)                │
              │  ProjectionState ◄── Command.applyTo ◄── ConnectionManager     │
              │  SongRepository · ContentRepository · SettingsRepository       │
              │  ThumbnailStore · ProjectorState                               │
              └──────────────────────────────────────────────────────┬─────────┘
                                                                     │ Link
                                                   Bluetooth RFCOMM ─┴─ (TcpLink en tests)
```

## Roles

`Role { NONE, PRESENTER, REMOTE }` (`core/model/AppSettings.kt`). Flujo de arranque en
`MainActivity.setContent`:

1. `NONE` → `RoleScreen`.
2. No ha pasado la guía → `OnboardingScreen`.
3. Remoto simulado → `RemoteNav(simulated = true)`.
4. `PRESENTER` → `PresenterNav`; `REMOTE` → `RemoteNav`.

- **Presentador**: tiene la fuente de verdad del estado, abre la ventana en el proyector y
  escucha por RFCOMM. Funciona solo (sin remoto).
- **Remoto**: no proyecta. Recibe el estado, muestra una vista previa y envía comandos y
  archivos.

`MainActivity` es dueña del ciclo de vida del presentador (permiso de Bluetooth,
`setPresenterMode`, `ProjectionManager`), no la navegación: así no depende de qué pantalla
esté visible. Al dejar de ser presentador se cierra el servidor RFCOMM.

`PresenterService` es un servicio en primer plano (tipo `connectedDevice`, notificación «Adoro está
listo para proyectar») que `MainActivity` arranca con el modo presentador y para al dejarlo. No
tiene lógica: solo da prioridad al proceso para que Android no lo mate en segundo plano. Si el
sistema lo rechaza (arranque desde el fondo, permiso de Bluetooth sin conceder), la app sigue
funcionando sin él. `MainActivity` pide `POST_NOTIFICATIONS` una sola vez por instalación (Android 13+,
marca `notifications_asked` en `SharedPreferences`); al responder, `PresenterService.restart` vuelve a
publicar la notificación. Si se niega, el servicio protege el proceso igualmente, sin avisos visibles.

`ConnectionManager` solo acepta al remoto vinculado: `TrustedRemoteStore` guarda la dirección
Bluetooth del primero que saluda y `decideRemote` (función pura, con prueba unitaria) decide
`ACCEPT`, `TRUST_NEW` o `REJECT`. Un rechazo emite un aviso por `connectionNotice` (snackbar de la
portada). `Link.peerAddress` es nulo en el enlace TCP de la autoprueba, que por eso nunca se rechaza.

## Estado y comandos

- **`ProjectionState`** (`data/projection`) es el único estado de proyección: contenido,
  índice de diapositiva, fondo, negro, escala de texto, modo de reposo y logo de reposo, como
  `StateFlow`. El remoto guarda aquí una **copia** del estado del presentador.
- **`Command`** (`core/model/Command.kt`, 11 comandos) y **`Command.applyTo`**
  (`data/projection/CommandApplier.kt`) son el único punto donde un comando cambia el estado.
  Lo usan el presentador local, la simulación y el presentador que recibe el comando por
  Bluetooth. `AppViewModel.dispatch` es la entrada única desde la UI: remoto o simulación →
  Bluetooth; presentador → `applyTo` + recientes.
- El presentador observa `ProjectionState` y envía `STATE` al remoto en cada cambio
  (`ConnectionManager.observeState`).

## Proyección

- `projection/ProjectionManager` usa `DisplayManager` para encontrar la pantalla externa
  (`DISPLAY_CATEGORY_PRESENTATION`; como respaldo, cualquier pantalla que no sea la
  predeterminada) y muestra una `AdoroPresentation` (`android.app.Presentation`) con Compose.
- `ProjectorState`/`ProjectorInfo` exponen si hay proyector, su resolución, nombre y si la
  salida está «ocupada» (bloqueada por el sistema, p. ej. espejo de pantalla). La UI lo usa
  para los avisos de Home y el diagnóstico.
- **Reposo** (`IdleMode`): `LOGO` (por defecto; imagen elegida o rótulo de Adoro), `BLACK`
  (pantalla negra con señal) y `OFF` (cierra la ventana; sin señal). Se guarda en DataStore y
  se refleja en `ProjectionState.idleMode/idleLogoPath`. El botón «Reposo» envía
  `BACK_TO_LIST`.
- `FLAG_KEEP_SCREEN_ON` mientras hay contenido proyectado.
- Solo se recoge el estado mientras la actividad está visible (`repeatOnLifecycle(STARTED)`).

## Renderizado de contenido

`ui/components/ContentRenderer.kt` es el único renderizador y recibe un
`RenderMode { Projector, LocalPreview, RemotePreview, Capture }`.

| Contenido | Cómo se pinta |
|---|---|
| Canción | `SongProjection`: siempre **4:3 con letterbox**; fondo degradado (`Backgrounds`), tamaño de letra según `TextSize` (1,0 / 1,15 / 1,3) |
| PDF | `content/pdf` (`PdfPageView`, caché `PdfPageCache`: 64 MB, lado largo 1920 px, precarga de la página anterior y siguiente), ancho completo |
| PPTX | `content/pptx/PptxSlideView`: `WebView` con el renderizador JavaScript de `assets/pptx`, servido por `WebViewAssetLoader` |
| Imagen | `content/image/ImageSlide` con `ui/components/LocalImage` (`util/LocalImages`: archivos locales reducidos a 2048 px, orientación EXIF, caché en memoria; sin Coil ni pila HTTP), ancho completo |
| Reposo | `IdleScreen` |

- **Sin red**: el `WebView` solo carga desde los assets; cualquier otra petición recibe
  **HTTP 403**. `usesCleartextTraffic="false"`.
- El **negro** se superpone (no destruye el visor PPTX).
- `ui/PptxPreviewMode.kt` es una máquina de estados (`VIEWER`/`CAPTURE`, timeout de 4 s por
  diapositiva) para que haya un solo render PPTX activo en el presentador.
- Las miniaturas del PPTX se capturan del `WebView`; las de PDF e imágenes, de forma nativa
  (`ThumbnailStore`).

## Datos y almacenamiento

| Qué | Dónde | Notas |
|---|---|---|
| Ajustes | DataStore Preferences (`SettingsRepository`) | rol, fondo, formato de proyector, tamaño de texto, reconexión, teclas de volumen, guía vista, reposo |
| Catálogo | `filesDir/songs/catalog.json` (`SongCatalog`, `AtomicFile`) | siembra desde `assets/songs/default.json` (160 canciones); `ignoreUnknownKeys`. Guarda `factoryRevision`: si el asset trae una mayor, `FactoryMerge` añade las canciones de fábrica nuevas y renueva las no tocadas (`updatedAt == 0`); nunca pisa las editadas ni las propias |
| Archivos importados | `filesDir/content/<uuid>/<nombre>` + `filesDir/content/index.json` | una sola copia por SHA‑256 (`ContentRepository`) |
| Copia del catálogo | `filesDir/songs/catalog.backup.json` (y `catalog.corrupt.json` si hubo que apartar uno ilegible) | cada guardado copia antes el archivo anterior, **solo si ese se leyó bien**. No puede llamarse `catalog.json.bak`: `AtomicFile` usa ese nombre y lo renombraría sobre el catálogo |
| Logo de reposo | `filesDir/idle/` | se copia para que no caduque el permiso del selector |
| Miniaturas | `cacheDir/thumbnails/<id>_<n>.jpg` | JPEG ≤ 480 px; recuperables |
| Recepción de archivos | `cacheDir/incoming/` | parciales hasta completar la transferencia |

- `AdoroJson.storage` (legible, con valores por defecto) para catálogo e índice;
  `AdoroJson.wire` (compacto) para el protocolo. Ambos con `ignoreUnknownKeys`.
- Escritura atómica con `AtomicFile`/`util/AtomicFileText`.
- `android:allowBackup="true"`.
- **Deduplicación**: al importar o recibir un archivo se calcula su SHA‑256 (`util/Hashing`);
  si ya existe, se reutiliza.
- **Importar un catálogo** (`CatalogValidator`): máx. 5 MB, 5000 canciones, ids únicos y
  campos acotados; formato de una versión más nueva se rechaza. Se acepta **entero o nada**.
- **Catálogo ilegible**: la portada ofrece «Restaurar copia» (si hay) o «Empezar de cero»
  (catálogo de fábrica; el archivo dañado se conserva en `catalog.corrupt.json`).
- **Límites** (`data/content/ContentLimits`): 150 MB por archivo y 100 MB de espacio libre
  reservados. Valen al importar y al recibir por Bluetooth (ver `docs/PROTOCOLO.md`).

## Conexión

Resumen; el detalle está en [PROTOCOLO.md](PROTOCOLO.md).

- `ConnectionManager` (≈830 líneas) mantiene el estado (`ConnectionState`), el servidor
  RFCOMM (presentador), la conexión (remoto), la reconexión con espera creciente, el
  keep-alive y las miniaturas. La **transferencia de archivos** vive en `FileTransfer`
  (≈390 líneas, interna): recibe las tramas que le reparte el manager y le pide prestado el
  envío, el enlace actual y el estado; no conoce Bluetooth. `ConnectionManager` conserva la
  misma superficie pública (`sendFile`, `incoming`, `transferProgress`, `transferError`).
- La UI no lo toca directamente: usa `AppViewModel` y la fachada `ui/ConnectionUi.kt`
  (`vm.connection`), con `vm.sendFile`, `vm.connectTo`, `vm.disconnect`, `vm.cancelReconnect`.
- `LoopbackSelfTest` ejecuta el protocolo completo entre dos `ConnectionManager` sobre un
  `TcpLink` (privada) en localhost. Es la razón de que el manifiesto declare **`INTERNET`**; la app no
  hace ninguna otra conexión de red.

## Navegación

- Presentador (`PresenterNav`): `Home`, `Control`, `Settings`, `Editor(songId?)`. La ruta es
  un `String` guardado con `rememberSaveable` (`Screen.route()`), de modo que rotar o que el
  sistema mate el proceso devuelve a la misma pantalla. Retroceder en Home con algo
  proyectado pide confirmación.
- Remoto (`RemoteNav`): `ConnectionScreen` hasta conectar y `ControlScreen` después; Ajustes
  como superposición.

## Permisos del manifiesto

| Permiso | Para qué |
|---|---|
| `BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN` (`neverForLocation`) | Android 12+: conectar y buscar dispositivos |
| `BLUETOOTH`, `BLUETOOTH_ADMIN`, `ACCESS_FINE_LOCATION` (hasta API 30) | Bluetooth en Android 8–11 |
| `POST_NOTIFICATIONS` | Android 13+: mostrar la notificación del servicio del presentador (opcional, se pide una vez) |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CONNECTED_DEVICE` | `PresenterService`: mantiene vivo el proceso del presentador en segundo plano (con una notificación) |
| `INTERNET` | Solo el socket localhost de `LoopbackSelfTest` |

## Catálogo de canciones

El parsing del himnario es **externo y de una sola vez**:
`design/tools/docx-to-json.ps1` convierte `corario.docx` a `design/samples/corario.json`, que
se copia a `assets/songs/default.json`. La app **no** tiene parsers de documentos y no se
deben añadir. Detalle en `.opencode/skills/adoro-catalogo/SKILL.md`.

## Mapa de paquetes

| Paquete | Contenido |
|---|---|
| `connection` | RFCOMM, `Link`/`BluetoothLink` (y `TcpLink` en el test), tramas, mensajes, `ConnectionManager`, `LoopbackSelfTest`, permisos y estado de Bluetooth |
| `core/model`, `core/theme`, `core/AdoroJson` | Modelos (`Song`, `Command`, `ImportedFile`, `IdleMode`…), tema y JSON |
| `content/{pdf,pptx,song,image}` | Visores por tipo y partición de canciones en diapositivas (`Slides`) |
| `data/{projection,catalog,settings,thumbnail,content}` | Estado y repositorios |
| `projection` | `ProjectionManager`, `AdoroPresentation`, `ProjectionScreen` |
| `ui/{screens,components}` | Pantallas y componentes Compose, `AppViewModel` |
| `util` | Hash, formato, pantallas, archivos atómicos |

Los archivos más grandes son `ConnectionManager` (≈830 líneas) y `ControlScreen`
(≈550; sus diálogos están en `ControlDialogs.kt`): son los que más cuesta tocar con seguridad.
