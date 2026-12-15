package com.frc.multimedia.core

import kotlinx.serialization.json.Json

/**
 * Configuraciones de JSON de la app.
 *
 * - [storage] para los archivos internos (catálogo e índice): legible y con
 *   valores por defecto para que un archivo viejo siga abriendo.
 * - [wire] para el protocolo: compacto, pero tolerante a campos nuevos.
 */
object AdoroJson {
    val storage = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    val wire = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
}
