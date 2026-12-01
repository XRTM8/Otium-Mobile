package com.otium.lab.pdf.model

import androidx.annotation.StringRes
import com.otium.lab.R

enum class ReadingLayout(@StringRes val labelResId: Int) {
    VERTICAL(R.string.layout_vertical),
    HORIZONTAL(R.string.layout_horizontal)
}
