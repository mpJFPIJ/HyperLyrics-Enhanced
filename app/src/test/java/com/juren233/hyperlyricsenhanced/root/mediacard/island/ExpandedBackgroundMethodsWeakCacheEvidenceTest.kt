/* Copyright 2026 juren233 */
package com.juren233.hyperlyricsenhanced.root.mediacard.island

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpandedBackgroundMethodsWeakCacheEvidenceTest {
    @Test
    fun `dynamic island plugin descriptors cannot retain weak loader keys`() {
        val path =
            "src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/island/IslandExpandedAmbientFlowNativeApi.kt"
        val file = listOf(File(path), File("app/$path")).first(File::isFile).readText()
        val declaration = file.substringAfter("private val expandedBackgroundMethods =")
            .substringBefore("fun getHolders(")
        assertTrue(declaration.contains("WeakHashMap<ClassLoader, WeakReference<ExpandedBackgroundMethods>>()"))

        val resolver = file.substringAfter("private fun expandedBackgroundMethods(")
            .substringBefore("private fun Class<*>.isOrExtends(")
        assertTrue(resolver.contains("synchronized(expandedBackgroundMethods)"))
        assertTrue(resolver.contains("expandedBackgroundMethods[classLoader]?.get()"))
        assertTrue(resolver.contains("ExpandedBackgroundMethods.create(ownerClass, classLoader, hostClassLoader)"))
        assertTrue(resolver.contains("WeakReference(resolved)"))
    }
}
