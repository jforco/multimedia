# Adoro — estado de pruebas

Registro vivo de verificaciones (las tandas nuevas van **arriba**; ver skill `adoro-pruebas-md`).
Totales actuales: **97 unitarias + 66 instrumentadas**. Contexto del proyecto en
[README.md](README.md), [docs/DESARROLLO.md](docs/DESARROLLO.md) y
[docs/HARDWARE.md](docs/HARDWARE.md). Las entradas anteriores son un registro histórico: los
conteos y rutas de cada una son los de su fecha (p. ej. el proyecto vivía antes en
`E:\code\multimedia`; ahora está en `E:\code\android\multimedia`).

## Lote 9 (remoto vinculado, locale fijo, ruta de Android 8, limpieza) · 17/12/2026

- **Remoto vinculado** (`TrustedRemoteStore`, `decideRemote`): el primer remoto queda vinculado y el presentador rechaza a otros, con aviso en la portada y «Olvidar remoto» en Ajustes. Probada solo la función de decisión (4 pruebas unitarias nuevas, `TrustedRemoteTest`). **Sin verificar con dos teléfonos Bluetooth reales** (en el emulador la dirección es nula y no se rechaza nada).
- **Locale**: `UiLocale` (español) en `formatSize`, `ProjectorInfo.aspectLabel` y la autoprueba; `FormatSizeTest` espera «1,5 MB». Desaparece el aviso `DefaultLocale`.
- **Android 8**: no hay imagen de emulador de teléfono con API 26-27 y la de TV API 27 no arranca (faltan GB en `E:`). `LocalImagesTest` ahora es parametrizada y corre cada caso con `ImageDecoder` y con la ruta de `BitmapFactory` + `ExifInterface` (`LocalImages.forceLegacyDecoder`): 10/10 en el Pixel API 36. Prueba la lógica, **no** el comportamiento de un Android 8 real.
- **Repo**: 45 archivos `design/test_*` (capturas y un mp4) fuera de git y en `.gitignore` (6,6 → 1,5 MB).
- Resultado: **97 unitarias + 66 instrumentadas en verde** (XML comprobados: 14+14+12+10+9+6+1). Lint: 0 errores, 32 avisos.
- APK de entrega firmado: 2.628.245 bytes, SHA-256 `5CDB44A8EDF0A2FF5EA93C9CED66BCB489F024CD44A18E98BE94B5322E57BF5D`. No se ha instalado ni probado a mano esta versión.

## Lote 8 (lint limpio, servicio en primer plano, endurecimiento de la conexión) · 16/12/2026

- **Lint**: `:app:lintDebug` fallaba con 9 errores `NewApi` en `LocalImages.decodeWithDecoder` (estaba protegido en ejecución, pero sin `@RequiresApi(P)`). Corregido: ahora **0 errores, 30 avisos** (dependencias con versión nueva, recursos del icono, KTX…). `lintDebug` entra en los comandos de `AGENTS.md`, `docs/DESARROLLO.md` y la skill `adoro-build`.
- **`PresenterService`** (servicio en primer plano, tipo `connectedDevice`) que `MainActivity` arranca con el modo presentador. Verificado en el emulador con el APK de entrega: `dumpsys activity services` → `isForeground=true types=0x10`; con la app en segundo plano el proceso queda como `fg +50 FGS` (prioridad de primer plano). Se vio la notificación «Adoro está listo para proyectar» con su icono de proyector.
- **`ConnectionManager`**: `_state` pasa a privado, los `Job` y `reconnectAttempt` son `@Volatile`, y los intentos de reconexión fallidos se registran en el log (antes se tragaban).
- Resultado: **93 unitarias + 61 instrumentadas en verde** (XML comprobados). Al declarar el permiso, el diálogo de notificaciones tapaba la interfaz en `PresentationUiTest` (falló 1 prueba): ahora la prueba concede `POST_NOTIFICATIONS` en `prepare()`. Sin pruebas nuevas.
- APK de entrega firmado (v2 verificado): 2.628.245 bytes, SHA-256 `DDF62518D3E9CF06F5705DDB5911A0EF745DA855C93679D36CD441291418C9D7`.
- **Permiso de notificaciones** (Android 13+): el manifiesto declara `POST_NOTIFICATIONS` y `MainActivity` lo pide una sola vez al activar el presentador. Probado con el APK de entrega en una instalación limpia: aparece el diálogo del sistema; al aceptar, el permiso queda concedido y la notificación se publica (`NotificationRecord` del paquete, id 1). **No probado**: el caso «No permitir» (por lectura: no se vuelve a pedir y el servicio sigue) ni que no se repita la petición al relanzar.
- **No verificado**: que el proceso sobreviva de verdad a la presión de memoria o a una llamada en un teléfono real; que `PresenterService.stop` al cambiar de rol deje de mostrar la notificación (solo comprobado por lectura del código); Bluetooth real.

## Lote 7 (APK de entrega verificado, Coil fuera, ProGuard mínimo) · 16/12/2026

- **APK de entrega probado en `Pixel_10_API_36`** (instalado con `adb install`, `compile -m speed`), antes y después de los cambios:
  - Autoprueba de «Ajustes → Diagnóstico → Probar conexión local»: **11/11 pasos en verde** en ambos APK (la documentación decía 12; el código solo tiene 11 y se corrigió).
  - Importar PPTX (3 diapositivas), PDF (3 páginas) e imagen desde el selector del sistema; las miniaturas de la lista aparecen.
  - Proyectar PPTX (WebView, `onLoaded slides=3`), PDF e imagen en una pantalla virtual 1920×1080 (`overlay_display_devices`): se ven en el proyector simulado y en la vista previa.
  - «Simular control remoto» con una imagen proyectada, sobre el APK de entrega final: la vista del remoto (rama `RemotePreview` de `ContentRenderer`, que usa `LocalImage`) muestra la imagen.
  - Sin `FATAL EXCEPTION` en logcat. Es la primera vez que R8 procesa `FileTransfer`.
- **Coil fuera** (traía OkHttp, una pila de red, en una app «sin red»): lo sustituyen `util/LocalImages` (decodifica archivos locales reducidos, con EXIF y caché) y `ui/components/LocalImage`. `okhttp3` ya no aparece en el APK ni en el mapa de R8.
- **ProGuard mínimo**: se quitaron las reglas de kotlinx.serialization (las trae la librería) y los `-keep` de `core.model.**` y `connection.**`; queda solo el puente JavaScript del PPTX. Los modelos se ofuscan y el JSON y el protocolo siguen funcionando (autoprueba 11/11 y DataStore con los datos de antes).
- Pruebas nuevas: `LocalImagesTest` (5 instrumentadas: reducción, sin ampliar, orientación EXIF, archivo inválido, caché).
- Resultado: **93 unitarias + 61 instrumentadas en verde** (XML comprobados).
- APK de entrega firmado (v2 verificado): 2.627.393 bytes (antes 2.850.935; 4.239.366 al empezar la limpieza), SHA-256 `0CBA1E127CDF759A5CCC450388E387C8A1B1A21971A77F9C0BA4E02BFDAA0F8B`; `classes.dex` de 3,12 a 2,74 MB.
- **No verificado**: la imagen de logo del reposo elegida por el usuario (mismo `LocalImage`, pero no se eligió una en el APK de entrega), imágenes de cámara con orientación EXIF en el dispositivo real (solo en la prueba instrumentada) y Android 8 (API 26–27): el camino `BitmapFactory` de `LocalImages` no se ejecutó, porque el emulador es API 36 y desde Android 9 se usa `ImageDecoder`.

## Lote 6 (limpieza sin cambios de comportamiento) · 16/12/2026

- Iconos del lanzador: de 2 × 1254 px (1,2 MB cada uno) a 2 × 512 px (200 KB). Se conserva el arte; el logo de las pantallas de rol (120 dp) sigue nítido.
- Fuera: `navigation-compose` y `ui-tooling-preview` (sin ningún uso), `buildConfig`, 17 textos y 6 colores de `res/values` sin referencias, los dos vectores de icono no usados y `AdoroApp.instance`.
- Documentación: recuentos de pruebas solo en la cabecera de este archivo; corregido «sin commits» en `AGENTS.md` y `docs/DESARROLLO.md`; el texto del emulador de `DESARROLLO.md` ahora enlaza a `AGENTS.md`.
- Resultado: **93 unitarias + 56 instrumentadas en verde** (XML comprobados) en `Pixel_10_API_36` con `-gpu swiftshader_indirect`.
- APK de entrega firmado (esquema v2 verificado con `apksigner`): 2.850.935 bytes (antes 4.239.366), SHA-256 `6D599E2375713A9B40A3B7C88B460727FB5971DD60379BCD30ECC0F12EC651FC`. Es el primer R8 sobre el código con `FileTransfer`; **no se ejecutó la autoprueba sobre este APK** (solo se compiló y firmó).

## Lote 5 (auditoría, prioridad media): copia y validación del catálogo, trama de 1 MiB, rechazo de archivos y división de archivos grandes · 16/12/2026

- **Copia y recuperación del catálogo**: cada guardado copia antes el archivo anterior a `catalog.backup.json`, solo si ese se leyó bien. La portada, con el catálogo ilegible, ofrece «Restaurar copia» y «Empezar de cero» (con confirmación); el archivo dañado queda en `catalog.corrupt.json`. **Error evitado en revisión**: la primera versión usaba `catalog.json.bak`, que es el nombre que `AtomicFile` reserva para su recuperación y habría sido renombrado sobre el catálogo.
- **Importación validada** (`CatalogValidator`): máx. 5 MB, 5000 canciones, ids únicos y campos acotados; versión de formato más nueva rechazada; se acepta entero o nada. El catálogo de fábrica pasa la validación (prueba unitaria).
- **Trama máxima 1 MiB** (`Protocol.MAX_FRAME`, antes 16 MiB), también al enviar. Sin subir `Protocol.VERSION`: el formato no cambia. **No verificado contra un presentador de la versión anterior** (nada en el repositorio lo permite); solo se envían tramas muy por debajo del tope.
- **Rechazo por tamaño probado de extremo a extremo** (`ConnectionReadinessTest`): una oferta de 150 MB + 1 recibe `FILE_DONE(success=false)` con el motivo, sin `FILE_READY`, sin parciales y con la conexión viva; el remoto se niega a enviar un archivo (disperso) mayor que el máximo; una trama de 1 MiB + 1 corta la conexión. **El rechazo por falta de espacio solo está probado en su lógica** (`ContentLimitsTest`): no se puede simular el disco lleno.
- **División de archivos grandes, sin cambio de comportamiento**: la transferencia de archivos sale de `ConnectionManager` (1146 → 832 líneas) a `FileTransfer` (391, interna); los diálogos salen de `ControlScreen` (852 → 550) a `ControlDialogs.kt` (333). `ConnectionManager` conserva la misma superficie pública (se movió `IncomingUi` a nivel superior). Las pruebas existentes (`ConnectionReadinessTest`, `LoopbackSelfTest`) pasan sin tocarse.
- **Pruebas nuevas**: unitarias +10 (`CatalogValidatorTest` 8, `FramesTest` 2); instrumentadas +12 (`SongCatalogTest` 8, `ConnectionReadinessTest` 4).
- Resultado: **93 unitarias + 56 instrumentadas en verde**, sin fallos (comprobado en los XML, no solo en «BUILD SUCCESSFUL»), en `Pixel_10_API_36` con `-gpu swiftshader_indirect`. No se generó APK de entrega.
- **Emulador inestable, causa encontrada**: moría a mitad de Gradle (`device 'emulator-5554' not found`). Coincide con un `LiveKernelEvent 0x141` (cuelgue del driver de vídeo) y con cuelgues de `melt.exe` (Kdenlive) a la misma hora; con `hw.gpu.mode=host` el emulador usa la GPU real. Con `-gpu swiftshader_indirect` la suite completa terminó dos veces seguidas con el emulador vivo. Es una correlación, no una prueba: no se vio el registro de muerte de `qemu`. Cambiar `hw.gpu.mode` en `config.ini` **no surtió efecto**; hay que usar el flag. Sin cambios en el AVD.
- Notas de entorno: la primera ejecución de la fase fue 0 pruebas por no haber emulador; el equipo tiene poca RAM libre (≈4,6 GB de 31,8 GB con el emulador abierto) y 3,7 GB libres en `E:`.

## Lote 4 (auditoría, prioridad alta): catálogo versionado, límites de archivo y caché PDF · 15/12/2026

- **Catálogo de fábrica versionado**: `CatalogFile.factoryRevision` + `FactoryMerge`. Si `assets/songs/default.json` trae una revisión mayor que la guardada, se añaden las canciones nuevas y se renuevan las de fábrica no tocadas (`updatedAt == 0`); no se pisan las editadas ni las propias. `docx-to-json.ps1` acepta `-FactoryRevision` (por defecto 1); su salida es idéntica byte a byte a `default.json` y `design/samples/corario.json`. Limitación conocida: una canción de fábrica borrada por el usuario reaparece al subir la revisión.
- **Límites de archivo** (`ContentLimits`): 150 MB por archivo y 100 MB libres reservados, al importar y al recibir por Bluetooth. El presentador rechaza la oferta con `FILE_DONE(success=false, error)` antes de recibir datos y el remoto muestra el motivo. **Sin verificar en dispositivos reales** y sin prueba de extremo a extremo de la transferencia rechazada (solo la lógica de `ContentLimits` está probada).
- **Caché de PDF**: 64 MB, lado largo 1920 px (antes 1600×2400, ≈15 MB por página en una caché de 24 MB), precarga de la página anterior y siguiente, y `evict` al borrar el archivo. **Sin medir** el efecto en memoria ni en fluidez; solo compila y pasa la suite existente.
- **Pruebas nuevas**: `FactoryMergeTest` (6), `ContentLimitsTest` (6) y una aserción de `factoryRevision` en `DefaultCatalogTest` (unitarias); `alActualizarFusionaLaFabricaYRespetaLasEdiciones` en `SongCatalogTest` (instrumentada).
- Resultado: **83 unitarias + 44 instrumentadas en verde**, sin fallos, en `Pixel_10_API_36` (`emulator-5554`). No se generó APK de entrega en esta tanda.
- Notas de entorno: (1) al primer intento el emulador se cerró durante la compilación y Gradle falló con «device not found»; (2) la siguiente ejecución terminó «correcta» pero con **0 pruebas** por `INSTALL_FAILED_UPDATE_INCOMPATIBLE` (versión instalada con otra firma): se desinstaló `com.frc.multimedia` y se repitió; (3) hay un `emulator-5556` antiguo que no responde a adb; se ignoró con `ANDROID_SERIAL`. Un «BUILD SUCCESSFUL» no basta: comprueba `tests=` en el XML.

## Lote 3 (refactor): navegación persistente, fachada de conexión y Ajustes por secciones · 24/11/2026

- **Navegación persistente**: `Screen.route()` + `rememberSaveable` (la ruta es un String; `editor:<id>`). Al rotar o si el sistema mata el proceso, el presentador vuelve a la misma pantalla. Verificado a mano en `emulator-5554`: en Control, girar a horizontal mantiene «Diapositiva 1 de 5» y los controles; en el Editor, girar mantiene «Nueva canción» y «Guardar»; tras `am kill` y reabrir, el Editor se restaura.
- **Ciclo de vida del presentador**: sale de `PresenterNav` y vive en `MainActivity` (permiso de Bluetooth + `setPresenterMode` + `stop`), junto al `ProjectionManager`. Al dejar de ser presentador (cambio de rol o simulación) se cierra el servidor RFCOMM, que antes quedaba abierto.
- **Fachada de conexión**: `ui/ConnectionUi.kt` reúne estado, dispositivo, progreso, entrantes y mensaje de reintento en un solo `StateFlow` (`vm.connection`); los avisos siguen por `vm.transferError` (son eventos). `connectionManager` pasa a **privado**: la UI usa `vm.sendFile`, `vm.disconnect`, `vm.connectTo`, `vm.cancelReconnect` y `vm.publishThumbnail`. `ControlScreen` pasa de 5 colectores a 1.
- **Accesos y estado observable**: `vm.songById`, `vm.fileById`, `vm.thumbnailFor`; `catalogReadable` e `indexReadable` son ahora `StateFlow<Boolean>` y la portada reacciona si cambian.
- **Ajustes por secciones**: `SettingSection` y `DiagnosticsSection` en `ui/screens/SettingsComponents.kt` (con `SettingSwitch`, `RoleCard` y `OptionChip`). `SettingsScreen` pasa de **624 a 376 líneas** sin cambiar textos ni comportamiento.
- **Limpieza**: un solo colector de ajustes con siembra inicial (antes se asignaban dos veces `autoReconnect` y `textScale`); `TextSize.scale` sustituye a `scaleOf`; `showSnackbar` directo en vez del envoltorio `showMessage`.
- **Pruebas**: sin unitarias nuevas (siguen **71**). En `PresentationUiTest.click` se espera a que la ventana asiente y se rebusca el nodo (y se espera tras el toque): el diálogo de salida se cerraba antes de tiempo y el `back()` siguiente lo consumía. La suite instrumentada sigue en **43**.
- Resultado: **71 unitarias + 43 instrumentadas en verde**, sin fallos. APK de entrega firmado `app/build/outputs/apk/release/app-release.apk` (4.239.366 bytes), SHA-256 `FEC57DBF093DB4C4C508E8F665A923D7F55A7F9C819269E3405DB4930012F0B9`.
- Notas de entorno: (1) el emulador quedó con una entrada de paquete inconsistente (`INSTALL_FAILED_UPDATE_INCOMPATIBLE` con `pm list` vacío y `pm uninstall` fallando con `DELETE_FAILED_INTERNAL_ERROR`); se resolvió con un `adb reboot` en caliente; (2) `user_rotation`/`accelerometer_rotation` se dejaron en 0/1; `overlay_display_devices` en `null`.

## Lote 2 (refactor): un solo comando y un solo renderizador · 24/11/2026

- **Comando único**: `Command` gana `wireName`, `wireArg` y `fromWire(name, arg)`; `CommandMessage.toCommand()` traduce el cable. `CommandResult` (`Applied`/`SongMissing`/`FileMissing`) vive en `core/model` y el efecto en `data/projection/CommandApplier.kt` (`Command.applyTo`). Desaparecen `applyCommandLocally` (`ConnectionManager`) y `applyLocal` (`ControlScreen`): `sendCommand` y `handleCommand` usan el mismo modelo y `AppViewModel.dispatch` es el único punto de entrada (remoto o simulación → Bluetooth; presentador → `applyTo` + recientes).
- **Renderizador único**: `ui/components/ContentRenderer.kt` con `RenderMode{Projector, LocalPreview, RemotePreview, Capture}`. `SongProjection` e `IdleScreen` se mudan a `ui/components`; `ProjectionScreen` queda como envoltura del modo `Projector`; `SlidePreview` se elimina (era un alias). El negro sigue superpuesto para no destruir el visor PPTX.
- **Permiso de Bluetooth**: `rememberBluetoothAccess()` (`granted`, `onRequest`, `onOpenSettings`) sustituye las tres copias de Home, `PresenterNav` y `ConnectionScreen`. `ConnectionScreen` conserva sus textos y su tarjeta de Bluetooth apagado: reutilizar los banners habría cambiado textos visibles, así que se deja para una tanda de UI.
- Pruebas nuevas: **13 unitarias** en `CommandTest` (ida y vuelta de los 11 comandos, efectos en `ProjectionState`, canción/archivo ausente). La suite unitaria pasa de 58 a **71 casos**.
- Resultado: **71 unitarias + 43 instrumentadas en verde**, sin fallos. APK de entrega firmado `app/build/outputs/apk/release/app-release.apk` (4.239.366 bytes), SHA-256 `CDC48ECAA924048A54FD26DC217ACAD3B168EAF313B2382BE81090182870F412`.
- Verificación manual del APK firmado en `emulator-5554`: portada → «Te Alabare» → Control con la vista previa 4:3, «Siguiente» (diapositiva 2 de 5), «Pantalla negra» → «Quitar negro» y vuelta a «Pantalla negra». Sin excepciones en logcat.
- Notas de entorno: (1) tras el arranque en frío del AVD el IME (`LatinIME`) perdía caracteres con `input text` (escribía «re» en vez de «renuevame») y dos pruebas de `PresentationUiTest` fallaban; un `adb reboot` en caliente lo arregló y la tanda salió 43/43; (2) `Set-Content -Encoding UTF8` de PowerShell 5.1 añade BOM y dobla los acentos: se corrigió con `[IO.File]::WriteAllBytes` y se verificó que no queda ningún U+FFFD en `app/src`.

## Lote 1 (refactor): tipos de contenido, hash y utilidades compartidas · 24/11/2026

- **`ContentType`**: nuevo `core/model/ContentType.kt` (`PDF`/`PPTX`/`IMAGE` con `wire` y `mime`, `fromWire`, `fromMime`). `ImportedFile` conserva `type: String` (compatibilidad con el índice y el protocolo) y añade `contentType` derivado. Se sustituyen las comparaciones de cadenas mágicas en `AppViewModel`, `ConnectionManager`, `ProjectionScreen`, `SlidePreview`, `ThumbnailStore`, `FileThumbnail`, `ContentFilters` y `LoopbackSelfTest`.
- **Selector de archivos**: `FileInfo.pickerMimes` sustituye el array duplicado de `ContentListScreen` y `ControlScreen`. `FileInfo.resolve` devuelve `ResolvedFile(name, ContentType)` con la misma deducción que antes (MIME, luego extensión, si no imagen).
- **Hash y hex**: nuevo `util/Hashing.kt` (`sha256(File)`, `sha256(InputStream)`, `ByteArray.toHex()`). Se elimina el bucle duplicado de `ContentRepository` (importación y `hashFile`), el de `ConnectionManager.hashOf` y el de `ConnectionReadinessTest`.
- **JSON**: `core/AdoroJson.kt` con `storage` (legible, `encodeDefaults`) y `wire` (compacto). Lo usan `SongCatalog`, `ContentRepository` y `ConnectionManager`; el `JsonFileStore` no se toca (el catálogo siembra desde assets y el índice no).
- **Ajustes**: se borran las claves muertas `LAST_SONG_ID`/`LAST_SLIDE_INDEX` y sus setters (sin lectores ni llamadas).
- **Utilidades de presentación**: `formatSize` pasa a `util/Format.kt`; el texto de estado duplicado de Home y Control pasa a `ui/ConnectionStatus.kt` (`connectionStatusText`), con las mismas frases exactas.
- Pruebas nuevas: **22 unitarias** — `ContentTypeTest` (6), `HashingTest` (4, con el vector conocido de «abc»), `ConnectionStatusTextTest` (12). La suite unitaria pasa de 36 a **58 casos**.
- Resultado: **58 unitarias + 43 instrumentadas en verde**, sin fallos. APK de entrega firmado `app/build/outputs/apk/release/app-release.apk` (4.239.366 bytes), SHA-256 `ED9F676E816CBB1BF9975FBB17E913CDB8083DC6D5F629616B30A18B29A6AFC9`.
- Notas de entorno: (1) el AVD `Pixel_10_API_36` tenía una instantánea `default_boot` corrupta: el arranque tardaba ~4 min y System UI quedaba en ANR. Se limpió `snapshots\default_boot`, se forzó arranque en frío en `config.ini` y arrancó en ~20 s; (2) el emulador se había lanzado con la ventana oculta (`-WindowStyle Hidden`), por eso la pantalla se veía negra y las capturas salían del dispositivo sin UI visible: ahora se lanza con ventana y se comprueba el foco con `dumpsys window`; (3) `overlay_display_devices` en `null` antes y después de la tanda.

## Lote 1: avisos de Home, un solo visor PPTX y logs · 23/11/2026

- **(a) Aviso de estado del proyector en Home**: banners nuevos en `ui/components/Banners.kt` (`StatusBanner` interno, `ProjectorBanner`, `BluetoothPermissionBanner` y `BluetoothOffBanner` movido desde `HomeScreen`). Textos: «Sin proyector conectado», «Proyector desconectado» (con contenido proyectado) y «Salida de vídeo ocupada» (pantalla bloqueada por el sistema). El banner ofrece la acción «Diagnóstico» (→ `Screen.Settings`); nunca se usa el texto exacto «Ajustes» porque `PresentationUiTest.findNode` hace igualdad exacta.
- **(d) Permiso de Bluetooth denegado**: `BluetoothPermissionBanner` en Home con estado `remember` + `LifecycleResumeEffect` + launcher de permisos y salida a los ajustes de la app vía `ACTION_APPLICATION_DETAILS_SETTINGS` (acción «Ir a ajustes»; los botones «Permitir»/«Ir a ajustes» no chocan con el matcher exacto).
- **(b) Un solo render PPTX en el presentador**: nueva máquina de estados `ui/PptxPreviewMode.kt` (`PptxPreviewState{VIEWER,CAPTURE}`) con timeout de 4 s por diapositiva (auto-sanación: si la captura no llega, se vuelve al visor local). `ControlScreen` solo entra en `CAPTURE` cuando la ventana del proyector está capturando (hay remoto conectado); la vista previa muestra la captura (`AsyncImage`) en vez de abrir un segundo WebView. Sin remoto, todo sigue como antes. El negro pasó a ser un `Box` superpuesto en `ProjectionScreen` y `SlidePreview` (antes era un `return` anticipado que rompía el overlay).
- **(c) Logs en los `catch` silenciosos**: `Log.e` en `ThumbnailStore` (tag `AdoroThumb`), `PdfPageView` (`AdoroPdf`), `ContentRepository` (`AdoroContent`), `SongCatalog` y `SongRepository` — solo donde se traga un fallo de datos/render; los fallbacks esperados (`SecurityException`) quedan intactos.
- Pruebas nuevas: **9 unitarias** en `PptxPreviewModeTest` (tiempo virtual) y **9 instrumentadas** en `ComposeUiTest` (3 de `ProjectorBanner`, 1 de `BluetoothPermissionBanner`, Home+«Diagnóstico», 2 de `SlidePreview` con captura, 1 del overlay negro y 1 de integración `controlScreenDelPresentadorUsaLaCapturaDeLaVentana`). La suite instrumentada pasa de 34 a **43 casos**.
- Verificación manual de (b) en `emulator-5554`: con el overlay `1920x1080/308` activo y el PPTX de prueba (`design/samples/presentacion_prueba.pptx`, 3 diapositivas) registrado en el `ContentRepository` real, la vista previa mostró el marcador del archivo y **no** hubo ningún «Abriendo visor» en logcat (cero WebViews PPTX secundarios). La verificación se hizo con una prueba instrumentada temporal (ya eliminada) porque el input táctil del emulador quedó inestable tras varios reinicios.
- Resultado: **36 unitarias + 43 instrumentadas en verde**, sin fallos. APK de entrega firmado `app/build/outputs/apk/release/app-release.apk` (4.222.982 bytes), SHA-256 `F25BDB46B400959A31B384F252459B44C628F9AB3B899AA26B6CAC6BA6D8BB77`.
- Notas de entorno: (1) los fallos intermedios de `PresentationUiTest` («No se encontró texto…») eran del emulador degradado (ANR del launcher, input táctil sin efecto) y de estado heredado (diálogo de permiso, overlay del proyector) — todos pasaron aislados y la tanda final en limpio salió 43/43; (2) la caché de Gradle perdió `.aar` de Compose (`E:\Android\.gradle\caches\modules-2`) y el build falló con «No se puede encontrar la ruta especificada»; se recuperó con `--refresh-dependencies`.

## Compose UI, ciclo de vida y catálogo · 22/11/2026

- Se añadieron **5 pruebas de interfaz con la API de test de Compose** (`ComposeUiTest`): pantalla de rol, guía inicial, filtrado del catálogo y «Sin resultados», diálogo del buscador en el control y pantalla de reposo (logo/negra). La suite instrumentada pasa de 29 a **34 casos**.
- `AppViewModel` expone `presenting: StateFlow<Boolean>` como única fuente de verdad para abrir/cerrar la proyección; `MainActivity` recoge ese flujo y el contenido con `repeatOnLifecycle(STARTED)`. `ProjectionManager` crea y cancela su ámbito en cada `start()`/`stop()`.
- La `Presentation` del proyector destruye su `LifecycleOwner` al cerrarse el diálogo (`setOnDismissListener`), no en `onDetachedFromWindow`: una ventana puede desvincularse y volver a mostrarse, y un `LifecycleRegistry` no puede pasar de `DESTROYED` a `STARTED`. Esto corrigió un `IllegalStateException` que tumbaba la instrumentación al reconectar la pantalla externa.
- Se corrigió el catálogo de fábrica: 38 canciones tenían `chorus` como cadena en vez de lista. El origen era `docx-to-json.ps1`, donde una expresión `if` desenvuelve los arrays de un solo elemento. Se corrigió el script, se regeneró `assets/songs/default.json` (160 canciones, contenido idéntico) y se añadió `DefaultCatalogTest` (JVM) para que el JSON de fábrica no vuelva a romperse. `SongCatalog` ahora registra el error del asset y no guarda un catálogo vacío.
- Se corrigió una carrera en `ConnectionManager.scheduleReconnect()`: al desconectar mientras el reintento esperaba a Bluetooth, el bucle podía volver a escribir el aviso «Reconexión en espera…» después de limpiarlo. La limpieza ahora ocurre en `finally` y solo si ese sigue siendo el reintento actual (`reconnectJob === coroutineContext[Job]`).
- Resultado: **27 unitarias + 34 instrumentadas en verde**, sin fallos. APK de entrega firmado `app/build/outputs/apk/release/app-release.apk` (4.222.982 bytes), SHA-256 `59D77D9D6F2B670B13615FBFA729E17B429158DA1632CEF7EB95AB5AB775891F`.
- Comprobación manual del APK firmado en `emulator-5554` (`Pixel_10_API_36`, Android 16, 1080×2424): arranque limpio, rol Presentador y catálogo con «Te Alabare» y el resto de la lista.
- Nota de entorno: tras `pm clear` o una instalación nueva, este emulador puede tardar más de 10 s en verificar clases y Android mata la app por ANR de arranque. Para pruebas manuales, precompilar con `adb shell cmd package compile -m speed -f com.frc.multimedia`.

## Diagnóstico HDMI con el Epson · 14/11/2026

- Se instaló por ADB inalámbrico el APK firmado de `com.frc.multimedia` con el diagnóstico de salida de vídeo. El SHA-256 de la copia instalada coincidió con `8614D6B9617CFF6772C760E5999599DAE5C8FFB150BE51AC3990A42CD912E453`.
- El Epson mostró «Sin señal» al conectar el Galaxy S20 FE `SM-G780G` mediante el Knup `KP-AD119`. Tras reconectarlo y con Adoro cerrado, SurfaceFlinger siguió mostrando solo la pantalla integrada y Samsung DeX registró `mIsExternalDisplayConnected=false`.
- Windows detectó `EPSON PJ` por HDMI y el usuario confirmó que vio el escritorio en el Epson con el mismo cable y la misma entrada.
- Con el Knup y el Galaxy conectados a otro monitor HDMI, Android y DeX siguieron mostrando solo la pantalla integrada. El parpadeo observado al mover el cable no coincidió con un evento registrado de pantalla externa.
- Una pantalla virtual de 800 × 600 en el mismo Galaxy hizo que la versión firmada abriera una ventana de proyección en la pantalla secundaria. Al retirar la pantalla virtual, Android volvió a enumerar solo la integrada.

El fallo observado se reproduce al intentar establecer la salida de vídeo con el conjunto Galaxy–Knup en dos pantallas. Para distinguir el adaptador del puerto USB‑C del Galaxy hace falta probar con un adaptador que ya funcione con Samsung DeX o probar el Knup con otra fuente USB‑C de vídeo.

## Salida por USB‑C · 13/11/2026

El Galaxy S20 FE no envió imagen al proyector por el adaptador USB‑C → HDMI (el mismo
adaptador sí funcionaba con un portátil). La app **no pide ningún permiso ni muestra
ningún diálogo para proyectar**: usa una `Presentation` (ventana secundaria) en cuanto
Android expone la pantalla externa. Lo único que puede aparecer es el aviso del sistema
(«espejo de pantalla» / DeX) en los teléfonos que tienen salida de vídeo por USB‑C.

Para poder distinguir «el teléfono no manda nada» de «la app no pinta», se añadió:

| Cambio | Dónde | Para qué sirve |
|---|---|---|
| «Comprobar salida de vídeo» | Ajustes → Diagnóstico | Lista las pantallas que ve el sistema y dice si el teléfono **sí** está enviando imagen o **no** |
| Aviso en la tarjeta «Proyector» | Ajustes → Proyector | Explica que el adaptador debe ser DisplayPort Alt Mode y que el teléfono debe admitir salida de vídeo |
| Detección con respaldo | `ProjectionManager.findExternalDisplay()` | Si no hay pantalla de presentación, mira cualquier pantalla secundaria (algunas ROMs no la marcan como de presentación) |
| Aviso de pantalla ocupada | Ajustes → Proyector | Si la pantalla existe pero el sistema la usa (espejo de pantalla), avisa de que hay que cerrar el espejo |
| Log `AdoroProjection` | logcat | Muestra qué pantallas ve Android y cuál se está usando |

Verificado en el emulador con una pantalla externa virtual de 1920 × 1080:

| Comprobación | Resultado |
|---|---|
| Pantalla externa virtual conectada | «Proyector detectado · 16:9» (1920 × 1080) y la `Presentation` se pinta (logo de Adoro sobre el fondo celeste) |
| Diagnóstico con pantalla externa | «El teléfono SÍ está enviando imagen por USB‑C», con la lista de pantallas |
| Diagnóstico sin pantalla externa | «El teléfono NO ve ninguna pantalla externa», con la explicación (adaptador o modelo) |

Además se arregló el helper de accesibilidad de `PresentationUiTest`: miraba una sola
ventana de la app y por eso fallaba con los diálogos (orden de `automation.windows` no
fijo). Ahora recorre todas las ventanas empezando por la activa. Resultado de la tanda:
**26 unitarias + 29 instrumentadas en verde**, build de depuración y de entrega correctos.

## Galaxy S20 FE · 13/11/2026

- En el Galaxy S20 FE `SM-G780G` (Android 13, API 33) pasaron las **29 pruebas instrumentadas**. También pasaron las **26 pruebas unitarias** en la PC. Android Lint registró 0 errores y 38 advertencias.
- En la primera tanda fallaron tres pruebas al desplazar Ajustes hasta «Simular control remoto». La opción funcionó al navegar la pantalla del Galaxy. Se ajustó la automatización para calcular el gesto con las dimensiones de la pantalla y refrescar los nodos de accesibilidad en Android 13. La [tanda completa posterior](build/qa-galaxy-s20fe-final.txt) pasó las 29 pruebas.
- Se añadió un caso de transferencia interrumpida a mitad. El presentador elimina el archivo parcial, conserva la canción y la diapositiva activas, y acepta el reenvío sin duplicar el archivo.
- Se verificó la actualización firmada de `com.frc.multimedia` con Wi‑Fi y datos móviles apagados. El Galaxy conservó una canción de prueba, el ajuste de las teclas de volumen y tres archivos importados. Se abrió la canción, se navegó a la segunda página del PDF y a la segunda diapositiva del PPTX, y se mostró la imagen.
- APK firmado instalado `app/build/outputs/apk/release/app-release.apk`. SHA-256 `5EDE2DC2BDE3BEC2A602BD580948A1C00C2DFC657EC7E06727F51FC2DF8B0253`. La compilación firmada anterior se conserva en `build/adoro-1.0-base-firmada.apk`.
- La prueba de pantalla externa en la suite usó una pantalla virtual en el Galaxy. El teléfono quedó con «Alabado seas Señor» abierto en el control de proyección para la prueba manual por HDMI. El enlace Bluetooth entre dos teléfonos queda pendiente.

## Correcciones de la auditoría · 12/11/2026

| Tipo de caso | Cobertura añadida |
|---|---|
| Happy path | Conexión confirmada al recibir el estado de una canción. Búsqueda sin tildes en el catálogo y en el selector remoto. Cierre de la proyección al confirmar la salida. |
| Negativo | Estados Bluetooth malformados e incoherentes, saludo con versión incompatible, comandos antes de la confirmación y búsquedas sin coincidencias. |
| Alternativo | Presentador en reposo al conectar, reconexión al recuperar Bluetooth, salida cancelada y vuelta al rol guardado al dejar la simulación. |
| Límite | Retirar la pantalla externa durante una canción, cancelar durante la confirmación del enlace o con Bluetooth apagado, cerrar dos veces con pantalla negra y buscar texto con acentos Unicode descompuestos. |

Pasaron **26 pruebas unitarias y 28 instrumentadas**, con 20 casos nuevos. Android Lint registró 0 errores y 38 advertencias. La [salida de la tanda instrumentada](build/qa-pixel10-full-final.txt) incluye el resultado de las 28 pruebas.

La instrumentación usó el paquete de depuración `com.frc.multimedia.qa` en `Pixel_10_API_36` (`emulator-5556`, Android 16). Las pruebas de Bluetooth usaron el protocolo mediante un enlace TCP local y simularon la disponibilidad del adaptador. La validación de RFCOMM y HDMI físicos queda pendiente.

En el mismo emulador se comprobó también el control con una pantalla virtual de Android de 800 × 600. El aviso desapareció al conectar la pantalla y volvió al retirarla, con la canción aún en la diapositiva 1 de 4.

## Entrega 1.0 · 12/11/2026

- Paquete `com.frc.multimedia`, `versionName` 1.0, `versionCode` 1.
- APK de esa tanda `build/adoro-1.0-base-firmada.apk`. Firma v2 verificada con `apksigner`. El SHA-256 coincide con el archivo instalado en `emulator-5554` durante esa tanda.
- SHA-256 `F045EBBD6AC0A50027CDB1A4426AD4582D6E6D324AC6D7465D92A299B52A81D9`.
- 19 pruebas unitarias y 15 instrumentadas aprobadas en la tanda aislada. El primer lote coincidió con otra instrumentación y agotó el tiempo de espera de una miniatura. La repetición aislada completó las 15 pruebas.
- En el APK firmado se comprobó el primer arranque, la apertura y el cierre de la ventana externa al cambiar de rol, el gesto Atrás en Ajustes del remoto y el avance con volumen sin quitar la pantalla negra.
- El APK firmado abrió y navegó un PDF y un PPTX con tres diapositivas declaradas y una pieza sobrante. También rechazó un PNG con cabecera válida y píxeles dañados, mostrando el aviso de importación.
- La vista previa 4:3 mostró completo un coro de 18 líneas con el tamaño de letra «Extra grande».
- Android Lint registró 0 errores y 38 advertencias. El enlace Bluetooth entre dos teléfonos y la salida HDMI física quedan pendientes.

Para reconstruir el APK firmado, ejecutar `.\gradlew.bat :app:assembleRelease` con la configuración de firma local. Para instalarlo por ADB, ejecutar `adb -s SERIAL install -r app/build/outputs/apk/release/app-release.apk` con el serial del equipo elegido.

Android instala `com.frc.multimedia` por separado del paquete anterior `com.iglesia.adoro`. Para trasladar el catálogo, usar **Exportar catálogo** en la instalación anterior e **Importar catálogo** en la nueva. Los documentos se vuelven a importar desde su ubicación original.

## Registro anterior · 11/11/2026

Equipos usados en esa tanda:

| Equipo | Tipo | Rol usado |
|---|---|---|
| `emulator-5554` (Android 16, 1080×2424) | Emulador | Presentador y simulación de proyector |
| `B10FB678` / R36A (Android 15, 720×1440) | Teléfono físico real | Presentador y control remoto simulado |

APK de prueba: `app/build/outputs/apk/debug/app-debug.apk`.

## Revisión de fiabilidad en el emulador

- 19 pruebas unitarias y 13 instrumentadas aprobadas con el APK de depuración en `emulator-5554`.
- El bucle TCP comprueba la navegación con la pantalla en negro, la apertura del archivo exacto, el reenvío sin duplicado y la recuperación del contenido tras reconectar.
- Las pruebas de almacenamiento comprueban que se rechazan archivos ilegibles o con hash incorrecto y que se conservan los índices y catálogos que no se pueden leer.
- En la interfaz, «Siguiente» mantuvo la pantalla negra y «Quitar negro» mostró la diapositiva seleccionada. Con una pantalla simulada de 800 × 600, el modo «Cerrar» mantuvo la ventana cerrada en reposo y la volvió a abrir al elegir una canción.
- Se importaron el PDF y el PPTX de ejemplo desde el selector de Android. El PDF mostró sus dos primeras páginas y el visor PPTX cargó tres diapositivas. El control pasó a la segunda diapositiva.
- Android Lint terminó con 0 errores y 38 advertencias. El enlace Bluetooth y la salida HDMI físicos quedan pendientes.

---

## 1. Verificado con el proyector simulado (display 1920×1080 por overlay)

| Prueba | Resultado |
|---|---|
| Canción proyectada en 4:3 con barras negras dentro del display 16:9 | Correcto |
| Cambio de diapositiva (portada → estrofa → coro) en el proyector | Correcto |
| Portada, estrofas y coro como diapositivas separadas | Correcto |
| PDF importado (3 páginas): ocupa todo el ancho del proyector | Correcto |
| Cambio de página del PDF sincronizado con el control | Correcto |
| PPTX importado (3 diapositivas): ocupa todo el ancho del proyector | Correcto |
| PPTX: texto con acentos, formas (rectángulo redondeado, óvalo) e imagen incrustada | Correcto |
| Imagen importada: a ancho completo | Correcto |
| “Pantalla negra” en el proyector (y botón “Quitar negro”) | Correcto |
| Cambio de fondo (8 fondos predefinidos) en el proyector | Correcto |

## 2. Verificado en el teléfono físico R36A

| Prueba | Resultado |
|---|---|
| Instalación y primer arranque (selección de rol) | Correcto |
| Permiso de Bluetooth (Android 12+) y arranque del servidor RFCOMM | Correcto |
| Catálogo de canciones sembrado y editable | Correcto |
| Importación/exportación de catálogo con `DocumentsUI` | Correcto |
| Rol Remoto: pantalla de conexión con lista de emparejados y acceso a Ajustes | Correcto |

## 3. Verificado por simulación (prueba de bucle local)

Ajustes → Diagnóstico → **Probar conexión local** levanta dos instancias reales del
`ConnectionManager` unidas por un socket TCP en localhost (mismas tramas, comandos,
miniaturas y transferencias que por Bluetooth) y verifica 12 pasos. Resultado **12/12** en
el emulador y en el R36A, tanto en la build de depuración como en la de entrega (con R8):

1. Enlace local
2. Sincronización de estado (el remoto recibe la canción y la diapositiva actual)
3. Comandos del remoto (Siguiente · Ir a · Pantalla negra · Quitar negro · Fondo · estado devuelto)
4. Miniatura al remoto (PDF nativo, imagen con Coil, PPTX capturado del WebView)
5. Transferencia de archivo (1,6 MB en 0,5 s con ventana de 4 trozos y ACK por ventana)
6. Progreso en el presentador (barra de recepción y cierre al terminar)
7. Apertura automática del archivo recibido en el presentador
8. Reenvío sin duplicar (el presentador ya lo tenía: no se copió ni se envió otra vez)
9. Rechazo de un segundo remoto (segunda conexión rechazada)
10. Reconexión (se vuelve a sincronizar el estado)
11. Reconexión automática (el remoto reintenta solo tras perder el enlace)

Además, Ajustes → Diagnóstico → **Simular control remoto** muestra en el propio teléfono
la vista que verá el remoto (con la miniatura recibida) y aplica los comandos en local;
verificado con PDF (cambio de página 1 → 2 actualizando la miniatura).

## 3.1 Mejoras incorporadas (fases 1 a 3)

| Mejora | Cómo se ha comprobado |
|---|---|
| Reconexión Bluetooth automática con espera creciente y botón «Cancelar» | Prueba de bucle local (intento automático tras cortar el enlace) |
| Opción «Reconexión automática» (Ajustes y pantalla de conexión) | Interruptor visible y persistente |
| Progreso de recepción en el presentador | Paso 6 de la prueba de bucle local |
| Confirmación antes de borrar canción o archivo | Recorrido de la interfaz (borrado cancelado no borra) |
| Borrado múltiple de archivos (pulsación larga) | Selección y diálogo «Borrar N archivo(s)» |
| Teclas de volumen para cambiar de diapositiva | `adb shell input keyevent 24/25`: avanza y retrocede |
| Aviso de Bluetooth apagado con botón «Activar Bluetooth» | Apagado del adaptador: aparece el aviso y el diálogo del sistema |
| Filtros por tipo y orden en la lista de contenido | Filtro «PDF» muestra solo el PDF |
| Vista previa 4:3 en el editor de canciones | Diálogo «Vista previa 4:3» con selector de diapositiva |
| Transferencias con ventana deslizante (4 trozos en vuelo) | 1,6 MB en 0,5 s (antes, parada y espera por trozo) |
| Miniaturas y captura PPTX solo si hay remoto conectado | Sin remoto no se genera miniatura y el PPTX va con renderizado por hardware |
| WebView liberado al salir (memoria) | `AndroidView(onRelease = …)` |

## 3.2 Mejoras de interfaz (fases A, B y C)

| Fase | Mejora | Cómo se ha comprobado |
|---|---|---|
| A | Estado de la portada conservado (pestaña, búsqueda y scroll) al ir a Control o al editor y volver | Escrito «santo» en el buscador → abrir canción → volver: la búsqueda sigue ahí |
| A | Fila «Recientes» con lo último proyectado (máx. 5, persistente) | Tras proyectar aparece la fila; tocar una entrada vuelve a proyectarla |
| A | Vibración (`CONTEXT_CLICK`) en los botones de control | Código + recorrido (no se puede verificar la vibración en el emulador) |
| A | La tira de diapositivas se centra sola en la actual | Al pasar de diapositiva, el chip activo queda a la vista |
| A | Marca «coro» en la tira de la canción | Chip con texto «coro» visible en la diapositiva del coro |
| A | Indicador rojo «· PANTALLA NEGRA» | Visible al activar pantalla negra; desaparece al quitarla |
| A | Avisos (snackbar) de errores de importación/transferencia | Errores de `transferError` e importación fallida se muestran en pantalla |
| B | Menú «⋮» del remoto (Subir archivo / Ajustes / Desconectar) | Menú desplegable en la barra superior del remoto |
| B | Confirmación antes de desconectar el remoto | Diálogo «Desconectar» con opción de cancelar |
| B | Pantalla no se apaga mientras hay contenido proyectado | `FLAG_KEEP_SCREEN_ON` ligado a `projectionState.content` |
| B | Botón «Buscar dispositivos» (descubrimiento + «Emparejar») | Botón con estado «Buscando…», fusión emparejados+encontrados |
| B | Buscador en el selector de contenido | «doc» filtra y solo queda `documento_prueba.pdf` |
| C | Tipografía de los botones de control (`labelMedium`) | Recorrido visual |
| C | Diálogo «Ir a la diapositiva» | Ir de la 1 a la 3 → «Diapositiva 3 de 4» |
| C | Guía de inicio de 1 pantalla (3 pasos + «Empezar») | Aparece tras elegir rol; no se repite al reabrir la app |
| C | «Ajustes → Ayuda → Ver la guía de inicio» | Vuelve a mostrar la guía |
| C | Miniaturas en las listas de contenido (caché de `ThumbnailStore`) | PDF muestra la página 1 renderizada; PPTX, icono de tipo (solo se captura al proyectar) |

## 3.3 Mejoras de claridad y protección (fase D)

| # | Mejora | Cómo se ha comprobado |
|---|---|---|
| 1 | Estado de conexión en español (nunca el nombre del enum) | Pantalla de conexión del remoto: «Estado: Desconectado» (antes «Estado: DISCONNECTED») |
| 2 | El presentador ya no dice «Esperando control remoto…» | Portada y barra de Control: «Sin remoto conectado» |
| 3 | Aviso al salir del editor con cambios sin guardar | Escribir un título → retroceder → diálogo «Descartar cambios»; «Cancelar» conserva el texto y «Descartar» vuelve al inicio |
| 4 | Confirmación al cambiar de rol con proyección activa | Con una canción proyectada → Ajustes → «Remoto» → diálogo «Cambiar de rol»; «Cancelar» mantiene el rol y la proyección. Sin proyección, el cambio es directo |
| 5 | Aviso (snackbar) si la importación falla en la lista de contenido de la portada | Importar un archivo cuyo contenido ya no existe → «No se pudo importar «archivo»»; el import correcto sigue en silencio y aparece en la lista |

Al cambiar de rol con proyección activa, la proyección se cierra (`closeProjection()`),
que hasta ahora no se llamaba desde ninguna pantalla.

## 3.4 Pantalla de reposo del proyector (fases E: puntos 6 y 11)

| # | Mejora | Cómo se ha comprobado |
|---|---|---|
| 6+11 | Botón **«Reposo»** en el control: deja de proyectarse el contenido y el proyector vuelve a la pantalla de reposo | Proyectar una canción → «Reposo» → la vista previa pasa al logo y el rótulo dice «En reposo» |
| 6+11 | Tres modos de reposo en Ajustes → Proyector → **Pantalla en reposo**: *Logo*, *Negra*, *Cerrar* | Los tres chips explican lo que muestra o cierra Adoro |
| 6+11 | **Logo propio de la iglesia**: Ajustes → «Elegir imagen del logo» (se copia al almacenamiento de la app para que no caduque el permiso) | Imagen elegida → aparece en la pantalla de reposo; «Quitar la imagen» vuelve al rótulo de Adoro |
| 6+11 | El modo «Cerrar» cierra la ventana de Adoro en la pantalla externa. Al volver a proyectar se abre de nuevo | La salida física y lo que muestre el proyector dependen del dispositivo |
| 6+11 | El remoto también puede poner en reposo (comando `BACK_TO_LIST`, ya existente en el protocolo) | Simulación de control remoto: elegir canción («Diapositiva 1 de 4») → «Reposo» → «En reposo» |
| 6+11 | El modo y el logo se conservan al reiniciar la app | `am force-stop` y reapertura de la app |
| 6 | `closeProjection()` ya no está sin usar: se llama al cambiar de rol con proyección activa y al pulsar «Reposo» | Cambio de rol con una canción proyectada → la proyección se cierra |

## 3.5 Conexión del remoto y limpieza (fase F: puntos 7 a 10)

| # | Mejora | Cómo se ha comprobado |
|---|---|---|
| 7 | Estado vacío guiado de la pantalla de conexión: «Conectar en 3 pasos» (Bluetooth → Buscar → Conectar) | Pantalla de conexión del remoto antes de buscar; tras buscar sin resultados se muestra el mensaje normal |
| 8 | El camino a conectar queda autoexplicativo con la guía de 3 pasos (sin pestañas ni ajustes nuevos) | Recorrido de la pantalla de conexión |
| 9 | Fuera el servicio `TransferService`, que estaba declarado en el manifiesto pero nunca se arrancaba (y sin `startForeground`); también los permisos que solo usaba (`FOREGROUND_SERVICE`, `POST_NOTIFICATIONS`, `WAKE_LOCK`), que no usa nada de la app | Manifiesto limpio + compilación; el «keep awake» se hace con `FLAG_KEEP_SCREEN_ON` (no necesita permiso) |
| 10 | Al retroceder en la portada se pregunta solo si hay contenido proyectado | Con una canción proyectada → diálogo «Salir de la app»; «Cancelar» sigue en la app y «Salir» cierra. Sin proyección, se sale directamente |

## 3.6 Pruebas automáticas

- Unitarias (`app/src/test`, 17 pruebas): tramas del protocolo, mensajes JSON,
  secuencia de diapositivas y formato de tamaños.
- Instrumentadas (`app/src/androidTest`, 10 pruebas): deduplicación por hash, borrado,
  exportar/importar del catálogo, catálogo ilegible y **el protocolo completo** mediante
  la prueba de bucle local.
- Todas en verde con `gradlew test` y `gradlew connectedDebugAndroidTest`
  (repetidas el 11/11/2026 tras las fases D, E y F: 17 + 10 en verde).

## 3.7 Build de entrega de la tanda anterior

- `app-release.apk` firmado (clave en `keystore/adoro-release.jks`, credenciales en
  `keystore.properties`): **4,1 MB** frente a 24 MB de la build de depuración.
- R8 activado (`isMinifyEnabled`, `isShrinkResources`) con reglas para
  kotlinx.serialization, el puente JavaScript del WebView y Coil.
- Verificado en el emulador: arranque, catálogo, importación de archivos, renderizado
  PPTX (WebView + JS sin cambios) y los 12 pasos del protocolo.
- Verificado también en la build de entrega (con R8) lo nuevo: la sección «Pantalla en
  reposo», el cambio de modo y su persistencia al reiniciar (el enum sigue leyéndose
  bien tras la ofuscación).

## 4. Persistencia

| Prueba | Resultado |
|---|---|
| Edición de canción → reinstalación/actualización de la app (`adb install -r`) | La edición se conserva |
| Archivos importados (PDF, PPTX, imagen) tras actualizar la app | Se conservan |
| Exportar catálogo en el emulador → importar en el R36A | 3 canciones actualizadas, acentos correctos |
| Importar catálogo con el mismo identificador | Reemplaza la canción (no la duplica) |
| Importar dos veces el mismo PDF | Una sola copia: se reutiliza la existente (sin copia ni entrada nueva) |
| Tamaño de cada archivo en la lista de contenido | Correcto |

## 4.1 Gestión de archivos (sin duplicados)

- Cada archivo importado se guarda **una sola vez** en `filesDir/content/<uuid>/`, con su
  SHA-256 y su tamaño en el índice.
- Al importar se calcula el SHA-256 del origen: si el teléfono ya tiene ese contenido
  (importado antes o recibido del remoto) **no se copia nada** y se reutiliza la entrada
  existente.
- En el teléfono que presenta, el original sigue donde estaba (Descargas) y la app guarda
  su copia privada; esa copia es necesaria porque el permiso URI de Android es temporal.
- Remoto → presentador: el remoto envía el hash en la oferta. Si el presentador ya tiene
  ese archivo responde “ya lo tengo” y **no se transfiere nada por Bluetooth**; si no,
  se transfiere con 64 KB por trozo y ACK por trozo.
- La lista de contenido muestra tipo, número de diapositivas y tamaño, y permite borrar
  cada archivo (se borran también su copia y su entrada del índice).

---

## 5. Pendiente (requiere hardware no disponible aquí)

- **Emparejamiento y conexión Bluetooth reales entre dos teléfonos.** El emulador solo
  tiene un Bluetooth virtual (dirección `XX:XX:XX:XX:00:03`) y no puede emparejarse con
  hardware; falta el segundo teléfono. El protocolo está verificado por la prueba de
  bucle local, pero falta la prueba de campo del enlace RFCOMM (emparejamiento, alcance,
  reconexión tras salir del alcance).
- **Proyector 4:3 real.** El proyector virtual es 16:9. Las canciones siempre se
  proyectan en 4:3 con letterbox y el contenido importado a ancho completo, pero falta
  comprobarlo en un proyector antiguo de verdad.
- **Modo «Cerrar» en un proyector real:** queda pendiente observar qué muestra la salida HDMI
  al cerrar la ventana de Adoro y al volver a proyectar.
- **Carga y descarga USB‑C → HDMI reales** (el emulador no tiene salida física). Pendiente
  concreto con el S20 FE: ejecutar «Ajustes → Diagnóstico → Comprobar salida de vídeo»
  con el adaptador puesto. Si dice «El teléfono NO ve ninguna pantalla externa», el
  problema es el adaptador (los que solo funcionan con portátiles no valen) o el modelo
  del teléfono; si dice «SÍ está enviando imagen» y el proyector no muestra nada, hay que
  mirar la entrada HDMI del proyector y si el sistema tiene el «espejo de pantalla»
  abierto (en ese caso la app avisa de que la salida está ocupada).
- **Catálogo de fábrica**: ya son las **160 canciones** del corario en
  `assets/songs/default.json` (`DefaultCatalogTest` lo comprueba). Si se amplía el himnario,
  se regenera con `design/tools/docx-to-json.ps1` (skill `adoro-catalogo`).
- **Transferencia de archivos PPTX reales entre dos teléfonos**: la prueba de bucle local
  transfiere un PNG de 1.6 MB con el mismo código de troceado/ACK que usaría un PPTX.
- **Mejoras de interfaz (fases A, B y C), de claridad (fase D), de reposo (fase E) y de
  conexión (fase F) en teléfono físico**: verificadas en el emulador; en el R36A solo se
  confirmó el arranque y la selección de rol, y el teléfono de pruebas actual es el Galaxy
  S20 FE (ver «Galaxy S20 FE · 13/11/2026»). La vibración de los botones y
  el «keep awake» solo se pueden comprobar con hardware real. Las pruebas nuevas se hacen
  solo en el emulador (pantalla de 1080×2424, como la de un teléfono real).

## 6. Notas técnicas

- Toda la app funciona sin red: los assets del renderizador PPTX se sirven con
  `WebViewAssetLoader` y cualquier petición externa se responde con HTTP 403.
- El presentador envía al remoto **solo miniaturas JPEG de 480 px** de la diapositiva
  actual; el remoto nunca recibe archivos completos (solo puede enviarlos al presentador).
- Las miniaturas PPTX se capturan del `WebView` recortando el escenario exacto; PDF e
  imágenes se generan de forma nativa.
- Logs de diagnóstico (solo avisos y errores) con las etiquetas `AdoroProjection`,
  `AdoroThumb`, `AdoroPptx`, `AdoroPdf`, `AdoroContent`, `AdoroLoop` y `SongCatalog`.
- El permiso `INTERNET` del manifiesto solo sirve al socket localhost de la autoprueba
  (`LoopbackSelfTest`); no hay tráfico de red real. Detalle en `docs/ARQUITECTURA.md`.
- Trama nueva `TYPE_FILE_READY` (14): el presentador responde a la oferta de archivo
  diciendo si lo necesita o si ya lo tiene. Es backward compatible: si un teléfono
  antiguo no responde, el remoto envía los trozos igual.
