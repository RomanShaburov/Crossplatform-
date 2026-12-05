package org.example.project.data.storage

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

@Composable
internal actual fun rememberStringStore(): StringStore = remember {
    DesktopStringStore(Path.of(System.getProperty("user.home"), ".wikidata-entities"))
}

private class DesktopStringStore(private val directory: Path) : StringStore {
    override fun read(key: String): String? = try {
        Files.readString(directory.resolve(key))
    } catch (_: IOException) {
        null
    }

    override fun write(key: String, value: String) {
        try {
            Files.createDirectories(directory)
            val temporary = Files.createTempFile(directory, "entry-", ".tmp")
            try {
                Files.writeString(temporary, value)
                val destination = directory.resolve(key)
                try {
                    Files.move(temporary, destination, ATOMIC_MOVE, REPLACE_EXISTING)
                } catch (_: AtomicMoveNotSupportedException) {
                    Files.move(temporary, destination, REPLACE_EXISTING)
                }
            } finally {
                Files.deleteIfExists(temporary)
            }
        } catch (_: IOException) {
            // Storage can be full or unavailable. The in-memory state still works.
        }
    }

    override fun remove(key: String) {
        try {
            Files.deleteIfExists(directory.resolve(key))
        } catch (_: IOException) {
            // The entry is no longer referenced by the favorites index.
        }
    }
}
