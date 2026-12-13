package com.naeemhashmi.pdfeditor.core.speech

import java.io.File
import java.io.RandomAccessFile

/** Concatenate PCM data, never concatenate complete RIFF files or load an audiobook into RAM. */
internal object WavAudio {
    private data class Part(val file: File,val format: ByteArray,val offset: Long,val bytes: Long)
    private fun part(file: File): Part = RandomAccessFile(file,"r").use { input ->
        fun tag() = ByteArray(4).also { input.readFully(it) }.toString(Charsets.US_ASCII)
        fun uint() = Integer.toUnsignedLong(Integer.reverseBytes(input.readInt()))
        require(tag() == "RIFF") { "The speech engine did not create a WAV file." }
        uint();require(tag() == "WAVE") { "Unsupported speech audio format." }
        var format: ByteArray? = null
        var offset = -1L;var bytes = 0L
        while (input.filePointer+8 <= input.length()) {
            val name = tag();val size = uint();val start = input.filePointer
            require(start+size <= input.length()) { "The speech engine returned incomplete audio." }
            if (name == "fmt ") { require(size in 16..4096);format = ByteArray(size.toInt()).also { input.readFully(it) } }
            if (name == "data") { require(offset < 0);offset = start;bytes = size }
            input.seek(start+size+(size%2))
        }
        val fmt = requireNotNull(format) { "Missing speech audio format." }
        fun short(at: Int) = (fmt[at].toInt() and 255) or ((fmt[at+1].toInt() and 255) shl 8)
        require(short(0) in setOf(1,3)) { "This engine's WAV encoding cannot be exported. Choose another voice." }
        require(short(2) in 1..8 && short(14) in setOf(8,16,24,32) && short(12) == short(2)*short(14)/8 && (short(0) != 3 || short(14) == 32)) { "Unsupported speech audio properties." }
        fun uint(at: Int) = (0..3).fold(0L) { value,i -> value or ((fmt[at+i].toLong() and 255L) shl (8*i)) }
        require(uint(4) in 8000..192000 && uint(8) == uint(4)*short(12)) { "Invalid speech audio sample rate." }
        require(offset >= 0 && bytes > 0 && bytes%short(12) == 0L) { "The speech engine returned empty or incomplete audio." }
        Part(file,fmt,offset,bytes)
    }
    fun audioFormat(file: File): ByteArray = part(file).format.copyOf()
    fun merge(files: List<File>,output: File,checkCancelled: () -> Unit = {}) {
        require(files.isNotEmpty()) { "No speech audio was produced." }
        val parts = files.map(::part)
        val format = parts.first().format
        require(parts.all { it.format.contentEquals(format) }) { "The speech engine changed audio format during export. Retry with one voice." }
        val dataBytes = parts.sumOf { it.bytes }
        val riffBytes = 4L+8+format.size+(format.size%2)+8+dataBytes+(dataBytes%2)
        require(riffBytes <= 0xffffffffL) { "This audio is too long for one WAV file. Export fewer pages." }
        output.parentFile?.mkdirs()
        val temp = File.createTempFile("audio-",".tmp",output.parentFile)
        try {
            RandomAccessFile(temp,"rw").use { target ->
                fun tag(value: String) { target.write(value.toByteArray(Charsets.US_ASCII)) }
                fun uint(value: Long) { target.writeInt(Integer.reverseBytes(value.toInt())) }
                tag("RIFF");uint(riffBytes);tag("WAVE");tag("fmt ");uint(format.size.toLong());target.write(format);if (format.size%2 != 0) target.write(0)
                tag("data");uint(dataBytes)
                val buffer = ByteArray(65536)
                parts.forEach { p -> RandomAccessFile(p.file,"r").use { source ->
                    source.seek(p.offset);var left = p.bytes
                    while (left > 0) { checkCancelled();val count = source.read(buffer,0,minOf(buffer.size.toLong(),left).toInt());check(count > 0);target.write(buffer,0,count);left -= count }
                } }
                if (dataBytes%2 != 0L) target.write(0)
                target.fd.sync()
            }
            check(temp.renameTo(output)) { "Couldn't save exported speech." }
        } finally { temp.delete() }
    }
}
