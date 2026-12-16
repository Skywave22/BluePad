package com.aeropad.console.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable

@Composable
fun AgonAppTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    AeroPadAppTheme(AeroPadSpecs.byMode(darkTheme), content)
}
