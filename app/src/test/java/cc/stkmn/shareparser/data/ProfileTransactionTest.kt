package cc.stkmn.shareparser.data

import java.io.IOException
import java.util.concurrent.Executors
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class ProfileTransactionTest {
    @Test fun failedReadPreventsWrite() {
        var wrote = false
        assertFailsWith<IOException> {
            commitProfiles(Any(), { throw IOException() }, { it + Profile("p", "new") }) { wrote = true }
        }
        assertFalse(wrote)
    }

    @Test fun concurrentAdditionsSurvive() {
        val lock = Any()
        var saved = emptyList<Profile>()
        val pool = Executors.newFixedThreadPool(4)
        try {
            (1..40).map { id ->
                pool.submit {
                    commitProfiles(lock, { saved }, { it + Profile(id.toString(), "Test") }) { saved = it }
                }
            }.forEach { it.get() }
            assertEquals((1..40).map { it.toString() }.toSet(), saved.map { it.id }.toSet())
        } finally {
            pool.shutdownNow()
        }
    }
}
