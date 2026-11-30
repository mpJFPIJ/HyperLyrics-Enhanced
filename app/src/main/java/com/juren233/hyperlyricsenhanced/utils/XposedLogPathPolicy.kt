package com.juren233.hyperlyricsenhanced.utils

/**
 * Output of a privileged `find` is not automatically authority to read an
 * arbitrary file using a second privileged `su cat` command. Verify the
 * expected directory, path components and modules*.log basename first.
 *
 * The caller's `find -type f` already excludes ordinary symlinks. This
 * lexical check is intentionally not a claim to defeat a root-level TOCTOU
 * replacement of a file between the two operations.
 */
internal object XposedLogPathPolicy {
    fun verifiedFile(value: String, directory: String): String? {
        if (directory.isBlank() || directory.endsWith('/') ||
            value.any { Character.isISOControl(it) } ||
            directory.any { Character.isISOControl(it) }
        ) return null
        val prefix = "$directory/"
        if (!value.startsWith(prefix)) return null
        val relative = value.substring(prefix.length)
        val components = relative.split('/')
        if (components.isEmpty() || components.any { it.isEmpty() || it == "." || it == ".." })
            return null
        val basename = components.last()
        if (!basename.startsWith("modules") || !basename.endsWith(".log")) return null
        return value
    }
}
