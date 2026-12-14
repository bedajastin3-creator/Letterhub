package com.example.export

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

object SignatureStorage {
    fun copyPickedImageToInternal(context: Context, uri: Uri): String? {
        return runCatching {
            val dir = File(context.filesDir, "signatures").apply { mkdirs() }
            val dest = File(dir, "signature_${System.currentTimeMillis()}.png")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output)
                }
            } ?: return null
            dest.absolutePath
        }.getOrNull()
    }
}
