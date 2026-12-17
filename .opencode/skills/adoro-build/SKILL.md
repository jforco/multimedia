---
name: Adoro Build
description: Compila la app Android (debug, release firmada, tests unitarios e instrumentados) y verifica los resultados. Úsalo para cualquier build o tanda de pruebas del proyecto Adoro.
---

# Adoro · Build y tests

Proyecto Android (Kotlin + Compose, paquete `com.frc.multimedia`), en `E:\code\android\multimedia`.
Repositorio git (`main`) sin commits aún: los cambios no están commiteados. Visión general en `README.md` y
`docs/DESARROLLO.md`.

## Comandos

```powershell
Set-Location E:\code\android\multimedia

# Depuración
.\gradlew.bat :app:assembleDebug

# Entrega firmada (R8, keystore/adoro-release.jks)
.\gradlew.bat :app:assembleRelease
# → app/build/outputs/apk/release/app-release.apk (~2,6 MB)

# Lint: sin errores antes de dar una tanda por buena
.\gradlew.bat :app:lintDebug

# Unitarias
.\gradlew.bat :app:testDebugUnitTest

# Instrumentadas en el emulador
$env:ANDROID_SERIAL="emulator-5554"; .\gradlew.bat :app:connectedDebugAndroidTest
```

Resultados: `app/build/test-results/testDebugUnitTest/*.xml` y
`app/build/outputs/androidTest-results/connected/*.xml` (atributos `tests`, `failures`, `errors`).

## Reglas del proyecto

- **Emulador únicamente**: `Pixel_10_API_36`, `emulator-5554`, 1080×2424. **No usar el R36A**
  (pantalla más pequeña; los teléfonos reales son más grandes).
- `connectedDebugAndroidTest` **desinstala la app** al terminar: hay que reinstalar si se
  quiere seguir probando a mano.
- La actividad es `com.frc.multimedia/.MainActivity`.
- Firmado de release: `keystore/adoro-release.jks` + `keystore.properties` (no versionados;
  nunca copies sus credenciales a ningún documento). Sin ellos, el APK sale sin firmar.
- Con la caché de configuración de Gradle, repetir `connectedDebugAndroidTest` requiere `--rerun`.
- Al terminar una tanda, actualizar `PRUEBAS.md` (ver skill `adoro-pruebas-md`).
