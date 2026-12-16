package com.omgchess.app.assets

import android.content.Context
import java.io.File

class AssetPaths(context: Context) {
    private val root: File = context.filesDir

    val engineDir: File = File(root, "engine")
    val engineBinary: File = File(engineDir, "stockfish")
    val syzygyDir: File = File(root, "syzygy")
    val bookDir: File = File(root, "book")
    val cerebellumBook: File = File(bookDir, "Cerebellum3Merge.bin")

    fun ensureDirs() {
        engineDir.mkdirs()
        syzygyDir.mkdirs()
        bookDir.mkdirs()
    }
}
