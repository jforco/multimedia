---
name: Adoro Hardware
description: Conecta el Samsung S20 FE por adb inalámbrico, instala la APK y diagnostica la salida de proyector (USB-C/HDMI). Úsalo para las pruebas con hardware real.
---

# Adoro · Hardware real (Samsung S20 FE)

El S20 FE (`SM-G780G`, Android 13) es el teléfono de pruebas real. Nunca usar el R36A.

## Conexión inalámbrica

```powershell
$adb = "E:\Android\Sdk\platform-tools\adb.exe"   # sdk.dir de local.properties + platform-tools
& $adb connect 192.168.10.10:40165   # ejemplo: IP y puerto cambian al reactivar la depuración
& $adb devices -l
```

- El puerto lo muestra **Ajustes → Opciones de desarrollador → Depuración inalámbrica**
  (IP y puerto). Si no responde, hay que apagar/encender esa opción en el teléfono.
- Si la IP o el puerto cambian, pide el nuevo dato al usuario antes de insistir.

## Instalación

```powershell
& $adb -s 192.168.10.10:40165 install -r "E:\code\android\multimedia\app\build\outputs\apk\release\app-release.apk"
```

## Diagnóstico del proyector

1. **Ajustes → Proyector**: tarjeta con «Proyector detectado · 16:9» o «No se detecta proyector».
2. **Ajustes → Diagnóstico → Comprobar salida de vídeo**: dice si el teléfono **sí** envía
   imagen por USB‑C o no, con la lista de pantallas que ve Android.
3. Logcat: `& $adb -s <dev> logcat -d | Select-String "AdoroProjection"`.

Interpretación: si no ve ninguna pantalla externa → el problema es el **adaptador**
(ha de ser DP Alt Mode; los que solo funcionan con portátiles no valen) o el modelo.
Si sí envía y el proyector no muestra → revisar la **entrada HDMI** y el aviso de
«el sistema tiene ocupada esa salida» (espejo de pantalla).

## Pendiente de hardware real

Emparejamiento Bluetooth entre dos teléfonos, proyector 4:3 real y DP Alt Mode real
(documentado en `PRUEBAS.md` §5). Estado de las pruebas con hardware, adaptadores y
diagnóstico completo en `docs/HARDWARE.md`.
