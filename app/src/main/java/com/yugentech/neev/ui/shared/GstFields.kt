package com.yugentech.neev.ui.shared

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.yugentech.neev.logic.gstStates
import com.yugentech.neev.logic.isValidGstin
import com.yugentech.neev.logic.normalizeGstin
import com.yugentech.neev.ui.theme.Neev

private const val GSTIN_LENGTH = 15

fun isGstinOrEmpty(gstin: String): Boolean = gstin.isEmpty() || isValidGstin(gstin)

/** A GSTIN and the state it belongs to. Filling in a valid GSTIN also picks its state. */
@Composable
fun GstFields(gstin: String, state: String?, onGstin: (String) -> Unit, onState: (String) -> Unit) {
    TextInput(
        gstin,
        { text ->
            val typed = normalizeGstin(text).take(GSTIN_LENGTH)
            onGstin(typed)
            // A GSTIN starts with the code of its state.
            if (isValidGstin(typed)) onState(typed.take(2))
        },
        "GSTIN, if registered"
    )
    if (!isGstinOrEmpty(gstin)) {
        val missing = GSTIN_LENGTH - gstin.length
        Text(
            if (missing > 0) "$missing more characters" else "Check the GSTIN. Part of it is wrong.",
            color = Neev.colors.oxide
        )
    }
    Picker("State", gstStates, gstStates.firstOrNull { it.code == state }, { it.name }) { onState(it.code) }
}
