package dev.fieldnote.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Modifier
import dev.fieldnote.ui.enumerator.EnumeratorApp

/** The enumerator app's single activity and composition root. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val dependencies = (application as FieldnoteApplication).dependencies
        setContent {
            Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                EnumeratorApp(dependencies)
            }
        }
    }
}
