package com.vefans.pocket.data.repository

import java.io.File
import java.security.MessageDigest

/** Private, non-backed-up cache. A PM number is only meaningful within its account and folder. */
internal class PmBodyCache(private val root: File) {
    private fun file(owner: String, id: String): File {
        val key = MessageDigest.getInstance("SHA-256").digest("$owner\u0000$id".toByteArray())
        return File(root, key.joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') })
    }

    fun read(owner: String, id: String): String? = runCatching {
        val src = file(owner, id)
        if (src.isFile) src.readText().takeIf { it.isNotBlank() } else null
    }.getOrNull()

    @Synchronized
    fun write(owner: String, id: String, body: String) {
        if (body.isBlank() || body.length > 65536) return
        runCatching {
            root.mkdirs()
            val temp = File.createTempFile("msg", ".part", root)
            try {
                temp.writeText(body)
                if (!temp.renameTo(file(owner, id))) return
            } finally {
                temp.delete()
            }
            val files = root.listFiles().orEmpty()
            if (files.size > 256) files.sortedByDescending { it.lastModified() }.drop(256).forEach { it.delete() }
        }
    }
}
