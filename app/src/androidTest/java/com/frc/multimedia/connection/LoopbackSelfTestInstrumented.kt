package com.frc.multimedia.connection

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.frc.multimedia.data.catalog.SongRepository
import com.frc.multimedia.data.content.ContentRepository
import com.frc.multimedia.data.thumbnail.ThumbnailStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Prueba de integración del protocolo presentador ↔ remoto.
 *
 * Ejecuta la misma comprobación que hay en Ajustes → Diagnóstico, pero como
 * test automático: si algún paso falla, la compilación de pruebas lo detecta.
 */
@RunWith(AndroidJUnit4::class)
class LoopbackSelfTestInstrumented {

    @Test
    fun elProtocoloCompletoFunciona() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val songs = SongRepository(context)
        val content = ContentRepository(context)
        val test = LoopbackSelfTest(context, songs, content)
        val steps = test.run()
        val fallidos = steps.filterNot { it.ok }
        assertTrue(
            "Fallaron: " + fallidos.joinToString(" | ") { "${it.name}: ${it.detail}" },
            fallidos.isEmpty()
        )
    }
}
