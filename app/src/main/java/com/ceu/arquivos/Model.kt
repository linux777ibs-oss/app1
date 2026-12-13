package com.ceu.arquivos

import java.io.File

enum class Kind { Image, Video, Audio, Text, Pdf, Web, Folder, Other }

enum class Tab { Files, App, Notes, Settings }

private val RX_IMAGE = Regex("\\.(png|jpe?g|gif|webp|svg|avif|bmp|heic|heif)$", RegexOption.IGNORE_CASE)
private val RX_VIDEO = Regex("\\.(mp4|webm|mov|m4v|ogv|mkv|3gp)$", RegexOption.IGNORE_CASE)
private val RX_AUDIO = Regex("\\.(mp3|wav|ogg|m4a|aac|flac|opus|amr|mid|midi)$", RegexOption.IGNORE_CASE)
private val RX_PDF = Regex("\\.pdf$", RegexOption.IGNORE_CASE)
private val RX_WEB = Regex("\\.html?$", RegexOption.IGNORE_CASE)
private val RX_TEXT = Regex(
    "\\.(txt|md|markdown|js|ts|css|json|csv|tsv|xml|log|ini|yml|yaml|srt|py|sh|kt|java|gradle|properties|sql|bat|cfg|conf)$",
    RegexOption.IGNORE_CASE
)

fun kindOf(name: String): Kind = when {
    RX_IMAGE.containsMatchIn(name) -> Kind.Image
    RX_VIDEO.containsMatchIn(name) -> Kind.Video
    RX_AUDIO.containsMatchIn(name) -> Kind.Audio
    RX_PDF.containsMatchIn(name) -> Kind.Pdf
    RX_WEB.containsMatchIn(name) -> Kind.Web
    RX_TEXT.containsMatchIn(name) -> Kind.Text
    else -> Kind.Other
}

fun kindLabel(k: Kind): String = when (k) {
    Kind.Image -> "Foto"
    Kind.Video -> "Vídeo"
    Kind.Audio -> "Música"
    Kind.Text -> "Texto"
    Kind.Pdf -> "PDF"
    Kind.Web -> "Página"
    Kind.Folder -> "Pasta"
    Kind.Other -> "Arquivo"
}

/** Um arquivo, pasta ou nota. As notas são arquivos reais guardados na pasta privada do app. */
data class Node(val file: File, val kind: Kind, val local: Boolean = false) {
    val name: String get() = file.name
    val path: String get() = file.absolutePath
    val isDir: Boolean get() = kind == Kind.Folder
    val isMedia: Boolean get() = kind == Kind.Image || kind == Kind.Video || kind == Kind.Audio
}

fun nodeOf(f: File): Node = Node(f, if (f.isDirectory) Kind.Folder else kindOf(f.name))

data class Settings(
    val loop: Boolean = true,
    val autoplay: Boolean = true,
    val wrap: Boolean = true,
    val rate: Float = 1f
)

data class FeedState(val list: List<Node>, val start: Int)

class SheetAction(val label: String, val red: Boolean = false, val fn: () -> Unit)
class SheetState(val title: String, val actions: List<SheetAction>)
class PromptState(val title: String, val value: String, val onOk: (String) -> Unit)
class DownloadReq(val node: Node, val text: String?)

data class Post(val title: String, val desc: String, val date: String, val html: String, val link: String)

/** Linhas da lista de pastas (a árvore é "achatada" em uma lista só). */
sealed interface TreeRow {
    val key: String
}

data class FolderRow(val node: Node, val level: Int, val open: Boolean, val count: Int?) : TreeRow {
    override val key: String get() = "f:" + node.path
}

data class GridRow(
    val nodes: List<Node>,
    val media: List<Node>,
    val owner: String,
    val idx: Int,
    val level: Int
) : TreeRow {
    override val key: String get() = "g:$owner:$idx"
}

data class NoteRow(val text: String, val owner: String, val level: Int) : TreeRow {
    override val key: String get() = "n:$owner"
}

/** Linha fina que fecha o bloco de uma pasta aberta. */
data class EndRow(val owner: String, val level: Int) : TreeRow {
    override val key: String get() = "e:$owner"
}

fun formatSize(b: Long): String = when {
    b < 1024 -> "$b B"
    b < 1024L * 1024 -> "${b / 1024} KB"
    b < 1024L * 1024 * 1024 -> String.format(java.util.Locale.US, "%.1f MB", b / 1048576.0)
    else -> String.format(java.util.Locale.US, "%.2f GB", b / 1073741824.0)
}
