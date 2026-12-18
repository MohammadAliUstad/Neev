package com.yugentech.neev.ui.shared

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import com.yugentech.neev.export.writeBillPdf
import com.yugentech.neev.export.writeCsv
import com.yugentech.neev.export.writeReportPdf
import com.yugentech.neev.logic.BillDocument
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun Context.shareText(text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    startActivity(Intent.createChooser(send, null))
}

suspend fun Context.sharePdf(report: String, name: String) {
    share("application/pdf") { writeReportPdf(this, report, name) }
}

suspend fun Context.shareBill(document: BillDocument) {
    share("application/pdf") { writeBillPdf(this, document) }
}

suspend fun Context.shareCsv(csv: String, name: String) {
    share("text/csv") { writeCsv(this, csv, name) }
}

// Only touched on the main thread.
private var sharing = false

private suspend fun Context.share(mimeType: String, write: () -> File) {
    if (sharing) return
    sharing = true
    val file = try {
        withContext(Dispatchers.IO) { write() }
    } catch (_: IOException) {
        Toast.makeText(this, "Couldn't create the file. Check that the phone has free space.", Toast.LENGTH_LONG).show()
        return
    } finally {
        sharing = false
    }
    val send = Intent(Intent.ACTION_SEND)
        .setType(mimeType)
        .putExtra(Intent.EXTRA_STREAM, FileProvider.getUriForFile(this, "$packageName.files", file))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    startActivity(Intent.createChooser(send, null))
}
