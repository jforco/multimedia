# Guía de uso

Para quien maneja la proyección durante el culto. No hace falta internet.

## 1. Antes de empezar (una sola vez)

1. Instala Adoro en los dos teléfonos (el que proyecta y, si lo quieres, el mando).
2. Abre la app. Elige el rol:
   - **Presentador (proyector)**: el teléfono que va conectado al proyector.
   - **Remoto (control)**: el teléfono con el que controlas a distancia.
   El rol se puede cambiar en **Ajustes → Rol de este teléfono**.
3. Pasa la guía de bienvenida (se puede volver a verla en **Ajustes → Ver la guía de inicio**).
4. Concede el permiso de **Bluetooth** cuando lo pida (si lo negaste, la portada ofrece
   «Ir a ajustes»). En el **presentador**, Android 13 o superior pide además permitir las
   **notificaciones**, una sola vez: sirve para mostrar el aviso «Adoro está listo para
   proyectar» mientras la app protege la conexión en segundo plano. Si lo niegas, todo funciona igual.

## 2. Conectar el proyector

1. Conecta el cable USB‑C → HDMI al teléfono presentador y al proyector.
2. Pon el proyector en la entrada HDMI correcta.
3. En la portada de Adoro, el aviso de estado debe desaparecer. Si dice **«Sin proyector
   conectado»**, mira [Solución de problemas](#6-solución-de-problemas).

Las canciones salen siempre en formato 4:3 (con bandas si el proyector es 16:9). Los
archivos importados usan todo el ancho.

## 3. Proyectar

**Portada** (teléfono presentador): dos pestañas.

- **Canciones**: busca por número, título o letra (sin importar los acentos). Pulsa una
  canción para proyectarla. Con el botón **+** («Nueva canción») creas una; «Editar»
  corrige una existente.
- **Contenido**: tus archivos PPTX, PDF, JPG y PNG. **Importar** los copia al teléfono
  (no hace falta que el original siga ahí). Importar el mismo archivo dos veces no lo duplica.

**Pantalla de control** (al proyectar algo):

| Botón | Qué hace |
|---|---|
| **Siguiente / Anterior** | Cambia de diapositiva o estrofa |
| **Coro** | Salta al coro de la canción |
| **Portada** | Vuelve a la primera diapositiva |
| **Fondo** | Elige el color de fondo de las canciones |
| **Pantalla negra / Quitar negro** | Oculta lo proyectado sin cerrar nada |
| **Reposo** | Deja de proyectar y muestra la pantalla de reposo |
| **Ir a la diapositiva** | Salta a una diapositiva concreta |

**Teclas de volumen**: con la opción activa (por defecto), *subir volumen = siguiente* y
*bajar volumen = anterior* mientras hay algo proyectado. Se desactiva en
**Ajustes → Control**.

Retroceder en la portada mientras hay algo proyectado pide confirmación antes de cerrar la
app: un toque accidental no corta la proyección.

La pantalla del teléfono **no se apaga** mientras hay algo proyectado.

## 4. Usar el teléfono remoto

### Emparejar y conectar (la primera vez)

1. En el **presentador**: *Ajustes de Bluetooth → Vincular dispositivo nuevo*.
2. En el **remoto**: abre Adoro. En la pantalla de conexión, **Buscar dispositivos** y pulsa
   **Emparejar** junto al presentador (o hazlo desde los ajustes de Bluetooth del sistema).
3. Vuelve a Adoro en los dos teléfonos y pulsa **Conectar** en el remoto.

El primer remoto que se conecta queda **vinculado** al presentador: después, ese presentador
solo acepta a ese teléfono. Si cambias de remoto, en el presentador ve a **Ajustes → Remoto
vinculado → Olvidar remoto** y conecta el nuevo.

Las siguientes veces basta con abrir Adoro en el presentador y, en el remoto, pulsar
**Conectar** junto al presentador ya emparejado (el presentador espera la conexión; quien
la inicia es el remoto). Con **Reconexión automática** (Ajustes → Control) el remoto vuelve
a conectar solo si se corta el enlace (por ejemplo, al salir del alcance).

### Qué puede hacer el remoto

- Ver una **miniatura** de la diapositiva actual y los mismos botones de control que arriba.
- Elegir una canción (icono «Elegir canción») o un archivo («Elegir contenido») y mover las
  diapositivas. El remoto usa **su propio catálogo**: si la canción no existe en el
  presentador, este avisa («Esta canción no está en el presentador»). Mantén el mismo catálogo
  en los dos teléfonos (Exportar/Importar catálogo).
- **Subir archivo y enviar**: elige un PPTX/PDF/imagen del remoto y lo manda al presentador,
  que lo proyecta al terminar. Si el presentador ya tiene ese archivo, no se transfiere nada.
- El remoto **nunca** recibe archivos completos, solo miniaturas.

## 5. Ajustes útiles

| Sección | Opciones |
|---|---|
| **Control** | Teclas de volumen, reconexión automática |
| **Remoto vinculado** (solo presentador) | Qué teléfono puede controlarlo y **Olvidar remoto** |
| **Proyector** | Formato detectado (4:3 o 16:9) y **Pantalla en reposo**: *Logo*, *Negra* o *Cerrar* |
| **Tamaño de letra** | Normal, Grande, Extra grande (solo canciones) |
| **Catálogo de canciones** | **Exportar catálogo** (JSON para otro teléfono) e **Importar catálogo** (actualiza por id y añade, no borra) |
| **Diagnóstico** | Probar conexión local, Simular control remoto, Comprobar salida de vídeo |

**Pantalla en reposo**: *Logo* muestra el logo de la iglesia (puedes elegir una imagen con
«Elegir imagen del logo» y quitarla con «Quitar la imagen»), *Negra* deja el proyector con
señal pero en negro, *Cerrar* corta la señal (el proyector mostrará su aviso de «sin señal»).

**Copia de seguridad**: exporta el catálogo antes de desinstalar la app o cambiar de teléfono.
Las canciones que creas o editas viven solo en este teléfono.

**Si el catálogo no se puede leer**: en la lista de canciones aparece «No se pudo leer el
catálogo guardado.» con dos botones. **Restaurar copia** recupera el estado anterior al último
guardado (solo aparece si hay copia). **Empezar de cero** vuelve a las canciones de fábrica y
pierde tus canciones propias, tras pedir confirmación; el archivo dañado se conserva aparte.

**Importar un catálogo** rechaza el archivo entero si es demasiado grande (más de 5 MB), tiene
más de 5000 canciones, repite identificadores o trae una canción sin título.

**Archivos**: no se admiten archivos de más de 150 MB ni quedarse con menos de 100 MB libres;
el teléfono te dice el motivo.

## 6. Solución de problemas

| Síntoma | Qué mirar |
|---|---|
| «Sin proyector conectado» | Ajustes → Diagnóstico → **Comprobar salida de vídeo**. Si dice que el teléfono *no ve ninguna pantalla externa*, el problema es el **cable/adaptador** (necesita DP Alt Mode) o el teléfono no tiene salida de vídeo |
| El teléfono «sí envía imagen» pero el proyector no muestra nada | Entrada HDMI del proyector; que el cable esté bien insertado; prueba otro cable |
| «Salida de vídeo ocupada» | El sistema tiene la salida usada (espejo de pantalla, Samsung DeX…). Ciérralo |
| «Proyector desconectado» (con algo proyectado) | Se soltó el cable o el adaptador; vuelve a conectarlo y comprueba que el aviso desaparece |
| El remoto no encuentra al presentador | Bluetooth activo en ambos, permiso concedido, teléfonos emparejados, Adoro abierto en el presentador |
| El remoto conecta y se corta enseguida | El presentador está vinculado a otro teléfono: en el presentador, Ajustes → **Olvidar remoto** (la portada avisa «Se rechazó la conexión de…») |
| El remoto se desconecta | Acércate; con la reconexión automática vuelve solo («Reconectando… (intento N)») |
| El PPTX se ve distinto al original | La app usa su propio renderizador de PPTX; no soporta todo. Una alternativa es exportarlo a PDF e importar el PDF |
| Quiero comprobar que todo funciona sin segundo teléfono | Ajustes → Diagnóstico → **Probar conexión local** (11 pasos) y **Simular control remoto** |

Más sobre hardware y qué se ha probado en [HARDWARE.md](HARDWARE.md).
