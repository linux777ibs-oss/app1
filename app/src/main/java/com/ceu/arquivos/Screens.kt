package com.ceu.arquivos

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

// ═══════════════════════════ ARQUIVOS ═══════════════════════════

private fun chunkRows(nodes: List<Node>, media: List<Node>, owner: String, level: Int, cols: Int): List<GridRow> =
    nodes.chunked(cols).mapIndexed { i, c -> GridRow(c, media, owner, i, level) }

private fun flatten(vm: AppVM, cols: Int): List<TreeRow> {
    val r = vm.root ?: return emptyList()
    val out = ArrayList<TreeRow>()
    fun emit(dir: File, level: Int) {
        val kids = vm.cache[dir.absolutePath] ?: return
        val files = ArrayList<Node>()
        for (n in kids) {
            if (n.isDir) {
                val open = vm.expanded.contains(n.path)
                out.add(FolderRow(n, level, open, vm.cache[n.path]?.size))
                if (open) {
                    emit(n.file, level + 1)
                    out.add(EndRow(n.path, level + 1))
                }
            } else files.add(n)
        }
        if (files.isNotEmpty()) {
            out.addAll(chunkRows(files, files.filter { it.isMedia }, dir.absolutePath, level, cols))
        }
        if (kids.isEmpty() && level > 0) out.add(NoteRow("Pasta vazia", dir.absolutePath, level))
    }
    emit(r, 0)
    return out
}

@Composable
private fun CardBox(first: Boolean, last: Boolean, level: Int, content: @Composable () -> Unit) {
    val r = 22.dp
    val shape = RoundedCornerShape(
        topStart = if (first) r else 0.dp, topEnd = if (first) r else 0.dp,
        bottomStart = if (last) r else 0.dp, bottomEnd = if (last) r else 0.dp
    )
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(shape)
            .background(Col.Card).background(Color.White.copy(alpha = 0.03f * level))
    ) { content() }
}

@Composable
private fun FolderRowView(vm: AppVM, row: FolderRow) {
    val haptic = LocalHapticFeedback.current
    val node = row.node
    val selected = vm.sel.contains(node.path)
    val rot by animateFloatAsState(if (row.open) 90f else 0f, label = "chev")
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 58.dp)
                .background(if (selected) Col.AccentDim else Color.Transparent)
                .pointerInput(node) {
                    detectTapGestures(
                        onTap = { if (vm.selMode) vm.toggleSel(node) else vm.toggleFolder(node) },
                        onLongPress = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (vm.selMode) vm.toggleSel(node) else vm.startSel(node)
                        }
                    )
                }
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (vm.selMode) {
                SelCircle(selected)
                Spacer(Modifier.width(12.dp))
            }
            Ico(Ic.folder, Col.Folder, 36.dp, height = 28.8.dp)
            Spacer(Modifier.width(14.dp))
            Text(
                node.name,
                color = if (selected) Col.Accent else Col.Text,
                fontSize = 18.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (row.count != null) {
                Text(
                    row.count.toString() + (if (row.count == 1) " item" else " itens"),
                    color = Col.Muted, fontSize = 14.sp
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(Modifier.rotate(rot)) { Ico(Ic.chev, Col.Muted, 20.dp) }
        }
        if (row.open) Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x29FFFFFF)))
        else Box(Modifier.fillMaxWidth().padding(start = 66.dp).height(0.5.dp).background(Col.Line))
    }
}

@Composable
private fun GridRowView(vm: AppVM, row: GridRow, cols: Int) {
    Row(
        Modifier.fillMaxWidth()
            .padding(start = 10.dp, end = 10.dp, top = if (row.idx == 0) 10.dp else 0.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        for (n in row.nodes) Tile(vm, n, row.media, Modifier.weight(1f))
        for (i in row.nodes.size until cols) Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun InfoCard(icon: IconDef, title: String, text: String, button: String?, onClick: () -> Unit, extra: @Composable () -> Unit = {}) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(22.dp)).background(Col.Card).padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Ico(icon, Col.Muted, 58.dp)
        Spacer(Modifier.height(12.dp))
        Text(title, color = Col.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(text, color = Col.Muted, fontSize = 14.sp, textAlign = TextAlign.Center, lineHeight = 20.sp)
        if (button != null) {
            Spacer(Modifier.height(18.dp))
            Box(
                Modifier.clip(RoundedCornerShape(12.dp)).background(Col.Accent).clickable { onClick() }
                    .padding(horizontal = 24.dp, vertical = 12.dp)
            ) { Text(button, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
        }
        extra()
    }
}

@Composable
fun FilesScreen(vm: AppVM, onGrant: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val cols = maxOf(2, ((maxWidth - 52.dp + 8.dp) / 104.dp).toInt())
        val rows by remember(cols) { derivedStateOf { flatten(vm, cols) } }
        val searching = vm.searchOpen && vm.query.isNotBlank() && vm.results != null
        val found = vm.results ?: emptyList()
        val sRows = if (searching) chunkRows(found, found.filter { it.isMedia }, "busca", 0, cols) else emptyList()
        val root = vm.root

        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item(key = "hdr") {
                ScreenHeader(
                    "Arquivos",
                    when {
                        vm.selMode -> vm.sel.size.toString() + (if (vm.sel.size == 1) " selecionado" else " selecionados")
                        root != null -> "Pasta: " + root.name.ifEmpty { root.absolutePath }
                        else -> "Abra uma pasta do dispositivo"
                    }
                ) {
                    if (vm.selMode) {
                        Text(
                            "Cancelar", color = Col.Accent, fontSize = 17.sp,
                            modifier = Modifier.clickable { vm.clearSel() }.padding(8.dp)
                        )
                    } else if (root != null) {
                        RoundBtn(Ic.search) { vm.toggleSearch(!vm.searchOpen) }
                        RoundBtn(Ic.more) {
                            vm.showSheet(
                                "",
                                listOf(
                                    SheetAction("Nova pasta") { vm.newFolder() },
                                    SheetAction("Novo arquivo") { vm.newDiskFile() },
                                    SheetAction("Atualizar pasta") { vm.refreshClick() },
                                    SheetAction("Selecionar pasta…") { vm.pickRootMenu() }
                                )
                            )
                        }
                    }
                }
            }
            if (vm.searchOpen) item(key = "search") { SearchField(vm) }

            if (!vm.hasAccess) {
                item(key = "perm") {
                    InfoCard(
                        Ic.folderBig, "Permita o acesso aos arquivos",
                        "Para gerenciar suas pastas e o cartão de memória, o Android precisa da sua permissão de \"Acesso a todos os arquivos\".",
                        "Permitir acesso", onGrant
                    )
                }
            } else if (root == null) {
                item(key = "empty") {
                    val saved = vm.savedRoot
                    InfoCard(
                        Ic.folderBig, "Nenhuma pasta aberta",
                        "Escolha uma pasta do celular ou do cartão de memória para navegar, copiar, mover e ver seus arquivos.",
                        "Selecionar pasta", { vm.pickRootMenu() }
                    ) {
                        if (saved != null && File(saved).isDirectory) {
                            Spacer(Modifier.height(14.dp))
                            Text(
                                "Abrir última pasta: " + File(saved).name, color = Col.Accent, fontSize = 15.sp,
                                modifier = Modifier.clickable { vm.openRoot(File(saved)) }.padding(8.dp)
                            )
                        }
                    }
                }
            } else if (searching) {
                if (sRows.isEmpty()) {
                    item(key = "nores") {
                        CardBox(true, true, 0) {
                            Text(
                                "Nenhum resultado", color = Col.Muted, fontSize = 14.sp, textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(20.dp)
                            )
                        }
                    }
                } else {
                    itemsIndexed(sRows, key = { _, r -> r.key }) { i, r ->
                        CardBox(i == 0, i == sRows.lastIndex, 0) { GridRowView(vm, r, cols) }
                    }
                }
            } else {
                val list = rows
                if (list.isEmpty()) {
                    item(key = "loading") {
                        Text(
                            "Carregando…", color = Col.Muted, fontSize = 14.sp, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(24.dp)
                        )
                    }
                } else {
                    itemsIndexed(list, key = { _, r -> r.key }) { i, r ->
                        val level = when (r) {
                            is FolderRow -> r.level
                            is GridRow -> r.level
                            is NoteRow -> r.level
                            is EndRow -> r.level
                        }
                        CardBox(i == 0, i == list.lastIndex, level) {
                            when (r) {
                                is FolderRow -> FolderRowView(vm, r)
                                is GridRow -> GridRowView(vm, r, cols)
                                is NoteRow -> Text(
                                    r.text, color = Col.Muted, fontSize = 14.sp, textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth().padding(14.dp)
                                )
                                is EndRow -> Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x29FFFFFF)))
                            }
                        }
                    }
                }
            }
        }
    }
}

// ═══════════════════════════ NOTAS ═══════════════════════════

@Composable
private fun AddNoteTile(onClick: () -> Unit, modifier: Modifier) {
    val line = Col.Accent.copy(alpha = 0.55f)
    Box(
        modifier.aspectRatio(1f / 1.28f).clip(RoundedCornerShape(14.dp)).clickable { onClick() }
            .drawBehind {
                drawRoundRect(
                    color = line,
                    cornerRadius = CornerRadius(14.dp.toPx()),
                    style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Ico(Ic.plus, Col.Accent, 28.dp)
            Spacer(Modifier.height(6.dp))
            Text("Nova nota", color = Col.Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun NotesScreen(vm: AppVM, onImport: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val cols = maxOf(2, ((maxWidth - 32.dp + 8.dp) / 104.dp).toInt())
        val cells: List<Node?> = vm.notes + listOf<Node?>(null)
        val chunks = cells.chunked(cols)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item(key = "hdr") {
                ScreenHeader(
                    "Notas",
                    vm.notes.size.toString() + (if (vm.notes.size == 1) " nota" else " notas") + " · salvas no aparelho"
                ) {
                    Text(
                        "Importar", color = Col.Accent, fontSize = 16.sp,
                        modifier = Modifier.clickable { onImport() }.padding(horizontal = 8.dp, vertical = 8.dp)
                    )
                    RoundBtn(Ic.plus) { vm.newNote() }
                }
            }
            itemsIndexed(chunks, key = { i, _ -> "nr$i" }) { _, chunk ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    for (c in chunk) {
                        if (c == null) AddNoteTile({ vm.newNote() }, Modifier.weight(1f))
                        else Tile(vm, c, emptyList(), Modifier.weight(1f))
                    }
                    for (i in chunk.size until cols) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

// ═══════════════════════════ CONFIGURAÇÕES ═══════════════════════════

@Composable
private fun SetGroup(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            title.uppercase(), color = Col.Muted, fontSize = 12.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 14.dp, bottom = 6.dp)
        )
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Col.Card)) { content() }
    }
}

@Composable
private fun SetRow(label: String, sub: String? = null, onClick: (() -> Unit)? = null, trailing: @Composable () -> Unit = {}) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp)
                .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(label, color = Col.Text, fontSize = 16.sp)
                if (sub != null) Text(sub, color = Col.Muted, fontSize = 12.sp)
            }
            trailing()
        }
        Box(Modifier.fillMaxWidth().padding(start = 16.dp).height(0.5.dp).background(Col.Line))
    }
}

@Composable
private fun Toggle(checked: Boolean, onChange: (Boolean) -> Unit) {
    Switch(
        checked = checked,
        onCheckedChange = onChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White, checkedTrackColor = Col.Green, checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = Color.White, uncheckedTrackColor = Color(0xFF39393D), uncheckedBorderColor = Color.Transparent
        )
    )
}

@Composable
private fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(9.dp)).background(Col.Field).padding(2.dp)) {
        options.forEachIndexed { i, o ->
            Box(
                Modifier.clip(RoundedCornerShape(7.dp))
                    .background(if (i == selected) Color(0xFF636366) else Color.Transparent)
                    .clickable { onSelect(i) }.padding(horizontal = 14.dp, vertical = 6.dp)
            ) { Text(o, color = Col.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
        }
    }
}

@Composable
fun SettingsScreen(vm: AppVM, onGrant: () -> Unit) {
    val s = vm.settings
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item(key = "hdr") { ScreenHeader("Configurações", null) }
        item(key = "play") {
            SetGroup("Reprodução") {
                SetRow("Ao terminar a mídia") {
                    Segmented(listOf("Repetir", "Próximo"), if (s.loop) 0 else 1) { vm.updateSettings(s.copy(loop = it == 0)) }
                }
                SetRow("Reproduzir ao abrir") {
                    Toggle(s.autoplay) { vm.updateSettings(s.copy(autoplay = it)) }
                }
            }
        }
        item(key = "text") {
            SetGroup("Texto") {
                SetRow("Quebra de linha", "Ajusta o texto à largura da tela") {
                    Toggle(s.wrap) { vm.updateSettings(s.copy(wrap = it)) }
                }
                SetRow("Velocidade da narração", String.format(java.util.Locale.US, "%.1fx", s.rate)) {
                    Slider(
                        value = s.rate,
                        onValueChange = { vm.updateSettings(s.copy(rate = Math.round(it * 10f) / 10f)) },
                        valueRange = 0.6f..1.6f,
                        steps = 9,
                        modifier = Modifier.width(150.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White, activeTrackColor = Col.Accent, inactiveTrackColor = Color(0xFF39393D)
                        )
                    )
                }
            }
        }
        item(key = "folder") {
            SetGroup("Pasta") {
                SetRow("Selecionar pasta…", onClick = { vm.pickRootMenu() }) {
                    Ico(Ic.chev, Col.Muted, 18.dp)
                }
                val saved = vm.savedRoot
                if (saved != null) {
                    if (vm.root == null && File(saved).isDirectory) {
                        SetRow("Abrir última pasta", File(saved).name, onClick = { vm.openRoot(File(saved)) }) {}
                    }
                    SetRow("Esquecer pasta salva", saved, onClick = { vm.forgetSaved() }) {}
                }
                if (!vm.hasAccess) {
                    SetRow("Permitir acesso aos arquivos", "Necessário para ver as pastas", onClick = onGrant) {
                        Ico(Ic.chev, Col.Muted, 18.dp)
                    }
                }
            }
        }
        item(key = "foot") {
            Text(
                "Ceu · Arquivos\nSegure um item para selecionar vários.",
                color = Col.Muted, fontSize = 12.sp, textAlign = TextAlign.Center, lineHeight = 18.sp,
                modifier = Modifier.fillMaxWidth().padding(24.dp)
            )
        }
    }
}
