package com.ceu.arquivos

import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.text.Normalizer

/** Operações de disco (copiar, mover, apagar...). Sempre chamar fora da thread principal. */
object Fs {
    private val marks = Regex("\\p{M}+")

    fun sortKey(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(marks, "").lowercase()

    /** Ordem natural: "foto 2" vem antes de "foto 10". */
    fun naturalCmp(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            val ca = a[i]
            val cb = b[j]
            if (ca.isDigit() && cb.isDigit()) {
                var ei = i
                while (ei < a.length && a[ei].isDigit()) ei++
                var ej = j
                while (ej < b.length && b[ej].isDigit()) ej++
                val na = a.substring(i, ei).trimStart('0')
                val nb = b.substring(j, ej).trimStart('0')
                if (na.length != nb.length) return na.length - nb.length
                val c = na.compareTo(nb)
                if (c != 0) return c
                i = ei
                j = ej
            } else {
                val c = ca.compareTo(cb)
                if (c != 0) return c
                i++
                j++
            }
        }
        return (a.length - i) - (b.length - j)
    }

    private val byKey = Comparator<Pair<File, String>> { x, y -> naturalCmp(x.second, y.second) }

    /** Pastas primeiro, depois arquivos; arquivos ocultos (que começam com ponto) ficam de fora. */
    fun list(dir: File): List<Node> {
        val arr = dir.listFiles() ?: throw IOException("Sem acesso à pasta")
        val dirs = ArrayList<Pair<File, String>>()
        val fls = ArrayList<Pair<File, String>>()
        for (f in arr) {
            if (f.name.startsWith(".")) continue
            val p = Pair(f, sortKey(f.name))
            if (f.isDirectory) dirs.add(p) else fls.add(p)
        }
        dirs.sortWith(byKey)
        fls.sortWith(byKey)
        val out = ArrayList<Node>(dirs.size + fls.size)
        for (p in dirs) out.add(Node(p.first, Kind.Folder))
        for (p in fls) out.add(Node(p.first, kindOf(p.first.name)))
        return out
    }

    /** Todos os arquivos abaixo de uma pasta (para a busca). */
    fun walk(root: File, limit: Int = 6000): List<Node> {
        val out = ArrayList<Node>()
        fun rec(d: File, depth: Int) {
            if (out.size > limit || depth > 25) return
            val arr = d.listFiles() ?: return
            for (f in arr) {
                if (out.size > limit) return
                if (f.name.startsWith(".")) continue
                if (f.isDirectory) rec(f, depth + 1) else out.add(Node(f, kindOf(f.name)))
            }
        }
        rec(root, 0)
        return out
    }

    fun uniqueName(dir: File, name: String): String {
        if (!File(dir, name).exists()) return name
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        for (i in 2 until 1000) {
            val c = "$base ($i)$ext"
            if (!File(dir, c).exists()) return c
        }
        return "$base (${System.currentTimeMillis()})$ext"
    }

    fun badName(s: String): Boolean = s.contains('/') || s.contains('\\') || s == "." || s == ".."

    fun copy(src: File, destDir: File, name: String) {
        val dst = File(destDir, name)
        if (!src.copyRecursively(dst, overwrite = false)) throw IOException("Falha ao copiar " + src.name)
    }

    fun move(src: File, destDir: File, name: String) {
        val dst = File(destDir, name)
        if (src.renameTo(dst)) return
        // outro volume (ex.: do celular para o cartão): copia e apaga
        if (!src.copyRecursively(dst, overwrite = false)) throw IOException("Falha ao mover " + src.name)
        if (!src.deleteRecursively()) throw IOException("Copiado, mas não foi possível apagar " + src.name)
    }

    fun delete(f: File) {
        if (!f.deleteRecursively()) throw IOException("Não foi possível excluir " + f.name)
    }

    fun rename(f: File, newName: String) {
        val dst = File(f.parentFile, newName)
        if (f.renameTo(dst)) return
        if (!f.copyRecursively(dst, overwrite = false)) throw IOException("Falha ao renomear")
        f.deleteRecursively()
    }

    /** A pasta [inner] está dentro de [outer] (ou é a mesma)? */
    fun isInside(outer: File, inner: File): Boolean {
        val o = outer.canonicalPath
        val i = inner.canonicalPath
        return i == o || i.startsWith(o + "/")
    }

    /** Lê texto como UTF-8; se o arquivo for antigo (Latin-1/Windows-1252), lê nesse formato. */
    fun readText(f: File): String = decode(f.readBytes())

    fun decode(bytes: ByteArray): String {
        var start = 0
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) start = 3
        val buf = ByteBuffer.wrap(bytes, start, bytes.size - start)
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(buf)
                .toString()
        } catch (e: CharacterCodingException) {
            String(bytes, start, bytes.size - start, Charset.forName("windows-1252"))
        }
    }

    fun readSnippet(f: File, max: Int = 400): String {
        f.inputStream().bufferedReader(Charsets.UTF_8).use { r ->
            val buf = CharArray(max)
            val n = r.read(buf)
            return if (n <= 0) "" else String(buf, 0, n)
        }
    }

    /** Divide o texto em pedaços curtos para a narração. */
    fun splitText(text: String, max: Int = 180): List<String> {
        val m = Regex("[^.!?\\n]+[.!?\\n]+").findAll(text).map { it.value }.toList()
        if (m.isEmpty()) {
            val c = ArrayList<String>()
            var i = 0
            while (i < text.length) {
                c.add(text.substring(i, minOf(text.length, i + max)))
                i += max
            }
            return c
        }
        val out = ArrayList<String>()
        var cur = ""
        for (p in m) {
            if ((cur + p).length > max) {
                if (cur.isNotBlank()) out.add(cur.trim())
                cur = p
            } else cur += p
        }
        if (cur.isNotBlank()) out.add(cur.trim())
        return if (out.isEmpty()) listOf(text) else out
    }
}
