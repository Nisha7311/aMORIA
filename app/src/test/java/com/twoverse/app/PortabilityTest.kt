package com.twoverse.app

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class PortabilityTest {
    /** Replacing the backend must stay a matter of writing one new Backend class. */
    @Test
    fun onlyTheAdapterDependsOnSupabase() {
        val users = File("src/main/java").walk()
            .filter { it.extension == "kt" && "import io.github.jan" in it.readText() }
            .map { it.name }
            .toList()
        assertEquals(listOf("SupabaseBackend.kt"), users)
    }
}
