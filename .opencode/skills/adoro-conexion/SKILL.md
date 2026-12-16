---
name: Adoro Conexión
description: Protocolo Bluetooth presentador-remoto (tramas, comandos, transferencia de archivos, reconexión) y su autoprueba de bucle local. Úsalo al tocar ConnectionManager, Protocol, Messages, Command o la pantalla de conexión.
---

# Adoro · Conexión Bluetooth

Documento de referencia: `docs/PROTOCOLO.md` (léelo antes de cambiar nada). Código en
`app/src/main/java/com/frc/multimedia/connection/` y `core/model/Command.kt`.

## Reglas

- El **presentador** es servidor RFCOMM (`listenUsingRfcommWithServiceRecord("Adoro", …)`) y
  fuente de verdad; el **remoto** es cliente y recibe `STATE`. El remoto nunca decide estado.
- Trama: 4 bytes de longitud (big-endian) + 1 de tipo + payload JSON (salvo `FILE_CHUNK`).
  Límite de 1 MiB por trama (`Protocol.MAX_FRAME`). Archivos: máx. 150 MB y 100 MB de espacio libre reservados (`ContentLimits`). No cambies los números de tipo ni los `wireName`.
- Un comando nuevo se define **una sola vez** en `Command` (`wireName`, `wireArg`, `fromWire`)
  y se aplica en **un solo sitio**, `Command.applyTo`. `AppViewModel.dispatch` es la entrada
  desde la UI. No vuelvas a crear copias de la lógica en `ConnectionManager` o `ControlScreen`.
- Campos nuevos de un mensaje: opcionales y con valor por defecto (el JSON usa
  `ignoreUnknownKeys`). Cambiar una trama o un mensaje existente exige subir
  `Protocol.VERSION` (un `HELLO` de otra versión se rechaza).
- La UI no usa `ConnectionManager` directamente: `AppViewModel`/`ConnectionUi`.
- El remoto nunca recibe archivos completos: solo miniaturas JPEG de 480 px.
- No añadas tráfico de red real. El permiso `INTERNET` existe solo por el `TcpLink` localhost
  de `LoopbackSelfTest`.

## Añadir un mensaje o comando

1. Constante en `Protocol` (mensaje) o caso en `Command` (comando).
2. Clase `@Serializable` en `Messages.kt` si lleva datos.
3. Manejo en `ConnectionManager.handleMessage` (comprobando el rol y el estado `CONNECTED`).
4. Tests unitarios: `CommandTest`, `MessagesTest`, `FramesTest` (según el caso).
5. Si cambia el flujo extremo a extremo: `LoopbackSelfTest` y, en el emulador,
   **Ajustes → Diagnóstico → Probar conexión local** (todos los pasos en verde).
6. Actualiza `docs/PROTOCOLO.md`.

## Verificar sin dos teléfonos

- **Probar conexión local** (Ajustes → Diagnóstico): `LoopbackSelfTest`, presentador y remoto
  en el mismo teléfono sobre un `TcpLink` en localhost.
- **Simular control remoto**: abre la interfaz del remoto sobre el mismo teléfono.
- Instrumentadas: `connection/LoopbackSelfTestInstrumented` y `ConnectionReadinessTest`;
  unitarias: `FramesTest`, `MessagesTest`, `CommandTest`.

## Lo que no se puede probar aquí

Emparejamiento real, alcance y reconexión del enlace RFCOMM entre dos teléfonos físicos
(`PRUEBAS.md` §5). Márcalo como pendiente, no como verificado.

## Tiempos útiles

Apretón de manos 8 s · PING cada 5 s · `FILE_READY` 2,5 s · acuse de ventana 20 s (3
reintentos) · reconexión `min(1 s·2ⁿ, 15 s)`.
