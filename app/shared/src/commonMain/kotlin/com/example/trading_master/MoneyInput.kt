package com.example.trading_master

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/** Keep ungrouped editable text and map the caret around inserted thousands separators. */
internal object RupiahTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val display = groupRupiah(text.text)
        return TransformedText(AnnotatedString(display), object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                if (offset == 0) return 0
                var raw = 0
                display.forEachIndexed { index, c ->
                    if (c != '.') raw++
                    if (raw == offset) return index + 1
                }
                return display.length
            }
            override fun transformedToOriginal(offset: Int) = display.take(offset).count { it != '.' }.coerceAtMost(text.length)
        })
    }
}

internal fun rupiahInput(value: Double) = if (value == value.toLong().toDouble()) value.toLong().toString()
    else value.toString().replace('.', ',')
