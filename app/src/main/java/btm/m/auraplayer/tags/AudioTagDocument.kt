package btm.m.auraplayer.tags

import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.Tag
import org.jaudiotagger.tag.images.AndroidArtwork
import org.jaudiotagger.tag.mp4.Mp4FieldKey
import org.jaudiotagger.tag.mp4.Mp4Tag
import org.jaudiotagger.tag.mp4.field.Mp4TagReverseDnsField
import java.io.File
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets

/** YEAR is recording year/date; ORIGINAL_YEAR is the album's original release date. */
enum class AudioTagField(val key: FieldKey) {
    TITLE(FieldKey.TITLE), ARTIST(FieldKey.ARTIST), ALBUM(FieldKey.ALBUM),
    COMPOSER(FieldKey.COMPOSER), LYRICIST(FieldKey.LYRICIST), YEAR(FieldKey.YEAR),
    TRACK(FieldKey.TRACK), ALBUM_ARTIST(FieldKey.ALBUM_ARTIST), RELEASE_DATE(FieldKey.ORIGINAL_YEAR),
    COMMENT(FieldKey.COMMENT), LYRICS(FieldKey.LYRICS);

    val multiline get() = this == COMMENT || this == LYRICS
    fun accepts(value: String) = this != TRACK || value.all { it in '0'..'9' }
}

class TagCover(val bytes: ByteArray, val mime: String, val width: Int = 0, val height: Int = 0) {
    override fun equals(other: Any?) = other is TagCover && mime == other.mime && bytes.contentEquals(other.bytes)
    override fun hashCode() = 31 * bytes.contentHashCode() + mime.hashCode()
}

data class AudioTagDocument(val values: Map<AudioTagField, String>, val cover: TagCover?) {
    operator fun get(field: AudioTagField) = values[field].orEmpty()
    fun edited(field: AudioTagField, value: String): AudioTagDocument {
        require(field.accepts(value)) { "INVALID_TRACK_NUMBER" }
        return copy(values = values + (field to if (field.multiline) value else value.replace('\n', ' ').replace('\r', ' ')))
    }
}

/** Edits only changed fields, retaining other tags, artwork, and the encoded audio payload. */
internal object AudioTagFiles {
    private val M4A_EXTENSIONS = setOf("m4a", "mp4", "m4b", "alac")
    private val FLAC_EXTENSIONS = setOf("flac")
    private val MP3_EXTENSIONS = setOf("mp3")
    private val LYRIC_FREEFORM_NAMES = setOf("lyrics", "lyric", "unsyncedlyrics", "syncedlyrics", "uslt", "unsynced lyrics")
    private val LYRIC_KEY_PRIORITY = listOf("LYRICS", "SYNCEDLYRICS", "UNSYNCEDLYRICS", "UNSYNCED LYRICS", "LYRIC", "LRC")

    fun read(file: File): AudioTagDocument {
        val tag = AudioFileIO.read(file).tagOrCreateAndSetDefault
        val values = AudioTagField.entries.associateWith { field ->
            var value = runCatching { tag.getFirst(field.key) }.getOrDefault("")
            if (field == AudioTagField.LYRICS) {
                if (value.isBlank()) {
                    value = runCatching {
                        tag.getFields(FieldKey.LYRICS)
                            ?.asSequence()
                            ?.mapNotNull { it?.toString()?.trim() }
                            ?.firstOrNull { it.isNotBlank() }
                            .orEmpty()
                    }.getOrDefault("")
                }
                if (value.isBlank()) {
                    value = readMp4TagLyrics(tag)
                }
                if (value.isBlank()) {
                    value = readAlternateTagLyrics(tag)
                }
                if (value.isBlank()) {
                    value = readBinaryLyricsFallback(file)
                }
                value = normalizeLyricsLineEndings(value)
            }
            value
        }
        val art = tag.artworkList?.let { list -> list.firstOrNull { it.pictureType == 3 } ?: list.firstOrNull() }
        val cover = art?.binaryData?.takeIf { it.isNotEmpty() }?.let { TagCover(it, art.mimeType.orEmpty(), art.width, art.height) }
        return AudioTagDocument(values, cover)
    }

    /** Fast, resilient embedded lyrics reader; handles FLAC/MP3/M4A even when jaudiotagger misses or fails. */
    fun readEmbeddedLyrics(file: File): String {
        val direct = readBinaryLyricsFallback(file)
        if (direct.isNotBlank()) return direct
        return runCatching { read(file)[AudioTagField.LYRICS] }.getOrDefault("")
    }

    private fun readBinaryLyricsFallback(file: File): String {
        return when (file.extension.lowercase()) {
            in FLAC_EXTENSIONS -> readFlacLyricsFallback(file)
            in M4A_EXTENSIONS -> readM4aLyricsFallback(file)
            in MP3_EXTENSIONS -> readId3LyricsFallback(file)
            else -> ""
        }
    }

    private fun readAlternateTagLyrics(tag: Tag): String {
        val iter = runCatching { tag.fields }.getOrNull() ?: return ""
        val found = HashMap<String, String>()
        while (iter.hasNext()) {
            val field = iter.next() ?: continue
            val id = field.id.orEmpty().trim().uppercase()
            val content = runCatching { field.toString().trim() }.getOrDefault("")
            if (content.isBlank()) continue
            if (id in LYRIC_KEY_PRIORITY && !found.containsKey(id)) {
                found[id] = content
            }
        }
        for (key in LYRIC_KEY_PRIORITY) {
            val hit = found[key]
            if (!hit.isNullOrBlank()) return hit
        }
        return ""
    }

    /** Fast FLAC VORBIS_COMMENT block reader that skips picture/audio blocks without loading artwork into RAM. */
    internal fun readFlacLyricsFallback(file: File): String {
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                if (raf.length() < 8) return@use ""
                val magic = ByteArray(4)
                raf.readFully(magic)
                if (magic[0] != 'f'.code.toByte() || magic[1] != 'L'.code.toByte() ||
                    magic[2] != 'a'.code.toByte() || magic[3] != 'C'.code.toByte()
                ) return@use ""
                var pos = 4L
                val fileLen = raf.length()
                val hdr = ByteArray(4)
                val found = HashMap<String, String>()
                while (pos + 4 <= fileLen) {
                    raf.seek(pos)
                    if (raf.read(hdr) != 4) break
                    val isLast = (hdr[0].toInt() and 0x80) != 0
                    val blockType = hdr[0].toInt() and 0x7F
                    val blockLen = ((hdr[1].toInt() and 0xFF) shl 16) or
                        ((hdr[2].toInt() and 0xFF) shl 8) or
                        (hdr[3].toInt() and 0xFF)
                    pos += 4L
                    if (blockLen < 0 || pos + blockLen > fileLen) break
                    if (blockType == 4 && blockLen in 8..(8 * 1024 * 1024)) {
                        val vc = ByteArray(blockLen)
                        raf.readFully(vc)
                        var p = 0
                        fun readLeInt(): Int {
                            if (p + 4 > vc.size) return -1
                            val v = (vc[p].toInt() and 0xFF) or
                                ((vc[p + 1].toInt() and 0xFF) shl 8) or
                                ((vc[p + 2].toInt() and 0xFF) shl 16) or
                                ((vc[p + 3].toInt() and 0xFF) shl 24)
                            p += 4
                            return v
                        }
                        val vendorLen = readLeInt()
                        if (vendorLen >= 0 && p + vendorLen <= vc.size) {
                            p += vendorLen
                            val count = readLeInt()
                            for (i in 0 until count.coerceIn(0, 4096)) {
                                val entryLen = readLeInt()
                                if (entryLen < 0 || p + entryLen > vc.size) break
                                val eqIdx = (p until p + entryLen).firstOrNull { vc[it] == '='.code.toByte() }
                                if (eqIdx != null && eqIdx > p) {
                                    val key = String(vc, p, eqIdx - p, StandardCharsets.US_ASCII).trim().uppercase()
                                    if (key in LYRIC_KEY_PRIORITY && !found.containsKey(key)) {
                                        val value = String(vc, eqIdx + 1, (p + entryLen) - (eqIdx + 1), StandardCharsets.UTF_8)
                                        if (value.isNotBlank()) found[key] = value
                                    }
                                }
                                p += entryLen
                            }
                        }
                        break
                    }
                    pos += blockLen
                    if (isLast) break
                }
                for (key in LYRIC_KEY_PRIORITY) {
                    val hit = found[key]
                    if (!hit.isNullOrBlank()) return@use normalizeLyricsLineEndings(hit)
                }
                ""
            }
        }.getOrDefault("")
    }

    /** Fast ID3v2.3 / ID3v2.4 reader supporting USLT and lyric TXXX frames. */
    internal fun readId3LyricsFallback(file: File): String {
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                if (raf.length() < 10) return@use ""
                val header = ByteArray(10)
                raf.readFully(header)
                if (header[0] != 'I'.code.toByte() || header[1] != 'D'.code.toByte() || header[2] != '3'.code.toByte()) {
                    return@use ""
                }
                val version = header[3].toInt() and 0xFF
                if (version != 3 && version != 4) return@use ""
                val flags = header[5].toInt() and 0xFF
                val tagSize = syncsafeInt(header, 6)
                if (tagSize <= 0) return@use ""
                val tagEnd = (10L + tagSize).coerceAtMost(raf.length())
                var pos = 10L
                if ((flags and 0x40) != 0 && pos + 4 <= tagEnd) {
                    raf.seek(pos)
                    val extSizeBuf = ByteArray(4)
                    if (raf.read(extSizeBuf) == 4) {
                        val extSize = if (version == 4) syncsafeInt(extSizeBuf, 0) else beInt(extSizeBuf, 0)
                        pos += if (version == 4) extSize.coerceAtLeast(4) else (extSize + 4).coerceAtLeast(4)
                    }
                }
                val frameHdr = ByteArray(10)
                var txxxFallback = ""
                while (pos + 10 <= tagEnd) {
                    raf.seek(pos)
                    if (raf.read(frameHdr) != 10) break
                    if (frameHdr[0] == 0.toByte()) break
                    val frameId = String(frameHdr, 0, 4, StandardCharsets.ISO_8859_1)
                    val frameSize = if (version == 4) syncsafeInt(frameHdr, 4) else beInt(frameHdr, 4)
                    if (frameSize <= 0 || pos + 10L + frameSize > tagEnd) break
                    if ((frameId == "USLT" || frameId == "TXXX") && frameSize <= 4 * 1024 * 1024) {
                        val payload = ByteArray(frameSize)
                        raf.seek(pos + 10L)
                        raf.readFully(payload)
                        if (frameId == "USLT") {
                            val text = decodeUsltFrame(payload)
                            if (text.isNotBlank()) return@use normalizeLyricsLineEndings(text)
                        } else if (txxxFallback.isBlank()) {
                            val text = decodeTxxxLyricFrame(payload)
                            if (text.isNotBlank()) txxxFallback = text
                        }
                    }
                    pos += 10L + frameSize
                }
                normalizeLyricsLineEndings(txxxFallback)
            }
        }.getOrDefault("")
    }

    private fun syncsafeInt(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0x7F) shl 21) or
            ((bytes[offset + 1].toInt() and 0x7F) shl 14) or
            ((bytes[offset + 2].toInt() and 0x7F) shl 7) or
            (bytes[offset + 3].toInt() and 0x7F)

    private fun beInt(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)

    private fun id3TextCharset(encoding: Int): java.nio.charset.Charset = when (encoding) {
        1 -> StandardCharsets.UTF_16
        2 -> StandardCharsets.UTF_16BE
        3 -> StandardCharsets.UTF_8
        else -> StandardCharsets.ISO_8859_1
    }

    private fun findNullTerminator(data: ByteArray, start: Int, encoding: Int): Int {
        val wide = encoding == 1 || encoding == 2
        var i = start
        while (i < data.size) {
            if (wide) {
                if (i + 1 < data.size && data[i] == 0.toByte() && data[i + 1] == 0.toByte()) return i
                i += 2
            } else {
                if (data[i] == 0.toByte()) return i
                i += 1
            }
        }
        return -1
    }

    private fun decodeUsltFrame(payload: ByteArray): String {
        if (payload.size <= 4) return ""
        val encoding = payload[0].toInt() and 0xFF
        val term = findNullTerminator(payload, 4, encoding)
        val textStart = if (term >= 0) term + if (encoding == 1 || encoding == 2) 2 else 1 else 4
        if (textStart >= payload.size) return ""
        return String(payload, textStart, payload.size - textStart, id3TextCharset(encoding)).trim('\u0000', ' ', '\t')
    }

    private fun decodeTxxxLyricFrame(payload: ByteArray): String {
        if (payload.size <= 2) return ""
        val encoding = payload[0].toInt() and 0xFF
        val term = findNullTerminator(payload, 1, encoding)
        if (term < 0) return ""
        val charset = id3TextCharset(encoding)
        val desc = String(payload, 1, term - 1, charset).trim('\u0000', ' ', '\t').lowercase()
        if (desc !in LYRIC_FREEFORM_NAMES) return ""
        val textStart = term + if (encoding == 1 || encoding == 2) 2 else 1
        if (textStart >= payload.size) return ""
        return String(payload, textStart, payload.size - textStart, charset).trim('\u0000', ' ', '\t')
    }

    private fun readMp4TagLyrics(tag: Tag): String {
        val mp4 = tag as? Mp4Tag ?: return ""
        val std = runCatching { mp4.getFirst(Mp4FieldKey.LYRICS) }.getOrDefault("")
        if (std.isNotBlank()) return std
        val iter = runCatching { mp4.fields }.getOrNull() ?: return ""
        while (iter.hasNext()) {
            val field = iter.next() ?: continue
            val id = field.id.orEmpty()
            if (id == "\u00A9lyr" || id.equals("©lyr", ignoreCase = true)) {
                val content = field.toString().trim()
                if (content.isNotBlank()) return content
            }
            if (field is Mp4TagReverseDnsField) {
                val desc = field.descriptor.orEmpty().trim().lowercase()
                if (desc in LYRIC_FREEFORM_NAMES) {
                    val content = field.content.orEmpty().trim()
                    if (content.isNotBlank()) return content
                }
            }
        }
        return ""
    }

    /**
     * Walks MP4/M4A boxes (moov -> udta -> meta -> ilst) directly to read standard ©lyr
     * and freeform (----) lyric atoms without depending on jaudiotagger's MP4 parser.
     */
    internal fun readM4aLyricsFallback(file: File): String {
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val found = scanMp4Container(raf, 0L, raf.length(), 0)
                normalizeLyricsLineEndings(found.orEmpty())
            }
        }.getOrDefault("")
    }

    private fun scanMp4Container(raf: RandomAccessFile, start: Long, end: Long, depth: Int): String? {
        if (depth > 8 || start >= end) return null
        var pos = start
        val header = ByteArray(8)
        while (pos + 8 <= end) {
            raf.seek(pos)
            if (raf.read(header) != 8) break
            var size = ((header[0].toLong() and 0xFF) shl 24) or
                ((header[1].toLong() and 0xFF) shl 16) or
                ((header[2].toLong() and 0xFF) shl 8) or
                (header[3].toLong() and 0xFF)
            var headerSize = 8L
            if (size == 1L) {
                if (pos + 16 > end) break
                size = raf.readLong()
                headerSize = 16L
            } else if (size == 0L) {
                size = end - pos
            }
            if (size < headerSize || pos + size > end) break
            val boxStart = pos + headerSize
            val boxEnd = pos + size

            val b0 = header[4].toInt() and 0xFF
            val b1 = header[5].toInt() and 0xFF
            val b2 = header[6].toInt() and 0xFF
            val b3 = header[7].toInt() and 0xFF
            val isLyr = b0 == 0xA9 && b1 == 'l'.code && b2 == 'y'.code && b3 == 'r'.code
            val type = String(header, 4, 4, StandardCharsets.ISO_8859_1)

            when {
                isLyr -> {
                    val text = readIlstDataText(raf, boxStart, boxEnd)
                    if (!text.isNullOrBlank()) return text
                }
                type == "----" -> {
                    val text = readFreeformLyricAtom(raf, boxStart, boxEnd)
                    if (!text.isNullOrBlank()) return text
                }
                type == "moov" || type == "udta" || type == "ilst" -> {
                    val hit = scanMp4Container(raf, boxStart, boxEnd, depth + 1)
                    if (!hit.isNullOrBlank()) return hit
                }
                type == "meta" -> {
                    // ISO BMFF 'meta' is a FullBox (4-byte version+flags before children),
                    // while some legacy encoders omit the 4-byte header; try FullBox first.
                    val hit = (if (boxStart + 4 < boxEnd) scanMp4Container(raf, boxStart + 4, boxEnd, depth + 1) else null)
                        ?: scanMp4Container(raf, boxStart, boxEnd, depth + 1)
                    if (!hit.isNullOrBlank()) return hit
                }
            }
            pos = boxEnd
        }
        return null
    }

    private fun readFreeformLyricAtom(raf: RandomAccessFile, start: Long, end: Long): String? {
        var pos = start
        val header = ByteArray(8)
        var nameMatches = false
        var dataText: String? = null
        while (pos + 8 <= end) {
            raf.seek(pos)
            if (raf.read(header) != 8) break
            val size = ((header[0].toLong() and 0xFF) shl 24) or
                ((header[1].toLong() and 0xFF) shl 16) or
                ((header[2].toLong() and 0xFF) shl 8) or
                (header[3].toLong() and 0xFF)
            if (size < 8 || pos + size > end) break
            val type = String(header, 4, 4, StandardCharsets.ISO_8859_1)
            val payloadStart = pos + 8
            val payloadLen = (size - 8).toInt()
            if (type == "name" && payloadLen > 4 && payloadLen <= 256) {
                raf.seek(payloadStart + 4)
                val buf = ByteArray(payloadLen - 4)
                raf.readFully(buf)
                val name = String(buf, StandardCharsets.UTF_8).trim().lowercase()
                if (name in LYRIC_FREEFORM_NAMES) nameMatches = true
            } else if (type == "data" && payloadLen > 8 && payloadLen <= 2 * 1024 * 1024) {
                dataText = decodeDataAtom(raf, payloadStart, payloadLen)
            }
            pos += size
        }
        return if (nameMatches) dataText else null
    }

    private fun readIlstDataText(raf: RandomAccessFile, start: Long, end: Long): String? {
        var pos = start
        val header = ByteArray(8)
        while (pos + 8 <= end) {
            raf.seek(pos)
            if (raf.read(header) != 8) break
            val size = ((header[0].toLong() and 0xFF) shl 24) or
                ((header[1].toLong() and 0xFF) shl 16) or
                ((header[2].toLong() and 0xFF) shl 8) or
                (header[3].toLong() and 0xFF)
            if (size < 8 || pos + size > end) break
            val type = String(header, 4, 4, StandardCharsets.ISO_8859_1)
            val payloadLen = (size - 8).toInt()
            if (type == "data" && payloadLen > 8 && payloadLen <= 2 * 1024 * 1024) {
                val decoded = decodeDataAtom(raf, pos + 8, payloadLen)
                if (!decoded.isNullOrBlank()) return decoded
            }
            pos += size
        }
        return null
    }

    private fun decodeDataAtom(raf: RandomAccessFile, payloadStart: Long, payloadLen: Int): String? {
        raf.seek(payloadStart)
        val typeIndicator = raf.readInt()
        raf.readInt() // locale
        val textLen = payloadLen - 8
        if (textLen <= 0) return null
        val bytes = ByteArray(textLen)
        raf.readFully(bytes)
        val charset = when (typeIndicator and 0xFF) {
            2 -> StandardCharsets.UTF_16BE
            else -> StandardCharsets.UTF_8
        }
        return String(bytes, charset).trim('\u0000', ' ', '\t')
    }

    private fun normalizeLyricsLineEndings(raw: String): String =
        if (raw.contains('\r')) raw.replace("\r\n", "\n").replace('\r', '\n') else raw

    fun edit(file: File, original: AudioTagDocument, draft: AudioTagDocument) {
        val audio = AudioFileIO.read(file)
        val tag = audio.tagOrCreateAndSetDefault
        for (field in AudioTagField.entries) {
            if (draft[field] == original[field]) continue
            require(field.accepts(draft[field])) { "INVALID_TRACK_NUMBER" }
            if (draft[field].isEmpty()) tag.deleteField(field.key) else tag.setField(field.key, draft[field])
        }
        if (draft.cover != original.cover) {
            tag.deleteArtworkField()
            draft.cover?.let { cover ->
                tag.setField(AndroidArtwork().apply {
                    binaryData = cover.bytes; mimeType = cover.mime; pictureType = 3; description = ""
                    width = cover.width; height = cover.height
                })
            }
        }
        audio.commit()
        val saved = read(file)
        // Never publish a file if the container could not represent an edited field.
        for (field in AudioTagField.entries) if (draft[field] != original[field]) {
            check(saved[field] == draft[field]) { "TAG_VERIFICATION_FAILED:$field" }
        }
        if (draft.cover != original.cover) check(saved.cover == draft.cover) { "COVER_VERIFICATION_FAILED" }
    }
}
