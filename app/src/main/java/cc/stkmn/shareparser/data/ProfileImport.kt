package cc.stkmn.shareparser.data

import java.io.ByteArrayOutputStream
import java.io.InputStream

internal const val PROFILE_IMPORT_LIMIT = 4 * 1024 * 1024

internal fun readProfileImport(input: InputStream, limit: Int = PROFILE_IMPORT_LIMIT): String {
    val result = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val count = input.read(buffer, 0, minOf(buffer.size, limit - result.size() + 1))
        if (count < 0) break
        require(count > 0 && count <= limit - result.size()) { "Profil überschreitet das Importlimit (4 MiB)." }
        result.write(buffer, 0, count)
    }
    return result.toByteArray().decodeToString(throwOnInvalidSequence = true)
}
