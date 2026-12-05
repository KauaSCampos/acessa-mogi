package com.acessamogi.app

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import android.view.WindowManager.LayoutParams
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.app.ActivityOptionsCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.acessamogi.app.data.AndroidTemporaryPhotoStorage
import com.acessamogi.app.model.PhotoSource
import com.acessamogi.app.ui.main.*
import com.acessamogi.app.ui.theme.AcessaMogiTheme
import org.junit.Assert.*
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File

class PhotoNavigationUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var application: Application
    private val windowCallbacks = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
            if (activity.javaClass == ComponentActivity::class.java) activity.showTestWindow()
        }
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    @Before fun keepTestWindowVisible() {
        compose.activityRule.scenario.onActivity { activity ->
            application = activity.application
            application.registerActivityLifecycleCallbacks(windowCallbacks)
            activity.showTestWindow()
        }
    }

    @After fun unregisterWindowCallbacks() {
        if (::application.isInitialized) application.unregisterActivityLifecycleCallbacks(windowCallbacks)
    }

    @Suppress("DEPRECATION")
    private fun Activity.showTestWindow() {
        window.addFlags(LayoutParams.FLAG_KEEP_SCREEN_ON or LayoutParams.FLAG_TURN_SCREEN_ON or LayoutParams.FLAG_SHOW_WHEN_LOCKED)
    }

    @Test fun androidBackReturnsFromPhotosToDetailsThenPreservesSearch() {
        val model = MainViewModel().apply {
            selectTab(MainTab.SEARCH); updateQuery("Banco"); toggleFilter("ramp"); openEstablishment("4")
        }
        var dispatcher: OnBackPressedDispatcher? = null
        compose.setContent {
            dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            AcessaMogiTheme { MainContent(model) {} }
        }
        compose.onNodeWithContentDescription("Adicionar fotos").performScrollTo().performClick()
        compose.onNodeWithText("Banco do Brasil").assertExists()
        compose.onNodeWithContentDescription("Enviar fotos").assertIsNotEnabled()
        compose.onNodeWithText("Mapa").assertDoesNotExist()
        compose.onNodeWithContentDescription("Adicionar nova foto").performClick()
        compose.onNodeWithText("Galeria").assertExists()
        compose.onNodeWithText("Câmera").assertExists()
        compose.onNodeWithText("Usar foto").assertIsNotEnabled()
        compose.runOnIdle { dispatcher!!.onBackPressed() }
        compose.onNodeWithContentDescription("Fachada de Banco do Brasil").assertExists()
        compose.runOnIdle { dispatcher!!.onBackPressed() }
        compose.onNodeWithContentDescription("Campo de busca").assertTextEquals("Banco")
        compose.runOnIdle { assertEquals(setOf("ramp"), model.uiState.selectedFilters) }
    }

    @Test fun nativeCameraCancelThenCaptureAcrossActivityRecreationAndGalleryReturnToTheSameEditor() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val storage = AndroidTemporaryPhotoStorage(context)
        val model = MainViewModel().apply {
            photoStorage { storage }
            openEstablishment("4")
            openPhotos()
            photoFlow.openEditor()
            photoFlow.selectCategory("Elevador")
            photoFlow.updateCaption("Painel em braille")
        }
        var code = 0
        lateinit var launchIntent: Intent
        val owner = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(
                    requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?,
                ) {
                    code = requestCode
                    launchIntent = contract.createIntent(context, input)
                }
            }
        }
        val galleryImage = storage.createCapture()
        fun writeImage(uri: Uri, color: Int) {
            val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
            context.contentResolver.openOutputStream(uri, "w")!!.use {
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)
            }
            bitmap.recycle()
        }
        try {
            fun showEditor() {
                compose.activityRule.scenario.onActivity { activity ->
                    activity.setContent {
                        CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                            AcessaMogiTheme { MainContent(model) {} }
                        }
                    }
                }
            }
            showEditor()
            compose.onNodeWithText("Câmera").performScrollTo().performClick()
            compose.runOnIdle {
                assertEquals(MediaStore.ACTION_IMAGE_CAPTURE, launchIntent.action)
                val permissions = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                assertEquals(permissions, launchIntent.flags and permissions)
                assertEquals(model.photoFlow.state!!.request!!.captureTarget!!.uri,
                    launchIntent.clipData!!.getItemAt(0).uri.toString())
                owner.activityResultRegistry.dispatchResult(code, Activity.RESULT_CANCELED, null)
                assertNull(model.photoFlow.state!!.request)
            }
            compose.onNodeWithText("Câmera").assertIsEnabled().performClick()
            compose.activityRule.scenario.recreate()
            showEditor()
            compose.runOnIdle {
                writeImage(launchIntent.clipData!!.getItemAt(0).uri, android.graphics.Color.BLUE)
                owner.activityResultRegistry.dispatchResult(code, Activity.RESULT_OK, null)
            }
            val preview = "Prévia da fotografia selecionada"
            compose.waitUntil(5000) { compose.onAllNodesWithContentDescription(preview).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Banco do Brasil").assertExists()
            compose.runOnIdle {
                assertEquals("Elevador", model.photoFlow.state!!.category)
                assertEquals("Painel em braille", model.photoFlow.state!!.caption)
            }
            compose.onNodeWithText("Usar foto").performScrollTo().performClick()
            compose.onNodeWithContentDescription("Adicionar nova foto").performScrollTo().performClick()
            compose.onNodeWithText("Galeria").performScrollTo().performClick()
            compose.runOnIdle {
                val uri = Uri.parse(galleryImage.uri)
                writeImage(uri, android.graphics.Color.RED)
                owner.activityResultRegistry.dispatchResult(code, Activity.RESULT_OK, Intent().setData(uri))
            }
            compose.waitUntil(5000) { compose.onAllNodesWithContentDescription(preview).fetchSemanticsNodes().isNotEmpty() }
        } finally {
            model.photoFlow.clear()
            storage.clear()
        }
    }

    @Test fun realImagePreviewDoesNotPretendAnUploadWithoutConnectedSession() {
        val storage = AndroidTemporaryPhotoStorage(InstrumentationRegistry.getInstrumentation().targetContext)
        val model = MainViewModel().apply { photoStorage { storage }; openEstablishment("1"); openPhotos() }
        try {
            val capture = storage.createCapture()
            val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
            File(capture.reference).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
            val image = storage.importImage(capture.uri)
            storage.releaseCapture(capture)
            val request = model.photoFlow.beginRequest(PhotoSource.GALLERY)!!
            model.photoFlow.acceptImages(request, listOf(image))
            compose.setContent { AcessaMogiTheme { MainContent(model) {} } }
            compose.waitUntil(5000) { compose.onAllNodesWithContentDescription("Prévia da fotografia selecionada").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Elevador").performScrollTo().performClick()
            compose.onNodeWithText("Usar foto").performScrollTo().performClick()
            compose.onNodeWithText("Fotos adicionadas (1)").performScrollTo().assertExists()
            compose.runOnIdle { assertEquals("Elevador", model.photoFlow.state!!.photos.single().category) }
            compose.onNodeWithContentDescription("Enviar fotos").performClick()
            compose.waitUntil(5000) { model.photoFlow.state?.error != null }
            val signInMessage = "Entre na conta conectada para enviar fotografias."
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(signInMessage))
            compose.onNodeWithText(signInMessage).assertIsDisplayed()
            compose.onNodeWithText("Publicação confirmada").assertDoesNotExist()
            compose.runOnIdle {
                assertTrue(model.photoFlow.completedBatches.isEmpty())
                assertEquals(740, model.profile.totalPoints)
            }
            compose.onNodeWithContentDescription("Voltar").performClick()
            compose.onNodeWithContentDescription("Fachada de Shopping Mogi").assertExists()
        } finally { model.photoFlow.clear(); storage.clear() }
    }
}
