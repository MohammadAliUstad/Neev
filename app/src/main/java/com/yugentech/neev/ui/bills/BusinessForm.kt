package com.yugentech.neev.ui.bills

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.yugentech.neev.data.Business
import com.yugentech.neev.ui.shared.FormSheet
import com.yugentech.neev.ui.shared.GstFields
import com.yugentech.neev.ui.shared.TextInput
import com.yugentech.neev.ui.shared.isGstinOrEmpty
import com.yugentech.neev.ui.theme.Neev

/** The user's own details, printed at the top of every bill. */
@Composable
fun BusinessForm(business: Business?, onSave: (Business) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(business?.name.orEmpty()) }
    var address by rememberSaveable { mutableStateOf(business?.address.orEmpty()) }
    var gstin by rememberSaveable { mutableStateOf(business?.gstin.orEmpty()) }
    var state by rememberSaveable { mutableStateOf(business?.state) }
    FormSheet(
        title = "Your business",
        canSave = name.isNotBlank() && address.isNotBlank() && isGstinOrEmpty(gstin) && (gstin.isEmpty() || state != null),
        onSave = { close ->
            onSave(Business(name = name.trim(), address = address.trim(), gstin = gstin, state = state))
            close()
        },
        onDismiss = onDismiss
    ) {
        Text(
            "Printed on your quotations and invoices. Bills you already saved keep the old details.",
            color = Neev.colors.inkSoft
        )
        TextInput(name, { name = it }, "Business name")
        TextInput(address, { address = it }, "Address", singleLine = false)
        GstFields(gstin, state, { gstin = it }, { state = it })
        Text(
            if (gstin.isEmpty()) {
                "Without a GSTIN, bills are made without GST."
            } else {
                "Bills will charge GST. If you are on the composition scheme you can't charge it and must give a " +
                    "bill of supply instead, which Neev can't make yet."
            },
            color = Neev.colors.inkSoft
        )
    }
}
