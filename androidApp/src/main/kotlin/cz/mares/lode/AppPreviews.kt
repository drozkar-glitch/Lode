package cz.mares.lode

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview

@Preview(
    name = "Lode Light",
    widthDp = 412,
    heightDp = 915,
    showBackground = true
)
@Composable
fun LodeLightPreview() {
    App(darkThemeOverride = false)
}

@Preview(
    name = "Lode Dark",
    widthDp = 412,
    heightDp = 915,
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
fun LodeDarkPreview() {
    App(darkThemeOverride = true)
}
