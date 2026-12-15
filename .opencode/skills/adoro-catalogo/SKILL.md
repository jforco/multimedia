---
name: Adoro Catálogo
description: Convierte el himnario (docx) al JSON del catálogo de canciones, actualiza el default de fábrica y verifica importación/exportación. Úsalo para mantener las 160 canciones.
---

# Adoro · Catálogo de canciones

Formato que lee la app (`SongCatalog`, kotlinx.serialization, `ignoreUnknownKeys`):

```json
{ "version": 1, "songs": [ { "id": "default-001", "number": "001", "title": "…",
  "stanzas": [ ["línea", "…"] ], "chorus": ["…"] o null, "isUserCreated": false } ] }
```

## Regla de oro

- **El parsing se hace una sola vez, fuera de la app.** El catálogo de fábrica es
  `app/src/main/assets/songs/default.json` (actualmente las 160 canciones del corario).
- **No añadir parsers al código de la app.** El import de Ajustes lee el mismo JSON.
- `isUserCreated: false` en el catálogo de fábrica; `true` solo en canciones creadas por el usuario.

## Conversor (una vez)

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File "E:\code\android\multimedia\design\tools\docx-to-json.ps1"
```

El script resuelve `corario.docx` (raíz) y `design/samples/corario.json` relativos a su propia
carpeta (`$PSScriptRoot`), así que sirve desde cualquier directorio. Mantenlo **sin acentos**
(PowerShell 5.1 lee los `.ps1` sin BOM como ANSI). `design/tools/check_songs.ps1` es un
volcado auxiliar de canciones concretas del docx.

Reglas del script: cada `Título 1` inicia canción (el TOC de Word, estilo `TDC1`, se ignora);
los párrafos vacíos separan estrofas; las líneas marcadas con `//` (o más) pertenecen al
coro —el coro es el **primer bloque de líneas marcadas consecutivas**—; se quitan `/`,
`///`, `/` simples y `Bis.`; los títulos pasan a caso normal; `id`/`number` = orden
`default-001…160`. Salida: `design/samples/corario.json` + validaciones (160, títulos
únicos, sin marcas residuales, número de líneas conservado).

Para publicarlo como fábrica: copiar `design/samples/corario.json` sobre
`app/src/main/assets/songs/default.json` y reconstruir. `DefaultCatalogTest` (unitaria)
comprueba que el JSON de fábrica decodifica y tiene 160 canciones: si el número cambia,
actualiza ese test, este skill, el README y `docs/`. Cuidado: en el script, una expresión
`if` de PowerShell desenvuelve los arrays de un solo elemento (así llegaron 38 coros como
cadena en vez de lista); usa `,@(...)` o comprueba el tipo.

## Import / export en la app

- Ajustes → **Importar catálogo**: actualiza por `id` y añade las nuevas (no borra).
- Ajustes → **Exportar catálogo**: JSON con todo el catálogo.

## Verificación

Fresh install (o import con el mismo JSON) → lista con 160, búsqueda con acentos
(«únic»), abrir una canción con coro y otra sin coro, y que reimportar no duplique.
