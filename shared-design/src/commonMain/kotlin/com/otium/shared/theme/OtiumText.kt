package com.otium.shared.theme

import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection

/**
 * Returns a copy of this [TextStyle] that resolves direction from the text content itself
 * (Arabic paragraphs flow RTL, English titles flow LTR) while leaving the app shell LTR.
 */
fun TextStyle.contentOrRtl(): TextStyle = copy(textDirection = TextDirection.ContentOrRtl)

/**
 * Returns a copy of the current [LocalTextStyle] configured with [TextDirection.ContentOrRtl].
 */
@Composable
fun contentOrRtlTextStyle(base: TextStyle = LocalTextStyle.current): TextStyle =
    base.contentOrRtl()
