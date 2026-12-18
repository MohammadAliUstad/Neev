package com.yugentech.neev.export

import android.content.Context
import java.io.File

/** The cache folder the app's FileProvider shares (see res/xml/file_paths.xml). */
internal fun reportsDir(context: Context): File = File(context.cacheDir, "reports").apply { mkdirs() }

/**
 * A safe file name with [extension], since the name may come from a project or party name.
 * Anything but letters, digits, space . _ - becomes _, so a name in Hindi may clean to "report".
 */
internal fun exportFileName(name: String, extension: String): String {
    val base = name.removeSuffix(".$extension")
        .replace(Regex("[^A-Za-z0-9 ._-]"), "_")
        .replace(Regex("\\s+"), " ")
        .trim(' ', '.', '_')
        .take(80)
        .ifEmpty { "report" }
    return "$base.$extension"
}

/**
 * Writes [csv] to the reports cache folder as UTF-8 with a byte order mark,
 * which Excel needs to show Hindi and other non-English names correctly.
 */
fun writeCsv(context: Context, csv: String, fileName: String): File {
    val file = File(reportsDir(context), exportFileName(fileName, "csv"))
    file.writeText("﻿$csv", Charsets.UTF_8)
    return file
}
