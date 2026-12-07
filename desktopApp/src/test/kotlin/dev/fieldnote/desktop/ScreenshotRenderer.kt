package dev.fieldnote.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import dev.fieldnote.ui.theme.FieldnoteTheme
import org.jetbrains.skia.EncodedImageFormat
import java.io.File

/** Renders composables off screen to PNG files, for UI smoke tests and README screenshots. */
object ScreenshotRenderer {
    private const val FRAMES = 8
    private const val FRAME_NANOS = 100_000_000L

    /** Directory screenshots are written to: `-Dfieldnote.screenshots=<dir>`, or the build folder. */
    val outputDirectory: File = File(
        System.getProperty("fieldnote.screenshots") ?: "build/screenshots"
    ).apply { mkdirs() }

    fun render(
        name: String,
        width: Int,
        height: Int,
        density: dev.fieldnote.ui.theme.Density = dev.fieldnote.ui.theme.Density.Field,
        dark: Boolean = false,
        content: @Composable () -> Unit,
    ): File {
        val owner = object : ViewModelStoreOwner {
            override val viewModelStore = ViewModelStore()
        }
        val scene = ImageComposeScene(width * 2, height * 2, density = Density(2f)) {
            CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
                FieldnoteTheme(density = density, darkTheme = dark) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
                }
            }
        }
        try {
            var time = 0L
            repeat(FRAMES) {
                scene.render(time)
                time += FRAME_NANOS
                Thread.sleep(50)
            }
            val image = scene.render(time)
            val bytes = requireNotNull(image.encodeToData(EncodedImageFormat.PNG)) { "PNG encoding failed" }.bytes
            return File(outputDirectory, "$name.png").apply { writeBytes(bytes) }
        } finally {
            scene.close()
            owner.viewModelStore.clear()
        }
    }
}
