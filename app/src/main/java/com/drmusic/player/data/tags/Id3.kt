package com.drmusic.player.data.tags

import java.io.ByteArrayOutputStream
import java.nio.charset.Charset

/**
 * Lector/escritor mínimo de ID3v2.3 / v2.4 para MP3 (sin dependencias).
 * Se usa para leer letras embebidas (USLT) y para editar título, artista, álbum y carátula.
 */
object Id3 {

    class Frame(val id: String, val flags: ByteArray, val data: ByteArray)

    /** [size] = bytes totales que ocupa la etiqueta en el archivo (cabecera incluida). */
    class Tag(val version: Int, val frames: List<Frame>, val size: Int)

    private val LATIN1 = Charsets.ISO_8859_1
    private val UTF16 = Charsets.UTF_16
    private val UTF16BE = Charsets.UTF_16BE

    private fun syncsafe(b: ByteArray, o: Int) =
        ((b[o].toInt() and 0x7f) shl 21) or ((b[o + 1].toInt() and 0x7f) shl 14) or
            ((b[o + 2].toInt() and 0x7f) shl 7) or (b[o + 3].toInt() and 0x7f)

    private fun int32(b: ByteArray, o: Int) =
        ((b[o].toInt() and 0xff) shl 24) or ((b[o + 1].toInt() and 0xff) shl 16) or
            ((b[o + 2].toInt() and 0xff) shl 8) or (b[o + 3].toInt() and 0xff)

    private fun syncsafeBytes(v: Int) = byteArrayOf(
        ((v shr 21) and 0x7f).toByte(), ((v shr 14) and 0x7f).toByte(), ((v shr 7) and 0x7f).toByte(), (v and 0x7f).toByte(),
    )

    private fun int32Bytes(v: Int) = byteArrayOf((v shr 24).toByte(), (v shr 16).toByte(), (v shr 8).toByte(), v.toByte())

    /** Lee la etiqueta ID3v2 al inicio de [bytes], o null si no hay (o no es soportada). */
    fun parse(bytes: ByteArray): Tag? {
        if (bytes.size < 10 || bytes[0] != 'I'.code.toByte() || bytes[1] != 'D'.code.toByte() || bytes[2] != '3'.code.toByte()) return null
        val version = bytes[3].toInt()
        if (version != 3 && version != 4) return null
        val flags = bytes[5].toInt()
        if (flags and 0x80 != 0) return null // "unsynchronisation": no soportado (poco común)
        val bodySize = syncsafe(bytes, 6)
        val end = (10 + bodySize).coerceAtMost(bytes.size)
        var pos = 10
        if (flags and 0x40 != 0) { // cabecera extendida
            val ext = if (version == 4) syncsafe(bytes, pos) else int32(bytes, pos) + 4
            pos += ext
        }
        val frames = mutableListOf<Frame>()
        while (pos + 10 <= end) {
            val id = String(bytes, pos, 4, LATIN1)
            if (id[0] == '\u0000' || !id.all { it.isLetterOrDigit() }) break // relleno
            val size = if (version == 4) syncsafe(bytes, pos + 4) else int32(bytes, pos + 4)
            if (size < 0 || pos + 10 + size > end) break
            frames += Frame(id, bytes.copyOfRange(pos + 8, pos + 10), bytes.copyOfRange(pos + 10, pos + 10 + size))
            pos += 10 + size
        }
        return Tag(version, frames, 10 + bodySize)
    }

    private fun charsetFor(enc: Int): Charset = when (enc) {
        1 -> UTF16
        2 -> UTF16BE
        3 -> Charsets.UTF_8
        else -> LATIN1
    }

    /** Largo del terminador nulo según la codificación (1 byte o 2 en UTF-16). */
    private fun nulLen(enc: Int) = if (enc == 1 || enc == 2) 2 else 1

    private fun indexOfNul(data: ByteArray, from: Int, enc: Int): Int {
        val step = nulLen(enc)
        var i = from
        while (i + step - 1 < data.size) {
            if (step == 1 && data[i] == 0.toByte()) return i
            if (step == 2 && data[i] == 0.toByte() && data[i + 1] == 0.toByte()) return i
            i += step
        }
        return data.size
    }

    /** Texto de un frame de texto (TIT2, TPE1, TALB…). */
    fun text(frame: Frame): String {
        if (frame.data.isEmpty()) return ""
        val enc = frame.data[0].toInt()
        return String(frame.data, 1, frame.data.size - 1, charsetFor(enc)).trimEnd('\u0000').trim()
    }

    /** Letra sin sincronizar (USLT). Puede traer marcas LRC [mm:ss.xx] dentro. */
    fun lyrics(tag: Tag): String? {
        val f = tag.frames.firstOrNull { it.id == "USLT" } ?: return null
        val d = f.data
        if (d.size < 5) return null
        val enc = d[0].toInt()
        val descEnd = indexOfNul(d, 4, enc) // 1 byte codificación + 3 bytes de idioma + descriptor
        val start = (descEnd + nulLen(enc)).coerceAtMost(d.size)
        return String(d, start, d.size - start, charsetFor(enc)).trimEnd('\u0000').ifBlank { null }
    }

    /** Frame de texto en UTF-16 con BOM (válido en v2.3 y v2.4). */
    fun textFrame(id: String, value: String): Frame {
        val out = ByteArrayOutputStream()
        out.write(1)
        out.write(value.toByteArray(UTF16)) // incluye BOM
        return Frame(id, byteArrayOf(0, 0), out.toByteArray())
    }

    /** Carátula (APIC) como portada frontal. */
    fun pictureFrame(image: ByteArray, mime: String): Frame {
        val out = ByteArrayOutputStream()
        out.write(0)                       // codificación ISO-8859-1 para el mime
        out.write(mime.toByteArray(LATIN1)); out.write(0)
        out.write(3)                       // tipo: portada frontal
        out.write(0)                       // descripción vacía
        out.write(image)
        return Frame("APIC", byteArrayOf(0, 0), out.toByteArray())
    }

    /** Serializa una etiqueta completa (cabecera + frames, sin relleno). */
    fun build(version: Int, frames: List<Frame>): ByteArray {
        val body = ByteArrayOutputStream()
        frames.forEach { f ->
            body.write(f.id.toByteArray(LATIN1))
            body.write(if (version == 4) syncsafeBytes(f.data.size) else int32Bytes(f.data.size))
            body.write(f.flags)
            body.write(f.data)
        }
        val b = body.toByteArray()
        return byteArrayOf('I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), version.toByte(), 0, 0) + syncsafeBytes(b.size) + b
    }

    /** Cambios a aplicar: null = no tocar ese campo. */
    data class Edit(
        val title: String? = null,
        val artist: String? = null,
        val album: String? = null,
        val picture: Pair<ByteArray, String>? = null, // (bytes, mime)
    )

    /**
     * Devuelve el archivo completo con la etiqueta reescrita. Conserva los demás frames
     * (letras, género, año…) y el audio intacto. Si el archivo no tenía ID3v2, crea uno v2.3.
     */
    fun rewrite(file: ByteArray, edit: Edit): ByteArray {
        val tag = parse(file)
        if (file.size >= 10 && file[0] == 'I'.code.toByte() && file[1] == 'D'.code.toByte() && tag == null) {
            error("Etiqueta ID3 no soportada para edición")
        }
        val version = tag?.version ?: 3
        val replaced = buildSet {
            if (edit.title != null) add("TIT2")
            if (edit.artist != null) add("TPE1")
            if (edit.album != null) add("TALB")
            if (edit.picture != null) add("APIC")
        }
        val frames = tag?.frames.orEmpty().filter { it.id !in replaced }.toMutableList()
        edit.title?.let { frames.add(0, textFrame("TIT2", it)) }
        edit.artist?.let { frames.add(1.coerceAtMost(frames.size), textFrame("TPE1", it)) }
        edit.album?.let { frames.add(2.coerceAtMost(frames.size), textFrame("TALB", it)) }
        edit.picture?.let { (bytes, mime) -> frames.add(pictureFrame(bytes, mime)) }
        val audio = file.copyOfRange((tag?.size ?: 0).coerceAtMost(file.size), file.size)
        return build(version, frames) + audio
    }
}
