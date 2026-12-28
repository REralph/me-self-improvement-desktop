package androidx.compose.material.icons.filled

import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

// The phone's ☰ (from Android's icon set, which these tests don't carry): three bars, so the phone's top row can be drawn here.
internal val Icons.Filled.Menu: ImageVector
    get() = ImageVector.Builder(name = "Menu", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        listOf(6f, 11f, 16f).forEach { top ->
            path(fill = SolidColor(Color.White)) {
                moveTo(3f, top)
                lineTo(21f, top)
                lineTo(21f, top + 2f)
                lineTo(3f, top + 2f)
                close()
            }
        }
    }.build()
