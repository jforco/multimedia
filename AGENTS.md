# AGENTS.md — Adoro

App Android (Kotlin + Compose) para proyectar canciones/archivos a un proyector con un
teléfono (presentador) y controlarlo con otro (remoto). Paquete `com.frc.multimedia`,
un solo módulo `:app`, `minSdk 26`, `compileSdk/targetSdk 37`, JDK 17, Kotlin 2.4.21,
AGP 9.5.0, Compose BOM 2026.09.00. Es un repositorio git (`main`, sin remoto): no commitees ni hagas push salvo que el usuario lo pida.

## Comandos

Todos los comandos se ejecutan desde la raíz del proyecto (`E:\code\android\multimedia`).

```powershell
Set-Location E:\code\android\multimedia
.\gradlew.bat :app:assembleDebug          # depuración
.\gradlew.bat :app:assembleRelease        # entrega firmada (~2,6 MB, R8)
.\gradlew.bat :app:lintDebug              # lint: debe terminar sin errores (los avisos son tolerables)
.\gradlew.bat :app:testDebugUnitTest      # unitarias
$env:ANDROID_SERIAL="emulator-5554"; .\gradlew.bat :app:connectedDebugAndroidTest   # instrumentadas
```

- Un solo test: `:app:testDebugUnitTest --tests "com.frc.multimedia.connection.FramesTest"`.
- Un solo instrumentado: `-Pandroid.testInstrumentationRunnerArguments.class=com.frc.multimedia.ui.PresentationUiTest#nombreDelMetodo`.
- Informes: `app/build/test-results/testDebugUnitTest/*.xml` y
  `app/build/outputs/androidTest-results/connected/*.xml` (atributos `tests`/`failures`/`errors`).
- `connectedDebugAndroidTest` **desinstala la app** al terminar. Con configuration cache,
  si no se reejecuta, usa `--rerun`.
- Firma: `keystore.properties` + `keystore/` (ambos en `.gitignore`, no versionados). Sin
  ellos, `assembleRelease` genera el APK **sin firmar**.

## Emulador y hardware

- Emulador: `Pixel_10_API_36` (normalmente `emulator-5554`, Android 16, 1080×2424). Es la
  referencia de pruebas. **No usar el R36A** (pantalla más pequeña; los teléfonos reales son más grandes).
- Lanzarlo **con ventana visible** y **con render por software**:
  `Start-Process emulator.exe -ArgumentList "-avd","Pixel_10_API_36","-port","5554","-no-snapshot-save","-gpu","swiftshader_indirect" -WindowStyle Normal`.
  Oculto, la pantalla se ve negra y no sirve para revisar la UI.
- **El emulador moría solo** (`device 'emulator-5554' not found` a mitad de Gradle) con la GPU
  real (`hw.gpu.mode=host`): un reinicio del driver de vídeo (`LiveKernelEvent 0x141` en el
  visor de eventos) mata el proceso `qemu`. Con `-gpu swiftshader_indirect` no depende del driver.
  Editar `hw.gpu.mode` en `config.ini` **no basta** (el emulador lo ignoró): usa el flag.
  Comprueba `dumpsys SurfaceFlinger | grep GLES` (debe decir SwiftShader).
- Un «BUILD SUCCESSFUL» de `connectedDebugAndroidTest` no prueba nada: mira `tests=` en el XML
  (con la firma incompatible o sin dispositivo puede ejecutar 0 pruebas).
- Si tarda varios minutos en arrancar y System UI entra en ANR, la instantánea `default_boot` está
  corrupta: borrar `%ANDROID_AVD_HOME%\Pixel_10_API_36.avd\snapshots\default_boot`, poner
  `fastboot.forceColdBoot=yes` en `config.ini` y arrancar con `-no-snapshot-load`.
- Teléfono real (S20 FE, Android 13): `adb connect <ip>:<puerto>` desde Depuración inalámbrica;
  el puerto cambia al reactivarla. Diagnóstico de proyector en Ajustes → Diagnóstico →
  «Comprobar salida de vídeo» (y logcat con la etiqueta `AdoroProjection`).

## Trampas verificadas

- Los `.ps1` se ejecutan con `powershell -NoProfile -ExecutionPolicy Bypass -File …` y deben
  **evitar acentos** (PowerShell 5.1 lee el archivo sin BOM como ANSI y los corrompe).
- `@($lista)` sobre un `List[object]` puede lanzar `ArgumentException` en este entorno:
  usar `$lista.ToArray()`.
- Tras `pm clear` o una instalación nueva, el emulador puede tardar más de 10 s en verificar
  clases y Android mata la app por ANR de arranque. Antes de una prueba manual:
  `adb shell cmd package compile -m speed -f com.frc.multimedia`.
- `uiautomator dump` → `cat /sdcard/ui.xml`; el texto llega en UTF-8 pero la consola lo muestra
  mal: buscar por texto **sin tildes** y confirmar con captura. Comprobar `IndexOf(...) -ge 0`
  antes de `Substring`.
- Retroceder en la raíz **cierra la actividad**: relanzar con
  `am start -n com.frc.multimedia/.MainActivity`.
- Simular proyector en el emulador: `adb shell settings put global overlay_display_devices 1920x1080/308`
  (quitar con `settings delete global overlay_display_devices`).
- **No redirigir binarios con `>` en PowerShell 5.1**: escribe UTF-16 y corrompe el archivo (un
  `screencap -p > x.png` queda ilegible y `System.Drawing` falla con «Memoria insuficiente»).
  Capturar con `adb shell screencap -p /sdcard/x.png` + `adb pull`, o
  `[IO.File]::WriteAllBytes(...)` con los bytes crudos.
- Si `INSTALL_FAILED_UPDATE_INCOMPATIBLE` y además `pm list packages` no muestra el paquete y
  `pm uninstall` falla con `DELETE_FAILED_INTERNAL_ERROR`, el gestor de paquetes del emulador
  tiene una entrada inconsistente: un `adb reboot` en caliente lo limpia y la instalación vuelve
  a funcionar.
- Si `input text` no escribe (o solo escribe parte: «re» en vez de «renuevame») con el EditText
  enfocado y el IME visible, el IME del emulador está frío/corrupto tras un arranque en frío.
  `adb shell am force-stop com.google.android.inputmethod.latin` sirve para una prueba manual,
  pero para la suite hace falta un reinicio en caliente (`adb reboot`) y volver a lanzar.

## Arquitectura (lo no evidente)

- **Sin Hilt/Room**: DI manual en `AdoroApp`/`AppContainer`; persistencia con DataStore
  (ajustes) y JSON (`SongCatalog`, `ContentRepository`) + `kotlinx.serialization`.
- Paquetes: `connection` (RFCOMM + `Link`/`BluetoothLink` + `LoopbackSelfTest` de 11
  pasos, que lleva su propio `TcpLink` privado), `core/model`, `content/{pdf,pptx,song,image}`, `data/{projection,catalog,settings,
  thumbnail,content}`, `projection` (`Presentation`/`ProjectionManager`, modos de reposo
  `LOGO/BLACK/OFF`), `ui/{screens,components}`, `util`.
- `MainActivity` elige rol (`NONE`/`PRESENTER`/`REMOTE`) → `OnboardingScreen` →
  `PresenterNav`/`RemoteNav`.
- El renderizador PPTX es JavaScript en `assets/pptx` servido con `WebViewAssetLoader`;
  `usesCleartextTraffic="false"` y todo lo externo responde 403.
- El catálogo de fábrica es `assets/songs/default.json` (160 canciones). El parsing del
  himnario es **externo y una sola vez**: `design/tools/docx-to-json.ps1`. **No añadir
  parsers al código de la app.**

## Restricciones del producto

- Sin red en runtime: Bluetooth solo para el control remoto. Contenido: PPTX/PDF/JPG/PNG;
  sin Word. El permiso `INTERNET` del manifiesto **es intencionado**: lo necesita únicamente
  el socket localhost de `LoopbackSelfTest`. No lo quites (rompe la autoprueba) ni lo uses
  para nada más (no URLs externas, analíticas ni dependencias que abran conexiones).
- Proyección sin permisos: la app muestra una `Presentation` en la pantalla secundaria que
  Android expone; no puede forzar la salida de vídeo (necesita USB‑C con DP Alt Mode).
- Canciones siempre en 4:3 (letterbox); el contenido importado usa todo el ancho del proyector.
- Roles: un presentador y un remoto; el presentador funciona en solitario.
- La UI está en español.

## Dónde está la verdad

- `README.md` (visión general), `docs/ARQUITECTURA.md`, `docs/PROTOCOLO.md`,
  `docs/GUIA-USO.md`, `docs/HARDWARE.md`, `docs/DESARROLLO.md` y `CHANGELOG.md`.
- `PRUEBAS.md`: registro de tandas (arriba la más reciente) y §5 con lo pendiente de hardware real.
- `.opencode/skills/*` (build, UI test, hardware, catálogo, proyección, conexión, pruebas) y
  `.opencode/agents/*` (revisor y QA).
- `design/tools/` con los scripts de conversión y `design/logo.png` y `design/samples/`. Las capturas y vídeos de pruebas manuales (`design/test_*`) no se versionan (están en `.gitignore`).
- `_snapshots/`: copias zip de seguridad (no es un repo git); no las edites.

## Mantener la documentación

- Cambiaste el protocolo (tramas, mensajes, comandos) → actualiza `docs/PROTOCOLO.md`.
- Cambiaste capas, estado, almacenamiento o permisos → `docs/ARQUITECTURA.md`.
- Cambió un texto o flujo visible de la interfaz → `docs/GUIA-USO.md` (y los tests que
  buscan ese texto con igualdad exacta).
- Verificaste algo → una tanda nueva **arriba** en `PRUEBAS.md` (skill `adoro-pruebas-md`);
  si cambió el número de tests, corrígelo también aquí y en `docs/DESARROLLO.md`.
- Cambio visible → entrada en `CHANGELOG.md`.
- No dupliques aquí lo que ya está en `docs/`: enlaza.
- Escribe los `.md` con la herramienta de edición de archivos, **no** con
  `Set-Content`/`>` de PowerShell 5.1 (BOM y acentos corruptos).
- `keystore.properties` y `keystore/` contienen secretos: nunca los copies a un documento.
