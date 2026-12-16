package com.aeropad.console.viewmodel

import androidx.lifecycle.ViewModel
import com.aeropad.console.data.text.TextToolsStore

/** Thin Hilt seam so the Text & Clips screen can observe [TextToolsStore]. */

class TextToolsViewModel constructor(
    val store: TextToolsStore
) : ViewModel()
