---
name: Adoro Pruebas MD
description: Registra una tanda de verificación en PRUEBAS.md con el formato del proyecto. Úsalo después de cada tanda de pruebas o cambio verificado.
---

# Adoro · Registro en PRUEBAS.md

`PRUEBAS.md` es el documento vivo de verificación. Las tandas nuevas van **arriba**,
con fecha y título en español:

```markdown
## <Tema> · dd/mm/aaaa

- <qué se verificó y cómo>
- <resultado: conteos, rutas de informes/capturas>
```

## Convenciones

- Tablas con columnas «Comprobación | Resultado» o «# | Mejora | Cómo se ha comprobado».
- Incluir siempre: build de depuración y de entrega, **unitarias + instrumentadas** con
  sus conteos, y el protocolo de bucle local (11 pasos).
- Lo que **falta por hardware real** va en la sección «5. Pendiente».
- Capturas y logs en `C:\Users\Jona\AppData\Local\Temp\opencode\`; los informes XML en
  `app/build/test-results/` y `app/build/outputs/androidTest-results/`.
- Si se tocan las 3 canciones de prueba o el catálogo, indicar el impacto en los tests.

## Ejemplo corto

```markdown
## Salida por USB‑C · 13/11/2026

- Diagnóstico nuevo en Ajustes → Diagnóstico: «Comprobar salida de vídeo».
- Verificado con pantalla externa virtual 1920×1080: «Proyector detectado · 16:9» y el
  logo de Adoro pintado en la `Presentation`.
- Recuento de unitarias e instrumentadas en verde (y actualiza la cabecera de `PRUEBAS.md`, única fuente de los totales); builds correctas.
```
