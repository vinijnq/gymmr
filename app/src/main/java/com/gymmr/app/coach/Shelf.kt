package com.gymmr.app.coach

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID

/**
 * What the coach said before, so that hearing it again takes no connection and no request. It stays on this
 * phone and nowhere else, because what the coach says may be about somebody's health.
 *
 * Two companies may be behind the same voice, one for when the other does not answer, and they sound like two people.
 * So only what [by] made is found, which is whoever spoke last.
 *
 * @param room how many bytes it may take. What was not heard for the longest goes first.
 */
class Shelf(private val folder: File, private val room: Long = 80L * 1024 * 1024) {
    /** Who the server says is speaking. */
    @Volatile
    var by: String = files().maxByOrNull { it.lastModified() }?.maker ?: FIRST

    /** What was kept before there was anybody else does not say. */
    private val File.maker get() = name.split('.').let { if (it.size > 2 && it[1].toIntOrNull() == null) it[1] else FIRST }

    fun find(text: String, voice: CoachVoice): File? {
        val key = key(text, voice)
        return files().find { it.name.startsWith("$key.") && it.maker == by }?.also { it.setLastModified(System.currentTimeMillis()) }
    }

    /** Somewhere to write until it is whole. */
    fun draft(): File {
        folder.mkdirs()
        return File(folder, "$DRAFT${UUID.randomUUID()}")
    }

    /** @param kind the end of the file's name, which says what is in it. */
    fun keep(draft: File, text: String, voice: CoachVoice, kind: String, by: String = this.by): File {
        val file = File(folder, "${key(text, voice)}.$by.$kind")
        if (!draft.renameTo(file)) throw IOException("Could not keep what was said")
        var size = files().sumOf { it.length() }
        files().filter { it != file }.sortedBy { it.lastModified() }.forEach {
            if (size <= room) return@forEach
            size -= it.length()
            it.delete()
        }
        return file
    }

    fun clear() {
        folder.deleteRecursively()
    }

    private fun files() = folder.listFiles { file -> !file.name.startsWith(DRAFT) }.orEmpty().toList()

    /** The text itself must not be readable in the name. */
    private fun key(text: String, voice: CoachVoice) =
        MessageDigest.getInstance("SHA-256").digest("${voice.id}\n$text".toByteArray()).take(16).joinToString("") { "%02x".format(it) }

    companion object {
        /** Who there was before there were two. */
        const val FIRST = "fish"
        private const val DRAFT = "draft-"
    }
}
