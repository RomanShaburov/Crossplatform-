package org.example.project.data.storage

import android.util.AtomicFile
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.io.File
import java.io.IOException

@Composable
internal actual fun rememberStringStore(): StringStore {
    val context = LocalContext.current.applicationContext
    return remember(context) { AndroidStringStore(File(context.filesDir, "wikidata")) }
}

private class AndroidStringStore(private val directory: File) : StringStore {
    override fun read(key: String): String? = try {
        synchronized(fileLock) { AtomicFile(File(directory, key)).readFully().decodeToString() }
    } catch (_: IOException) {
        null
    }

    override fun write(key: String, value: String) {
        val file = AtomicFile(File(directory, key))
        try {
            // AtomicFile's temporary file is shared by writes to the same key.
            synchronized(fileLock) {
                val stream = file.startWrite()
                try {
                    stream.write(value.encodeToByteArray())
                    file.finishWrite(stream)
                } catch (failure: IOException) {
                    file.failWrite(stream)
                    throw failure
                }
            }
        } catch (_: IOException) {
            // Storage can be full or unavailable. The in-memory state still works.
        }
    }

    override fun remove(key: String) {
        synchronized(fileLock) { AtomicFile(File(directory, key)).delete() }
    }

    private companion object {
        val fileLock = Any()
    }
}
