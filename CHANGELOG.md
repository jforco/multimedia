# Historial de cambios

Formato: lo más reciente arriba. La verificación detallada de cada tanda (con conteos y
sumas SHA‑256) está en [PRUEBAS.md](PRUEBAS.md). `versionName` actual: **1.0**
(`versionCode` 1); no se ha cambiado desde la primera entrega. Este historial se ha
reconstruido a partir de `PRUEBAS.md`: las tandas anteriores al 11/11/2026 y las fases
«3.x» no tienen fecha propia y no aparecen aquí. Desde ahora, añade una entrada por cada
cambio visible.

## Sin publicar (16/12/2026)

### Añadido

- Catálogo de canciones ilegible: copia automática del estado anterior y, en la portada,
  «Restaurar copia» o «Empezar de cero» (el archivo dañado se conserva aparte).
- Importar un catálogo ahora se valida entero (máx. 5 MB, 5000 canciones, ids únicos); si algo
  falla, no se importa nada.

### Cambiado

- **Remoto vinculado**: el primer teléfono que se conecta queda vinculado al presentador y los
  demás se rechazan (con aviso en la portada). Ajustes → **Olvidar remoto** lo desvincula. Si
  usas dos remotos con el mismo presentador, pulsa **Olvidar remoto** al cambiar de uno a otro.
- Los decimales de la interfaz (tamaños, relación de aspecto, autoprueba) llevan siempre coma,
  con cualquier idioma del teléfono.
- El presentador usa un servicio en primer plano («Adoro está listo para proyectar») para que
  Android no mate la app en segundo plano. En Android 13+ la app pide una vez el permiso de
  notificaciones para mostrarla; si se niega, el servicio funciona igual.
- Tamaño máximo de trama del protocolo: 1 MiB (antes 16 MiB).
- Código interno: la transferencia de archivos pasa a `FileTransfer` y los diálogos de control
  a `ControlDialogs.kt`, sin cambios visibles.

### Pruebas

- 97 unitarias + 66 instrumentadas en verde.

### Limpieza

- Quitadas del repositorio las 45 capturas y el vídeo `design/test_*` (6,6 → 1,5 MB); siguen en
  el historial de git y la carpeta queda ignorada.
- Fuera Coil (arrastraba OkHttp): las imágenes locales las carga `LocalImages`. Reglas de R8
  mínimas. APK de entrega de 2,85 a 2,63 MB. La autoprueba tiene 11 pasos (la guía decía 12).

- APK de entrega de 4,2 MB a 2,6 MB: iconos del lanzador a 512 px, y fuera dependencias
  y recursos sin uso (`navigation-compose`, `ui-tooling-preview`, textos y colores sueltos).

## Sin publicar (15/12/2026)

### Añadido

- El catálogo de fábrica lleva `factoryRevision`: al actualizar la app, las canciones de
  fábrica nuevas o corregidas llegan a las instalaciones existentes sin tocar las que el
  usuario editó o creó (`FactoryMerge`).
- Límites de archivo: máximo 150 MB y 100 MB de espacio libre reservados, al importar y al
  recibir por Bluetooth. El presentador rechaza la oferta antes de recibir datos y el remoto
  muestra el motivo.
- Repositorio git inicializado (`.gitignore` completado; sin commits).

### Cambiado

- Caché de páginas PDF: 64 MB, lado largo 1920 px y precarga de las páginas vecinas (antes
  cabía una sola página de 24 MB y se volvía a dibujar al avanzar). Se libera al borrar el archivo.

### Pruebas

- 83 unitarias + 44 instrumentadas en verde (nuevas: `FactoryMergeTest`, `ContentLimitsTest` y una instrumentada de fusión del catálogo).

## 24/11/2026

### Cambiado

- Navegación del presentador persistente al rotar o si el sistema mata el proceso.
- El ciclo de vida del presentador (permiso de Bluetooth, servidor RFCOMM) pasa a
  `MainActivity`; al dejar de ser presentador se cierra el servidor.
- Un solo comando (`Command` + `Command.applyTo`) y un solo renderizador
  (`ContentRenderer`) para presentador, remoto y simulación.
- Ajustes dividido en secciones; fachada de conexión `vm.connection`.
- Utilidades compartidas: `ContentType`, `Hashing`, `AdoroJson`, `Format`.

### Pruebas

- 71 unitarias y 43 instrumentadas en verde.

## 23/11/2026

### Añadido

- Avisos en Home: «Sin proyector conectado», «Proyector desconectado», «Salida de vídeo
  ocupada» y permiso de Bluetooth denegado.
- Máquina de estados para tener un solo render PPTX activo en el presentador.

## 22/11/2026

### Corregido

- Catálogo de fábrica: 38 canciones tenían el coro como cadena en vez de lista
  (el error estaba en `docx-to-json.ps1`).
- Fallo al reconectar la pantalla externa (ciclo de vida de la `Presentation`).
- Carrera en la reconexión automática («Reconexión en espera…»).

## 14/11/2026

### Añadido

- Diagnóstico de la salida de vídeo contra un proyector Epson con el Galaxy S20 FE.

## 13/11/2026

### Añadido

- **Ajustes → Diagnóstico → Comprobar salida de vídeo**, aviso de adaptador DP Alt Mode,
  detección de pantalla secundaria como respaldo y aviso de salida ocupada.

## 12/11/2026 — 1.0

### Añadido

- Primera entrega firmada (`app-release.apk` 1.0 base, verificada con `apksigner`).
- Paquete `com.frc.multimedia` (sustituye al anterior `com.iglesia.adoro`; para trasladar
  el catálogo: **Exportar catálogo** en la instalación anterior e **Importar catálogo** en la
  nueva).
