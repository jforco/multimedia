package com.frc.multimedia.ui

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.graphics.Rect
import android.graphics.Point
import android.graphics.SurfaceTexture
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.KeyEvent
import android.view.Display
import android.view.Surface
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.frc.multimedia.AdoroApp
import com.frc.multimedia.MainActivity
import com.frc.multimedia.core.model.AppSettings
import com.frc.multimedia.core.model.ProjectionContent
import com.frc.multimedia.core.model.ProjectorInfo
import com.frc.multimedia.core.model.Role
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PresentationUiTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = ApplicationProvider.getApplicationContext<AdoroApp>()
    private val container = app.container
    private lateinit var initialSettings: AppSettings

    @Before
    fun prepare() {
        initialSettings = runBlocking { container.settingsRepository.settings.first() }
        container.connectionManager.bluetoothEnabled = false
        val automation = instrumentation.uiAutomation
        automation.serviceInfo = automation.serviceInfo.apply {
            flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            automation.grantRuntimePermission(app.packageName, Manifest.permission.BLUETOOTH_CONNECT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Sin esto, el diálogo de notificaciones del presentador tapa la interfaz.
            automation.grantRuntimePermission(app.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        runBlocking { container.settingsRepository.setOnboarded(true) }
    }

    @After
    fun restore() {
        container.connectionManager.stop()
        container.connectionManager.bluetoothEnabled = true
        container.projectionState.close()
        container.projectorState.update(ProjectorInfo())
        runBlocking {
            container.settingsRepository.setRole(initialSettings.role)
            container.settingsRepository.setOnboarded(initialSettings.onboarded)
        }
    }

    @Test
    fun perderYRecuperarProyectorActualizaElAvisoSinCerrarLaDiapositiva() = withRole(Role.PRESENTER) {
        click("Te Alabare")
        awaitNode("Proyector desconectado")
        val manager = checkNotNull(app.getSystemService(DisplayManager::class.java))
        val texture = SurfaceTexture(false).apply { setDefaultBufferSize(800, 600) }
        val surface = Surface(texture)
        try {
            val display = manager.createVirtualDisplay(
                "Proyector de prueba", 800, 600, 160, surface,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION or
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC or DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY
            ) ?: throw AssertionError("No se pudo abrir la pantalla externa de prueba")
            try {
                await("proyector conectado sin aviso de desconexión") {
                    findNode("Control de proyección")?.takeIf {
                        container.projectorState.info.value.connected && findNode("Proyector desconectado") == null
                    }
                }
            } finally {
                display.release()
            }
        } finally {
            surface.release()
            texture.release()
        }
        await("que Android informe la retirada del proyector") {
            Unit.takeUnless { container.projectorState.info.value.connected }
        }
        awaitNode("Proyector desconectado")
        awaitNode("Diapositiva 1 de 5")
    }

    @Test
    fun cancelarSalidaConservaLaProyeccionYConfirmarLaCierra() = withRole(Role.PRESENTER) {
        click("Te Alabare")
        click("Volver")
        awaitNode("Te Alabare")
        back()
        awaitNode("Salir de la app")
        awaitNode("Al salir se cerrará la proyección actual. ¿Salir de todos modos?")
        click("Cancelar")
        awaitNode("Te Alabare")
        assertNotNull(container.projectionState.content.value)
        back()
        click("Salir")
        await("la proyección debe quedar en reposo") { Unit.takeIf { container.projectionState.content.value == null } }
    }

    @Test
    fun simulacionDesdePresentadorNoCambiaElRolAlReabrir() {
        withRole(Role.PRESENTER) {
            openSimulation()
            assertEquals(Role.PRESENTER, runBlocking { container.settingsRepository.settings.first().role })
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            awaitNode("Te Alabare")
            assertNull(findNode("Simulación local"))
        }
    }

    @Test
    fun salirDeUnaSimulacionDesdeRemotoVuelveAConectar() = withRole(Role.REMOTE) {
        awaitNode("Conectar al presentador")
        openSimulation()
        back()
        awaitNode("Conectar al presentador")
        assertEquals(Role.REMOTE, runBlocking { container.settingsRepository.settings.first().role })
    }

    @Test
    fun buscadorDeCancionesEncuentraRenuevameSinTilde() = withRole(Role.PRESENTER) {
        awaitNode("Te Alabare")
        search("renuevame")
        awaitNode("Renuévame Señor Jesús")
        assertNull(findNode("Te Alabare"))
    }

    @Test
    fun selectorRemotoEncuentraCancionesSinTildeYPermiteAbrirlas() = withRole(Role.PRESENTER) {
        openSimulation()
        click("Elegir canción")
        search("sin coincidencias 000")
        awaitNode("Sin resultados")
        search("renuevame")
        click("Renuévame Señor Jesús")
        awaitNode("Simulación local")
        val content = container.projectionState.content.value as? ProjectionContent.SongContent
        assertEquals("Renuévame Señor Jesús", content?.song?.title)
    }

    private fun search(text: String) {
        val field = await("buscador editable") { find { it.isEditable } }
        tap(field)
        // Borra siempre un número fijo de caracteres: la longitud que informa
        // el nodo puede ser 0 o venir de otra ventana (el buscador de la
        // pantalla de fondo) y dejar texto pegado al escribir.
        input("keyevent KEYCODE_MOVE_END${" KEYCODE_DEL".repeat(80)}")
        input("text ${text.replace(" ", "%s")}")
        awaitNode(text)
    }

    private fun withRole(role: Role, test: () -> Unit) {
        runBlocking { container.settingsRepository.setRole(role) }
        ActivityScenario.launch(MainActivity::class.java).use { test() }
    }

    private fun openSimulation() {
        click("Ajustes")
        await("pantalla de ajustes") { find { it.text?.toString() == "Ajustes" } }
        val label = "Simular control remoto"
        val manager = checkNotNull(app.getSystemService(DisplayManager::class.java))
        val display = checkNotNull(manager.getDisplay(Display.DEFAULT_DISPLAY))
        @Suppress("DEPRECATION")
        val size = Point().also(display::getRealSize)
        val x = size.x / 2
        val start = size.y * 4 / 5
        val end = size.y / 3
        for (step in 0 until 8) {
            if (findNode(label) != null) break
            input("swipe $x $start $x $end 350")
            // El lista necesita un instante para asentar el gesto.
            SystemClock.sleep(150)
        }
        click(label)
        awaitNode("Simulación local")
        assertNull(findNode("Conectado al presentador"))
    }

    private fun back() = instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)

    private fun click(label: String) {
        awaitNode(label)
        // La ventana puede estar entrando (animación): se espera a que se
        // asiente y se vuelve a localizar el nodo para que el toque caiga
        // dentro del botón y no en un fotograma intermedio.
        SystemClock.sleep(300)
        tap(awaitNode(label))
        // Y se espera a que termine de salir: si no, el siguiente `back()`
        // lo consume el diálogo que se está cerrando.
        SystemClock.sleep(300)
    }

    private fun tap(node: AccessibilityNodeInfo) {
        val bounds = Rect().also(node::getBoundsInScreen)
        assertTrue("El control debe tener una posición visible", !bounds.isEmpty)
        input("tap ${bounds.centerX()} ${bounds.centerY()}")
    }

    private fun input(command: String) {
        val descriptor = instrumentation.uiAutomation.executeShellCommand("input $command")
        ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
        instrumentation.waitForIdleSync()
    }

    private fun awaitNode(label: String) = await("texto $label") { findNode(label) }

    private fun findNode(label: String) = find { it.text?.toString() == label || it.contentDescription?.toString() == label }

    private fun appWindows(): List<AccessibilityNodeInfo> {
        val automation = instrumentation.uiAutomation
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) automation.clearCache()
        // La app puede tener varias ventanas a la vez (pantalla principal, los
        // diálogos y la pantalla externa del proyector) y el orden en que las
        // devuelve la automatización no es fijo: hay que mirar todas, pero
        // empezando por la que tiene el foco (el diálogo abierto, si hay uno)
        // para no confundirse con una ventana vieja de otra prueba.
        val ours = automation.windows.filter { it.root?.packageName?.toString() == app.packageName }
        return (ours.filter { it.isActive } + ours.filterNot { it.isActive }).mapNotNull { it.root }
    }

    private fun find(matches: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        for (root in appWindows()) {
            val pending = ArrayDeque<AccessibilityNodeInfo>()
            pending.addLast(root)
            while (pending.isNotEmpty()) {
                val node = pending.removeFirst()
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE && !node.refresh()) continue
                if (node.isVisibleToUser && matches(node)) return node
                for (i in 0 until node.childCount) node.getChild(i)?.let(pending::addLast)
            }
        }
        return null
    }

    private fun <T : Any> await(description: String, read: () -> T?): T {
        val deadline = SystemClock.uptimeMillis() + 10000
        do {
            val result = read()
            if (result != null) return result
            SystemClock.sleep(50)
        } while (SystemClock.uptimeMillis() < deadline)
        throw AssertionError("No se encontró $description")
    }
}
