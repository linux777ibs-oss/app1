package com.ceu.arquivos

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.OpenableColumns
import android.text.Html
import android.webkit.MimeTypeMap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class Place(val label: String, val dir: File)

class AppVM(app: Application) : AndroidViewModel(app) {
    private val ctx: Context = app.applicationContext
    private val prefs = ctx.getSharedPreferences("ceu_prefs", Context.MODE_PRIVATE)
    private val notesDir = File(ctx.filesDir, "notas")

    // ───────── navegação e permissão ─────────
    var tab by mutableStateOf(Tab.Files)
        private set
    var hasAccess by mutableStateOf(false)
        private set

    // ───────── configurações ─────────
    var settings by mutableStateOf(readSettings())
        private set

    // ───────── camadas (menus, janelas, avisos) ─────────
    var sheet by mutableStateOf<SheetState?>(null)
    var prompt by mutableStateOf<PromptState?>(null)
    var busy by mutableStateOf<String?>(null)
    var toastMsg by mutableStateOf<String?>(null)
        private set
    var toastId by mutableIntStateOf(0)
        private set
    var picker by mutableStateOf<File?>(null)

    // ───────── árvore de pastas ─────────
    var root by mutableStateOf<File?>(null)
        private set
    val cache = mutableStateMapOf<String, List<Node>>()
    val expanded = mutableStateListOf<String>()
    var savedRoot by mutableStateOf<String?>(prefs.getString("last_root", null))
        private set

    // ───────── seleção / copiar / recortar / colar ─────────
    var sel by mutableStateOf<Set<String>>(emptySet())
        private set
    val selMode: Boolean get() = sel.isNotEmpty()
    var clipMode by mutableStateOf<String?>(null)
        private set
    var clip by mutableStateOf<List<File>>(emptyList())
        private set
    var forcedTarget by mutableStateOf<String?>(null)
        private set

    // ───────── busca ─────────
    var searchOpen by mutableStateOf(false)
        private set
    var query by mutableStateOf("")
        private set
    var results by mutableStateOf<List<Node>?>(null)
        private set
    private var indexed: List<Node>? = null
    private var searchJob: Job? = null

    // ───────── notas ─────────
    var notes by mutableStateOf<List<Node>>(emptyList())
        private set

    // ───────── mídia, editor, leitor do blog ─────────
    var feed by mutableStateOf<FeedState?>(null)
    var doc by mutableStateOf<Node?>(null)
        private set
    var docDirty by mutableStateOf(false)
    var docTextProvider: (() -> String)? = null
    var download by mutableStateOf<DownloadReq?>(null)
    var reader by mutableStateOf<Post?>(null)
    val tts = Tts(ctx, { settings.rate }, { toast(it) })

    var posts by mutableStateOf<List<Post>>(emptyList())
        private set
    var blogState by mutableStateOf("idle")
        private set
    var blogQuery by mutableStateOf("")
    private var blogStarted = false
    private val blogUrl = "https://aplicativoibs.blogspot.com"

    init {
        notesDir.mkdirs()
        loadNotes()
        refreshAccess()
    }

    override fun onCleared() {
        tts.shutdown()
        PlayerHub.release()
        super.onCleared()
    }

    // ═════════════ utilidades ═════════════
    fun toast(m: String) {
        toastMsg = m
        toastId++
    }

    fun clearToast(id: Int) {
        if (toastId == id) toastMsg = null
    }

    fun showSheet(title: String, actions: List<SheetAction>) {
        sheet = SheetState(title, actions)
    }

    /** Escolhe em qual pasta o "Colar" vai colocar os itens. */
    fun chooseTarget() {
        val r = root ?: return
        val acts = ArrayList<SheetAction>()
        acts.add(SheetAction(r.name.ifEmpty { "Pasta principal" } + " (pasta principal)") { setTarget("root") })
        val vis = expanded.filter { isVisible(it) }.takeLast(8)
        for (p in vis) acts.add(SheetAction(File(p).name) { setTarget(p) })
        showSheet("Colar em…", acts)
    }

    fun openPrompt(title: String, value: String, onOk: (String) -> Unit) {
        prompt = PromptState(title, value, onOk)
    }

    private fun readSettings() = Settings(
        loop = prefs.getBoolean("loop", true),
        autoplay = prefs.getBoolean("autoplay", true),
        wrap = prefs.getBoolean("wrap", true),
        rate = prefs.getFloat("rate", 1f)
    )

    fun updateSettings(s: Settings) {
        settings = s
        prefs.edit()
            .putBoolean("loop", s.loop)
            .putBoolean("autoplay", s.autoplay)
            .putBoolean("wrap", s.wrap)
            .putFloat("rate", s.rate)
            .apply()
    }

    // ═════════════ permissão de acesso aos arquivos ═════════════
    private fun checkAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= 30) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }

    fun refreshAccess() {
        hasAccess = checkAccess()
        if (hasAccess && root == null) {
            val s = savedRoot
            if (s != null) {
                val f = File(s)
                if (f.isDirectory) openRoot(f, persist = false)
            }
        }
    }

    // ═════════════ navegação ═════════════
    fun setTab(t: Tab) {
        tab = t
        if (selMode) clearSel()
        if (t != Tab.Files && searchOpen) toggleSearch(false)
        if (t == Tab.Notes) loadNotes()
        if (t == Tab.App) startBlog()
    }

    fun canGoBack(): Boolean =
        prompt != null || sheet != null || picker != null || doc != null || feed != null || reader != null ||
            selMode || tab != Tab.Files || searchOpen || visibleOpenFolder() != null

    fun goBack() {
        when {
            prompt != null -> prompt = null
            sheet != null -> sheet = null
            picker != null -> picker = null
            doc != null -> closeDoc()
            feed != null -> feed = null
            reader != null -> reader = null
            selMode -> clearSel()
            tab != Tab.Files -> setTab(Tab.Files)
            searchOpen -> toggleSearch(false)
            else -> {
                val v = visibleOpenFolder()
                if (v != null) collapse(v)
            }
        }
    }

    // ═════════════ pasta principal e árvore ═════════════
    fun places(): List<Place> {
        val out = ArrayList<Place>()
        val intDir = Environment.getExternalStorageDirectory()
        out.add(Place("Armazenamento interno", intDir))
        for (f in ctx.getExternalFilesDirs(null)) {
            if (f == null) continue
            val p = f.absolutePath
            val i = p.indexOf("/Android/data")
            if (i > 0) {
                val r = File(p.substring(0, i))
                if (r.absolutePath != intDir.absolutePath && r.exists()) out.add(Place("Cartão de memória", r))
            }
        }
        @Suppress("DEPRECATION")
        val quick = listOf(
            Environment.DIRECTORY_DOWNLOADS to "Downloads",
            Environment.DIRECTORY_DCIM to "Câmera (DCIM)",
            Environment.DIRECTORY_PICTURES to "Imagens",
            Environment.DIRECTORY_MUSIC to "Músicas",
            Environment.DIRECTORY_MOVIES to "Vídeos",
            Environment.DIRECTORY_DOCUMENTS to "Documentos"
        )
        for ((d, label) in quick) {
            @Suppress("DEPRECATION")
            val f = Environment.getExternalStoragePublicDirectory(d)
            if (f != null && f.isDirectory) out.add(Place(label, f))
        }
        return out
    }

    fun pickRootMenu() {
        val acts = ArrayList<SheetAction>()
        for (p in places()) acts.add(SheetAction(p.label) { openRoot(p.dir) })
        acts.add(SheetAction("Escolher outra pasta…") { picker = Environment.getExternalStorageDirectory() })
        showSheet("Selecionar pasta", acts)
    }

    fun openRoot(dir: File, persist: Boolean = true) {
        if (persist) {
            prefs.edit().putString("last_root", dir.absolutePath).apply()
            savedRoot = dir.absolutePath
        }
        root = dir
        indexed = null
        results = null
        clearSel()
        clip = emptyList()
        clipMode = null
        forcedTarget = null
        cache.clear()
        expanded.clear()
        tab = Tab.Files
        viewModelScope.launch {
            if (!loadDir(dir)) toast("Erro ao ler a pasta")
        }
    }

    fun forgetSaved() {
        prefs.edit().remove("last_root").apply()
        savedRoot = null
        toast("Pasta esquecida")
    }

    private suspend fun loadDir(dir: File): Boolean =
        try {
            val list = withContext(Dispatchers.IO) { Fs.list(dir) }
            cache[dir.absolutePath] = list
            true
        } catch (e: Exception) {
            false
        }

    fun toggleFolder(node: Node) {
        val p = node.path
        if (expanded.contains(p)) {
            collapse(p)
            return
        }
        if (cache.containsKey(p)) {
            expanded.add(p)
            forcedTarget = null
            return
        }
        viewModelScope.launch {
            if (loadDir(node.file)) {
                if (!expanded.contains(p)) expanded.add(p)
                forcedTarget = null
            } else toast("Não foi possível abrir a pasta")
        }
    }

    fun collapse(path: String) {
        expanded.remove(path)
        forcedTarget = null
    }

    private fun isVisible(path: String): Boolean {
        val r = root ?: return false
        var cur = File(path).parentFile
        while (cur != null && cur.absolutePath != r.absolutePath) {
            if (!expanded.contains(cur.absolutePath)) return false
            cur = cur.parentFile
        }
        return cur != null
    }

    fun visibleOpenFolder(): String? {
        for (i in expanded.indices.reversed()) {
            if (isVisible(expanded[i])) return expanded[i]
        }
        return null
    }

    fun currentTarget(): File? {
        val r = root ?: return null
        val f = forcedTarget
        if (f == "root") return r
        if (f != null && expanded.contains(f) && isVisible(f)) return File(f)
        val v = visibleOpenFolder()
        return if (v != null) File(v) else r
    }

    fun setTarget(t: String?) {
        forcedTarget = t
    }

    suspend fun refreshTree() {
        val r = root ?: return
        indexed = null
        val open = expanded.toList()
        val fresh = HashMap<String, List<Node>>()
        withContext(Dispatchers.IO) {
            try {
                fresh[r.absolutePath] = Fs.list(r)
            } catch (e: Exception) {
            }
            for (p in open) {
                try {
                    fresh[p] = Fs.list(File(p))
                } catch (e: Exception) {
                }
            }
        }
        cache.clear()
        cache.putAll(fresh)
        expanded.removeAll { !fresh.containsKey(it) }
        sel = sel.filter { File(it).exists() }.toSet()
        if (searchOpen && query.isNotBlank()) runSearch()
    }

    fun refreshClick() {
        viewModelScope.launch {
            refreshTree()
            toast("Atualizado")
        }
    }

    // ═════════════ seleção ═════════════
    fun startSel(n: Node) {
        sel = sel + n.path
    }

    fun toggleSel(n: Node) {
        sel = if (sel.contains(n.path)) sel - n.path else sel + n.path
    }

    fun clearSel() {
        if (sel.isNotEmpty()) sel = emptySet()
    }

    fun selectAllHere() {
        val dir = visibleOpenFolder() ?: root?.absolutePath ?: return
        val list = cache[dir] ?: return
        sel = sel + list.map { it.path }
    }

    private fun selFiles(): List<File> {
        val all = sel.map { File(it) }
        return all.filter { f ->
            all.none { o -> o != f && o.isDirectory && f.absolutePath.startsWith(o.absolutePath + "/") }
        }
    }

    fun doClip(mode: String) {
        val items = selFiles()
        if (items.isEmpty()) return
        clipMode = mode
        clip = items
        toast((if (mode == "copy") "Copiado: " else "Recortado: ") + items.size + (if (items.size == 1) " item" else " itens"))
        clearSel()
        forcedTarget = null
    }

    fun clearClip() {
        clip = emptyList()
        clipMode = null
    }

    fun doPaste() {
        if (busy != null || clip.isEmpty()) return
        val dest = currentTarget() ?: return
        val items = clip
        val cut = clipMode == "cut"
        viewModelScope.launch {
            var done = 0
            var skipped = 0
            var err: String? = null
            busy = ""
            try {
                withContext(Dispatchers.IO) {
                    for ((i, f) in items.withIndex()) {
                        busy = (if (cut) "Movendo " else "Copiando ") + (i + 1) + " de " + items.size + "\n" + f.name
                        if (!f.exists()) {
                            skipped++
                            continue
                        }
                        if (f.isDirectory && Fs.isInside(f, dest)) {
                            skipped++
                            continue
                        }
                        if (cut && f.parentFile?.canonicalPath == dest.canonicalPath) {
                            skipped++
                            continue
                        }
                        val name = Fs.uniqueName(dest, f.name)
                        if (cut) Fs.move(f, dest, name) else Fs.copy(f, dest, name)
                        done++
                    }
                }
            } catch (e: Exception) {
                err = e.message ?: "erro desconhecido"
            }
            busy = null
            if (cut && err == null) clearClip()
            refreshTree()
            if (err != null) toast("Erro: $err")
            else if (done == 0 && skipped > 0) toast("Nada a fazer: o item já está nessa pasta")
            else toast((if (cut) "Movido: " else "Colado: ") + done + (if (done == 1) " item" else " itens") +
                (if (skipped > 0) " ($skipped ignorado)" else ""))
        }
    }

    fun askDelete() {
        val items = selFiles()
        if (items.isEmpty()) return
        val title = if (items.size == 1) "Excluir \"${items[0].name}\"? Não dá para desfazer."
        else "Excluir ${items.size} itens? Não dá para desfazer."
        showSheet(title, listOf(SheetAction("Excluir", red = true) { doDelete(items) }))
    }

    private fun doDelete(items: List<File>) {
        if (busy != null) return
        viewModelScope.launch {
            var ok = 0
            var err: String? = null
            busy = ""
            try {
                withContext(Dispatchers.IO) {
                    for (f in items) {
                        busy = "Excluindo " + (ok + 1) + " de " + items.size + "\n" + f.name
                        Fs.delete(f)
                        ok++
                    }
                }
            } catch (e: Exception) {
                err = e.message ?: "erro desconhecido"
            }
            clip = clip.filter { c -> items.none { it == c } }
            busy = null
            clearSel()
            refreshTree()
            if (err != null) toast("Erro ao excluir: $err")
            else toast(if (ok == 1) "Item excluído" else "$ok itens excluídos")
        }
    }

    fun askRename() {
        val items = selFiles()
        if (items.size != 1) return
        val f = items[0]
        openPrompt("Renomear", f.name) { name ->
            if (name == f.name) return@openPrompt
            if (Fs.badName(name)) {
                toast("Nome inválido")
                return@openPrompt
            }
            if (File(f.parentFile, name).exists()) {
                toast("Já existe um item com esse nome")
                return@openPrompt
            }
            viewModelScope.launch {
                busy = "Renomeando…"
                var err: String? = null
                try {
                    withContext(Dispatchers.IO) { Fs.rename(f, name) }
                } catch (e: Exception) {
                    err = e.message ?: "erro"
                }
                busy = null
                clearSel()
                refreshTree()
                toast(if (err != null) "Erro: $err" else "Renomeado")
            }
        }
    }

    fun newFolder() {
        val t = currentTarget() ?: return
        openPrompt("Nova pasta em " + t.name, "Nova pasta") { name ->
            if (Fs.badName(name)) {
                toast("Nome inválido")
                return@openPrompt
            }
            if (File(t, name).exists()) {
                toast("Já existe um item com esse nome")
                return@openPrompt
            }
            viewModelScope.launch {
                val ok = withContext(Dispatchers.IO) { File(t, name).mkdir() }
                if (ok) {
                    refreshTree()
                    toast("Pasta criada")
                } else toast("Não foi possível criar a pasta")
            }
        }
    }

    fun newDiskFile() {
        val t = currentTarget() ?: return
        openPrompt("Novo arquivo em " + t.name, "novo.txt") { name0 ->
            val name = if (name0.contains('.')) name0 else "$name0.txt"
            if (Fs.badName(name)) {
                toast("Nome inválido")
                return@openPrompt
            }
            if (File(t, name).exists()) {
                toast("Já existe um item com esse nome")
                return@openPrompt
            }
            viewModelScope.launch {
                val ok = try {
                    withContext(Dispatchers.IO) { File(t, name).createNewFile() }
                } catch (e: IOException) {
                    false
                }
                if (ok) {
                    refreshTree()
                    toast("Arquivo criado")
                } else toast("Não foi possível criar o arquivo")
            }
        }
    }

    fun selMore() {
        val items = selFiles()
        val a = ArrayList<SheetAction>()
        if (items.size == 1) a.add(SheetAction("Renomear") { askRename() })
        a.add(SheetAction("Selecionar tudo desta pasta") { selectAllHere() })
        val fls = items.filter { !it.isDirectory }
        if (fls.size == 1) a.add(SheetAction("Abrir com…") { openExternally(nodeOf(fls[0])) })
        if (fls.size == 1) a.add(SheetAction("Baixar cópia") { requestDownload(nodeOf(fls[0]), null) })
        a.add(SheetAction("Cancelar seleção") { clearSel() })
        showSheet("", a)
    }

    // ═════════════ busca ═════════════
    fun toggleSearch(show: Boolean) {
        searchOpen = show
        if (!show) {
            query = ""
            results = null
            searchJob?.cancel()
        }
    }

    fun onQuery(q: String) {
        query = q
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(180)
            runSearch()
        }
    }

    private suspend fun runSearch() {
        val q = query.trim().lowercase()
        if (q.isEmpty()) {
            results = null
            return
        }
        val r = root
        val all: List<Node> = indexed ?: withContext(Dispatchers.IO) {
            if (r != null) Fs.walk(r) else emptyList<Node>()
        }
        indexed = all
        if (query.trim().lowercase() != q) return
        results = (notes + all).filter { it.name.lowercase().contains(q) }.take(240)
    }

    // ═════════════ abrir itens ═════════════
    fun openNode(n: Node, mediaList: List<Node>) {
        when {
            n.isMedia -> {
                val list = if (mediaList.contains(n)) mediaList else listOf(n)
                tts.stop()
                feed = FeedState(list, list.indexOf(n))
            }
            n.kind == Kind.Text || n.kind == Kind.Pdf || n.kind == Kind.Web -> openDoc(n)
            else -> openExternally(n)
        }
    }

    fun nodeMenu(n: Node) {
        val a = ArrayList<SheetAction>()
        a.add(SheetAction("Abrir com…") { openExternally(n) })
        a.add(SheetAction("Baixar cópia") { requestDownload(n, null) })
        if (n.local) {
            a.add(SheetAction("Renomear") { renameNote(n) })
            a.add(SheetAction("Excluir", red = true) { deleteNote(n) })
        }
        showSheet(n.name, a)
    }

    fun openExternally(n: Node) {
        try {
            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", n.file)
            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(n.file.extension.lowercase()) ?: "*/*"
            val i = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(i)
        } catch (e: Exception) {
            toast("Nenhum app para abrir este arquivo")
        }
    }

    fun requestDownload(n: Node, text: String?) {
        download = DownloadReq(n, text)
    }

    fun writeDownload(req: DownloadReq, uri: Uri) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val out = ctx.contentResolver.openOutputStream(uri) ?: throw IOException("Sem acesso ao destino")
                    out.use { o ->
                        val t = req.text
                        if (t != null) o.write(t.toByteArray(Charsets.UTF_8))
                        else req.node.file.inputStream().use { it.copyTo(o) }
                    }
                }
                toast("Cópia salva")
            } catch (e: Exception) {
                toast("Erro: " + (e.message ?: ""))
            }
        }
    }

    // ═════════════ notas ═════════════
    fun loadNotes() {
        val arr = notesDir.listFiles()
        val files = (arr?.filter { it.isFile } ?: emptyList())
        notes = files
            .sortedWith(Comparator<File> { a, b -> Fs.naturalCmp(Fs.sortKey(a.name), Fs.sortKey(b.name)) })
            .map { Node(it, Kind.Text, true) }
    }

    fun createNote(name0: String, content: String, open: Boolean) {
        var name = name0.trim()
        if (!name.contains('.')) name += ".txt"
        if (Fs.badName(name)) {
            toast("Nome inválido")
            return
        }
        val f = File(notesDir, Fs.uniqueName(notesDir, name))
        try {
            f.writeText(content)
        } catch (e: Exception) {
            toast("Erro: " + (e.message ?: ""))
            return
        }
        loadNotes()
        if (open) openDoc(Node(f, Kind.Text, true))
    }

    fun newNote() {
        openPrompt("Nova nota", "nova nota.txt") { name -> createNote(name, "", true) }
    }

    fun renameNote(n: Node) {
        openPrompt("Renomear", n.name) { name0 ->
            var name = name0
            if (!name.contains('.')) name += ".txt"
            if (Fs.badName(name)) {
                toast("Nome inválido")
                return@openPrompt
            }
            if (name == n.name) return@openPrompt
            if (File(notesDir, name).exists()) {
                toast("Já existe uma nota com esse nome")
                return@openPrompt
            }
            val nf = File(notesDir, name)
            if (n.file.renameTo(nf)) {
                if (doc?.path == n.path) doc = Node(nf, Kind.Text, true)
                loadNotes()
                toast("Renomeado")
            } else toast("Não foi possível renomear")
        }
    }

    fun deleteNote(n: Node) {
        showSheet(
            "Excluir \"${n.name}\"?",
            listOf(SheetAction("Excluir", red = true) {
                n.file.delete()
                loadNotes()
                toast("Nota excluída")
            })
        )
    }

    fun importText(uri: Uri) {
        viewModelScope.launch {
            try {
                var name = "importado.txt"
                val text = withContext(Dispatchers.IO) {
                    ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) {
                            val s = c.getString(0)
                            if (!s.isNullOrBlank()) name = s
                        }
                    }
                    val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IOException("Não foi possível ler o arquivo")
                    Fs.decode(bytes)
                }
                createNote(name, text, false)
                toast("Arquivo importado em Notas")
            } catch (e: Exception) {
                toast("Erro ao importar: " + (e.message ?: ""))
            }
        }
    }

    // ═════════════ editor / visualizador ═════════════
    fun openDoc(n: Node) {
        tts.stop()
        docDirty = false
        docTextProvider = null
        doc = n
    }

    fun saveDoc(silent: Boolean = false): Boolean {
        val n = doc ?: return false
        if (n.kind != Kind.Text) return false
        val text = docTextProvider?.invoke() ?: return false
        return try {
            n.file.writeText(text)
            docDirty = false
            if (!silent) toast(if (n.local) "Salvo" else "Salvo no disco")
            true
        } catch (e: Exception) {
            toast("Erro ao salvar: " + (e.message ?: ""))
            false
        }
    }

    fun closeDoc() {
        tts.stop()
        val n = doc ?: return
        if (n.kind == Kind.Text && docDirty) {
            if (n.local) {
                saveDoc(true)
            } else {
                showSheet(
                    "Salvar alterações no disco?",
                    listOf(
                        SheetAction("Salvar") {
                            saveDoc(true)
                            finishDoc()
                        },
                        SheetAction("Descartar", red = true) { finishDoc() }
                    )
                )
                return
            }
        }
        finishDoc()
    }

    private fun finishDoc() {
        val wasLocal = doc?.local == true
        doc = null
        docDirty = false
        docTextProvider = null
        if (wasLocal) loadNotes()
    }

    // ═════════════ aba App (artigos do blog) ═════════════
    fun startBlog() {
        if (blogStarted) return
        blogStarted = true
        fetchPosts()
    }

    fun fetchPosts() {
        viewModelScope.launch {
            if (posts.isEmpty()) {
                val c = withContext(Dispatchers.IO) { readBlogCache() }
                if (c.isNotEmpty()) posts = c
            }
            blogState = if (posts.isEmpty()) "loading" else "idle"
            try {
                val list = withContext(Dispatchers.IO) {
                    parseFeed(httpGet("$blogUrl/feeds/posts/default?max-results=150&alt=json"))
                }
                posts = list
                blogState = "idle"
                withContext(Dispatchers.IO) { writeBlogCache(list) }
            } catch (e: Exception) {
                if (posts.isEmpty()) blogState = "error"
            }
        }
    }

    private fun httpGet(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 25000
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) Ceu")
        try {
            if (c.responseCode !in 200..299) throw IOException("HTTP " + c.responseCode)
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private val rxSkip = Regex("<(script|style|noscript)[^>]*>.*?</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val rxTag = Regex("<[^>]+>")
    private val rxWs = Regex("\\s+")
    private val rxMeta = Regex("<meta[^>]+name=[\"']description[\"'][^>]*>", RegexOption.IGNORE_CASE)
    private val rxContent = Regex("content=[\"']([^\"']*)[\"']", RegexOption.IGNORE_CASE)
    private val rxTitle = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

    private fun decodeEntities(s: String): String =
        Html.fromHtml(s, Html.FROM_HTML_MODE_LEGACY).toString().replace(' ', ' ').trim()

    private fun describe(html: String): String {
        val meta = rxMeta.find(html)
        if (meta != null) {
            val c = rxContent.find(meta.value)
            if (c != null && c.groupValues[1].isNotBlank()) return decodeEntities(c.groupValues[1]).take(160)
        }
        val s = rxSkip.replace(html, " ")
        val t = rxWs.replace(rxTag.replace(s, " "), " ").trim().take(400)
        return decodeEntities(t).take(140)
    }

    private fun parseFeed(text: String): List<Post> {
        val feedObj = JSONObject(text).optJSONObject("feed") ?: return emptyList()
        val es = feedObj.optJSONArray("entry") ?: return emptyList()
        val out = ArrayList<Post>()
        for (i in 0 until es.length()) {
            val e = es.getJSONObject(i)
            val html = e.optJSONObject("content")?.optString("\$t")
                ?: e.optJSONObject("summary")?.optString("\$t")
                ?: ""
            var title = e.optJSONObject("title")?.optString("\$t")?.trim() ?: ""
            if (title.isEmpty()) {
                val m = rxTitle.find(html)
                if (m != null) title = decodeEntities(m.groupValues[1])
            }
            if (title.isEmpty()) title = "Sem título"
            var link = ""
            val ls = e.optJSONArray("link")
            if (ls != null) {
                for (k in 0 until ls.length()) {
                    val l = ls.getJSONObject(k)
                    if (l.optString("rel") == "alternate") link = l.optString("href")
                }
            }
            val date = (e.optJSONObject("published")?.optString("\$t") ?: "").take(10)
            out.add(Post(title, describe(html), date, html, link))
        }
        return out
    }

    private fun readBlogCache(): List<Post> =
        try {
            val f = File(ctx.cacheDir, "ibs_posts.json")
            if (!f.exists()) emptyList() else {
                val arr = JSONArray(f.readText())
                val out = ArrayList<Post>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    out.add(Post(o.optString("t"), o.optString("d"), o.optString("date"), o.optString("html"), o.optString("link")))
                }
                out
            }
        } catch (e: Exception) {
            emptyList()
        }

    private fun writeBlogCache(list: List<Post>) {
        try {
            val arr = JSONArray()
            for (p in list) {
                arr.put(
                    JSONObject()
                        .put("t", p.title).put("d", p.desc).put("date", p.date)
                        .put("html", p.html).put("link", p.link)
                )
            }
            File(ctx.cacheDir, "ibs_posts.json").writeText(arr.toString())
        } catch (e: Exception) {
        }
    }
}
