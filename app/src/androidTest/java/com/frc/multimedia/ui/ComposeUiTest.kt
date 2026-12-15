package com.frc.multimedia.ui

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.frc.multimedia.AdoroApp
import com.frc.multimedia.core.model.Backgrounds
import com.frc.multimedia.core.model.IdleMode
import com.frc.multimedia.core.model.ImportedFile
import com.frc.multimedia.core.model.ProjectionContent
import com.frc.multimedia.core.model.ProjectorInfo
import com.frc.multimedia.core.model.Role
import com.frc.multimedia.core.model.Song
import com.frc.multimedia.core.theme.AdoroTheme
import com.frc.multimedia.ui.components.IdleScreen
import com.frc.multimedia.ui.components.BluetoothPermissionBanner
import com.frc.multimedia.ui.components.ProjectorBanner
import com.frc.multimedia.ui.components.ContentRenderer
import com.frc.multimedia.ui.components.RenderMode
import com.frc.multimedia.ui.screens.ControlScreen
import com.frc.multimedia.ui.screens.HomeScreen
import com.frc.multimedia.ui.screens.OnboardingScreen
import com.frc.multimedia.ui.screens.RoleScreen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Pruebas de interfaz con la API de test de Compose (semántica), no con
 * uiautomator: buscan nodos por texto/descripción y fallan si la UI cambia.
 */
@RunWith(AndroidJUnit4::class)
class ComposeUiTest {

    @get:Rule
    val compose = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<AdoroApp>()
    private val store = ViewModelStore()
    private lateinit var vm: AppViewModel

    @Before
    fun setUp() {
        vm = ViewModelProvider(
            store,
            ViewModelProvider.AndroidViewModelFactory.getInstance(app)
        )[AppViewModel::class.java]
    }

    @After
    fun tearDown() {
        vm.projection.close()
        vm.setSimulatedRemote(false)
        // Cancela el viewModelScope y sus colectores entre pruebas.
        store.clear()
        app.container.projectorState.update(ProjectorInfo())
    }

    @Test
    fun roleScreenMuestraLosDosRolesYEmiteRemoto() {
        var selected: Role? = null
        compose.setContent {
            AdoroTheme {
                RoleScreen(onRoleSelected = { selected = it })
            }
        }

        compose.onNodeWithText("Elige el rol de este teléfono").assertIsDisplayed()
        compose.onNodeWithText("Presentador (proyector)").assertIsDisplayed()
        compose.onNodeWithText("Remoto (control)").assertIsDisplayed()

        compose.onNodeWithText("Remoto (control)").performClick()
        compose.runOnIdle { assertEquals(Role.REMOTE, selected) }
    }

    @Test
    fun onboardingScreenTerminaConEmpezar() {
        var done = false
        compose.setContent {
            AdoroTheme { OnboardingScreen(onDone = { done = true }) }
        }

        compose.onNodeWithText("Bienvenido a Adoro").assertIsDisplayed()
        compose.onNodeWithText("Sin internet").assertIsDisplayed()
        compose.onNodeWithText("Empezar").performClick()
        compose.runOnIdle { assertEquals(true, done) }
    }

    @Test
    fun homeScreenFiltraCancionesYMuestraSinResultados() {
        assertEquals(160, vm.songRepository.songs.value.size)
        assertTrue(vm.songRepository.catalogReadable.value)
        var search by mutableStateOf("")
        compose.setContent {
            AdoroTheme {
                HomeScreen(
                    vm = vm,
                    onNavigate = {},
                    search = search,
                    onSearchChange = { search = it }
                )
            }
        }

        compose.onNodeWithText("Buscar por número, título o letra").assertIsDisplayed()
        compose.onNodeWithText("Canciones").assertIsDisplayed()
        compose.onNodeWithText("Contenido").assertIsDisplayed()
        // El catálogo de fábrica se carga al crear el repositorio.
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText("Te Alabare").fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNode(hasSetTextAction()).performTextInput("zzzz")
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText("Sin resultados").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Sin resultados").assertIsDisplayed()

        compose.onNode(hasSetTextAction()).performTextClearance()
        compose.onNode(hasSetTextAction()).performTextInput("001")
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText("Sin resultados").fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun controlScreenMuestraControlesYAbreElBuscadorDeCanciones() {
        compose.setContent {
            AdoroTheme {
                ControlScreen(vm = vm, isRemote = false, onBack = {})
            }
        }

        compose.onNodeWithText("Control de proyección").assertIsDisplayed()
        compose.onNodeWithContentDescription("Elegir canción").assertIsDisplayed()
        compose.onNodeWithContentDescription("Elegir contenido").assertIsDisplayed()

        compose.onNodeWithContentDescription("Elegir canción").performClick()
        compose.onNodeWithText("Elegir canción").assertIsDisplayed()
        compose.onNodeWithText("Cancelar").performClick()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText("Elegir canción").fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun idleScreenMuestraLogoYElModoNegroNoDejaTexto() {
        var mode by mutableStateOf(IdleMode.LOGO)
        compose.setContent {
            AdoroTheme { IdleScreen(mode = mode, logoPath = null) }
        }
        compose.onNodeWithText("Adoro").assertIsDisplayed()
        compose.onNodeWithText("Proyector de iglesia").assertIsDisplayed()

        compose.runOnIdle { mode = IdleMode.BLACK }
        compose.onNodeWithText("Adoro").assertDoesNotExist()
        compose.onNodeWithText("Proyector de iglesia").assertDoesNotExist()
    }

    @Test
    fun projectorBannerAvisaSinProyectorYLlevaAlDiagnostico() {
        var diagnostics = 0
        compose.setContent {
            AdoroTheme {
                ProjectorBanner(
                    info = ProjectorInfo(),
                    hasContent = false,
                    onDiagnose = { diagnostics++ }
                )
            }
        }
        compose.onNodeWithText("Sin proyector conectado").assertIsDisplayed()
        compose.onNodeWithText("Diagnóstico").performClick()
        compose.runOnIdle { assertEquals(1, diagnostics) }
    }

    @Test
    fun projectorBannerDistingueLaSalidaOcupada() {
        compose.setContent {
            AdoroTheme {
                ProjectorBanner(
                    info = ProjectorInfo(connected = true, blocked = true),
                    hasContent = true,
                    onDiagnose = {}
                )
            }
        }
        compose.onNodeWithText("Salida de vídeo ocupada").assertIsDisplayed()
        compose.onNodeWithText("Proyector desconectado").assertDoesNotExist()
    }

    @Test
    fun projectorBannerNoSeMuestraCuandoHayProyector() {
        compose.setContent {
            AdoroTheme {
                ProjectorBanner(
                    info = ProjectorInfo(connected = true),
                    hasContent = true,
                    onDiagnose = {}
                )
            }
        }
        compose.onNodeWithText("Sin proyector conectado").assertDoesNotExist()
        compose.onNodeWithText("Proyector desconectado").assertDoesNotExist()
        compose.onNodeWithText("Salida de vídeo ocupada").assertDoesNotExist()
    }

    @Test
    fun bannerDePermisoBluetoothPermiteReintentarOAbrirAjustes() {
        var requested = 0
        var opened = 0
        compose.setContent {
            AdoroTheme {
                BluetoothPermissionBanner(
                    onRequest = { requested++ },
                    onOpenSettings = { opened++ }
                )
            }
        }
        compose.onNodeWithText("Permiso de Bluetooth denegado").assertIsDisplayed()
        compose.onNodeWithText("Permitir").performClick()
        compose.onNodeWithText("Ir a ajustes").performClick()
        compose.runOnIdle {
            assertEquals(1, requested)
            assertEquals(1, opened)
        }
    }

    @Test
    fun homeScreenMuestraElAvisoDelProyector() {
        // Sin pantalla externa (estado por defecto), la portada avisa.
        app.container.projectorState.update(ProjectorInfo())
        compose.setContent {
            AdoroTheme { HomeScreen(vm = vm, onNavigate = {}) }
        }
        compose.onNodeWithText("Diagnóstico").assertIsDisplayed()
    }

    @Test
    fun slidePreviewPptxEnModoCapturaMuestraLaMiniaturaSinAbrirElVisor() {
        val deck = tempFile("presentacion", ".pptx")
        val thumb = tempJpeg()
        compose.setContent {
            AdoroTheme {
                ContentRenderer(
                    content = ProjectionContent.DeckContent(
                        ImportedFile("deck1", "presentacion.pptx", "PPTX", deck.absolutePath, slideCount = 3)
                    ),
                    index = 0,
                    background = Backgrounds.byId("celeste"),
                    black = false,
                    thumbnail = thumb,
                    mode = RenderMode.Capture
                )
            }
        }
        // Si abriera el visor local no existiría esta captura.
        compose.onNodeWithText("Diapositiva 1 de 3").assertDoesNotExist()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithContentDescription("presentacion.pptx").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun slidePreviewPptxEnModoCapturaEsperaLaMiniaturaSinAbrirElVisor() {
        val deck = tempFile("presentacion", ".pptx")
        compose.setContent {
            AdoroTheme {
                ContentRenderer(
                    content = ProjectionContent.DeckContent(
                        ImportedFile("deck2", "presentacion.pptx", "PPTX", deck.absolutePath, slideCount = 3)
                    ),
                    index = 1,
                    background = Backgrounds.byId("celeste"),
                    black = false,
                    thumbnail = null,
                    mode = RenderMode.Capture
                )
            }
        }
        // Sin captura aún: marcador textual, nunca un segundo WebView.
        compose.onNodeWithText("Diapositiva 2 de 3").assertIsDisplayed()
    }

    @Test
    fun slidePreviewConNegroMantieneElContenidoDebajoParaNoRecargarElVisor() {
        val song = Song(
            id = "s1",
            number = "101",
            title = "Canción de prueba",
            stanzas = listOf(listOf("Un verso que solo se ve en la diapositiva"))
        )
        compose.setContent {
            AdoroTheme {
                ContentRenderer(
                    content = ProjectionContent.SongContent(song),
                    index = 1,
                    background = Backgrounds.byId("celeste"),
                    black = true,
                    mode = RenderMode.LocalPreview
                )
            }
        }
        // El árbol sigue vivo bajo la capa negra: si el negro lo destruyera,
        // quitarlo obligaría a recargar la presentación PPTX desde cero.
        compose.onNodeWithText("Un verso que solo se ve en la diapositiva").assertExists()
    }

    @Test
    fun controlScreenDelPresentadorUsaLaCapturaDeLaVentana() {
        val deckFile = tempFile("presentacion", ".pptx")
        // Estado de servicio con remoto conectado: la ventana del proyector
        // está capturando el PPTX y la vista previa debe reutilizarla.
        app.container.projectorState.update(
            ProjectorInfo(connected = true, width = 1920, height = 1080, name = "Proyector")
        )
        vm.setSimulatedRemote(true)
        vm.projection.open(
            ProjectionContent.DeckContent(
                ImportedFile("deck3", "presentacion.pptx", "PPTX", deckFile.absolutePath, slideCount = 2)
            )
        )
        compose.setContent {
            AdoroTheme { ControlScreen(vm = vm, isRemote = false, onBack = {}) }
        }
        // Sin captura aún: espera la de la ventana (marcador con el nombre del
        // archivo) en vez de abrir un segundo visor PPTX en este teléfono.
        // Ojo: no usar «Diapositiva 1 de 2», que también es el contador inferior.
        compose.onNodeWithText("presentacion.pptx").assertIsDisplayed()
    }

    private fun tempFile(prefix: String, suffix: String): File =
        File.createTempFile(prefix, suffix).apply { deleteOnExit() }

    private fun tempJpeg(): File = tempFile("captura", ".jpg").apply {
        val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 100, out)
        bitmap.recycle()
        writeBytes(out.toByteArray())
    }
}

