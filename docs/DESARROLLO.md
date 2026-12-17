# Desarrollo

Guía para quien modifica Adoro. Las reglas y trampas resumidas para agentes de IA están en
[AGENTS.md](../AGENTS.md); aquí está el detalle.

## Entorno

| Herramienta | Versión |
|---|---|
| JDK | 17 |
| Android Gradle Plugin | 9.5.0 |
| Kotlin | 2.4.21 |
| Compose BOM | 2026.09.00 |
| `minSdk` / `compileSdk` / `targetSdk` | 26 / 37 / 37 |
| SDK de Android | ruta en `local.properties` (`sdk.dir`, no versionado) |

Las versiones de las dependencias están en `gradle/libs.versions.toml`. Gradle usa caché de
configuración y de compilación (`gradle.properties`).

> El proyecto es un repositorio git (rama `main`, `core.autocrlf=false`, sin remoto); los
> commits los decide el responsable del proyecto. `.gitignore` excluye `keystore*`,
> `local.properties`, `build/`, `.kotlin/` y `_snapshots/` (copias zip anteriores a git; no las
> edites).

### Catálogo de fábrica

Si cambias `assets/songs/default.json` (vía `design/tools/docx-to-json.ps1`), **sube
`-FactoryRevision`** (y `factoryRevision` del JSON): las instalaciones existentes solo reciben
las canciones nuevas o corregidas cuando la revisión del asset es mayor que la guardada. Ver
`docs/ARQUITECTURA.md` (Datos y almacenamiento). Limitación conocida: una canción de fábrica
que el usuario borró reaparece al subir la revisión.

## Compilar

Desde la raíz del proyecto:

```powershell
.\gradlew.bat :app:assembleDebug      # depuración
.\gradlew.bat :app:assembleRelease    # entrega: R8 + recursos reducidos (~2,6 MB)
```

APK de entrega: `app/build/outputs/apk/release/app-release.apk`.

### Firma

`assembleRelease` firma con `keystore.properties` (raíz) y `keystore/`. Ninguno está
versionado (`.gitignore`) ni debe copiarse a documentos o capturas. **Guárdalos en un sitio
seguro fuera del proyecto**: sin el almacén no se pueden publicar actualizaciones de la app
instalada. Sin ellos el APK de entrega sale **sin firmar**.

Las reglas de R8 están en `app/proguard-rules.pro` y son mínimas: solo el puente JavaScript del
visor PPTX. Las de kotlinx.serialization vienen con la librería, y los modelos se ofuscan.
Tras tocar dependencias, reglas o serializadores, instala el APK de entrega y lanza
Ajustes → Diagnóstico → **Probar conexión local** (11 pasos), además de proyectar un PPTX, un PDF
y una imagen: la suite instrumentada solo ejecuta la compilación de depuración.

## Pruebas

```powershell
.\gradlew.bat :app:lintDebug                                           # lint (sin errores)
.\gradlew.bat :app:testDebugUnitTest                                    # unitarias (JVM)
$env:ANDROID_SERIAL="emulator-5554"
.\gradlew.bat :app:connectedDebugAndroidTest                            # instrumentadas
```

- Una sola clase: `:app:testDebugUnitTest --tests "com.frc.multimedia.connection.FramesTest"`.
- Un solo instrumentado:
  `-Pandroid.testInstrumentationRunnerArguments.class=com.frc.multimedia.ui.PresentationUiTest#nombre`.
- Informes XML: `app/build/test-results/testDebugUnitTest/` y
  `app/build/outputs/androidTest-results/connected/`.
- `connectedDebugAndroidTest` **desinstala la app** al terminar y, con la caché de
  configuración, hay que añadir `--rerun` para repetirlo.
- Los instrumentados mezclan pruebas de Compose (`ComposeUiTest`) y de UI del sistema
  (`PresentationUiTest`, con UiAutomation): son sensibles al estado del emulador (ver
  «Trampas»).
- Tras cada tanda, registra el resultado en [PRUEBAS.md](../PRUEBAS.md) (las tandas nuevas van
  **arriba**).

### Qué cubre cada suite

| Suite | Qué comprueba |
|---|---|
| `connection/FramesTest`, `MessagesTest` | Tramas y mensajes del protocolo |
| `core/model/CommandTest`, `ContentTypeTest`, `SongSearchTest` | Comandos, tipos y búsqueda |
| `content/song/SlidesTest` | Partición de canciones en diapositivas |
| `data/catalog/DefaultCatalogTest` | El JSON de fábrica es válido (160 canciones) |
| `data/projection/ProjectionStateTest` | Estado de proyección |
| `ui/*Test`, `util/HashingTest` | Texto de estado, máquina PPTX, formato, hash |
| `androidTest/connection/*` | Bucle local de 11 pasos y disponibilidad de Bluetooth |
| `androidTest/data/*` | Catálogo y repositorio de contenido en el dispositivo |
| `androidTest/ui/*` | Interfaz Compose y flujos con la ventana del proyector |

## Emulador

- Referencia: AVD `Pixel_10_API_36` (Android 16, 1080×2424), normalmente `emulator-5554`.
- Cómo lanzarlo (ventana visible y `-gpu swiftshader_indirect`) y por qué: ver
  [AGENTS.md](../AGENTS.md).
- Proyector simulado: `adb shell settings put global overlay_display_devices 1920x1080/308`
  (y `settings delete global overlay_display_devices` para quitarlo).

## Trampas conocidas

Verificadas durante el desarrollo; la lista corta para agentes está en [AGENTS.md](../AGENTS.md).

- **PowerShell 5.1**: los `.ps1` se leen como ANSI si no tienen BOM, así que **sin acentos**;
  `>` escribe UTF‑16 (corrompe binarios: capturar con `adb shell screencap` + `adb pull`);
  `Set-Content -Encoding UTF8` añade BOM y puede doblar los acentos. Para escribir texto o
  bytes exactos, usar `[IO.File]::WriteAllBytes`.
- **Instantánea del AVD corrupta**: si el arranque tarda minutos y System UI entra en ANR,
  borrar `snapshots\default_boot` del AVD, poner `fastboot.forceColdBoot=yes` en
  `config.ini` y arrancar con `-no-snapshot-load`.
- **ANR de arranque tras `pm clear`**: precompilar con
  `adb shell cmd package compile -m speed -f com.frc.multimedia`.
- **`INSTALL_FAILED_UPDATE_INCOMPATIBLE`** con el paquete ausente de `pm list`: el emulador
  tiene una entrada inconsistente; un `adb reboot` en caliente lo arregla.
- **IME frío tras arranque en frío**: `input text` puede perder caracteres; un `adb reboot`
  en caliente lo arregla antes de lanzar la suite.
- **Retroceder en la raíz cierra la actividad**: relanzar con
  `adb shell am start -n com.frc.multimedia/.MainActivity`.
- **`uiautomator dump`**: el texto llega en UTF‑8 pero la consola lo muestra mal; busca sin
  tildes y confirma con captura.

## Catálogo de canciones

El himnario (`corario.docx`) se convierte **una vez, fuera de la app**:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File design\tools\docx-to-json.ps1
```

Genera `design/samples/corario.json` (con validaciones: 160 canciones, títulos únicos, sin
marcas residuales). Para publicarlo como catálogo de fábrica, cópialo sobre
`app/src/main/assets/songs/default.json` y recompila; `DefaultCatalogTest` valida el
resultado. **No añadas parsers de documentos a la app.** Reglas completas en
`.opencode/skills/adoro-catalogo/SKILL.md`.

## Convenciones de código

- Un solo punto de verdad: estado de proyección en `ProjectionState`; comandos en
  `Command.applyTo`; render en `ContentRenderer`. No dupliques esa lógica (ya hubo tres copias
  del manejo de comandos que divergían).
- La UI no usa `ConnectionManager` directamente: pasa por `AppViewModel`.
- Texto de la interfaz en **español**. Los tests de UI buscan texto con igualdad exacta
  (p. ej. «Ajustes»): al añadir etiquetas, no reutilices una exacta.
- **Sin red**: no añadas URLs externas, analíticas ni dependencias que abran conexiones.
  `INTERNET` existe solo por el socket localhost de la autoprueba.
- Errores tragados: registra con `Log.e`/`Log.w` y etiqueta `Adoro…` salvo fallbacks esperados.
- Etiquetas de log: `AdoroProjection`, `AdoroThumb`, `AdoroPptx`, `AdoroPdf`,
  `AdoroContent`, `AdoroLoop` y `SongCatalog`.

## Herramientas para agentes

`.opencode/skills/` (build, UI en emulador, hardware, catálogo, proyección, conexión,
registro de pruebas) y `.opencode/agents/` (revisor y QA) son compatibles con OpenCode y
describen el mismo flujo que este documento.
