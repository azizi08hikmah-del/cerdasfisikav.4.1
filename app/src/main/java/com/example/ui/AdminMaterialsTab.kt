package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.data.ChapterRenumberUpdate
import com.example.data.ClassLevel
import com.example.data.CurriculumCatalog
import com.example.data.CurriculumCatalog.toMaterialDoc
import com.example.data.ImportParsers
import com.example.data.MaterialMediaListCodec
import com.example.data.ParsedMaterialInput
import com.example.data.PhysicsMaterialDoc
import com.example.data.PhysicsSubChapter
import com.example.sync.DriveMediaFolder
import com.example.ui.components.LatexDisplayFormulaBox
import com.example.ui.components.LatexEngine
import com.example.ui.components.MathText
import com.example.ui.components.MultiMediaUploadSection
import com.example.ui.components.MultiSimulationLinksSection

private data class AdminChapterEntry(
    val key: String,
    val number: Int,
    val fullTitle: String,
    val cleanTitle: String,
    val builtInChapterId: String?,
    val customCount: Int
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminMaterialsTab(
    materials: List<PhysicsMaterialDoc>,
    chapterTitleOverrides: Map<String, String> = emptyMap(),
    onAddMaterial: (ClassLevel, String, String, String, String, String, String, String, String, Int) -> Unit,
    onUpdateMaterial: (String, ClassLevel, String, String, String, String, String, String, String, String, Int) -> Unit,
    onAddMaterialsBatch: (List<ParsedMaterialInput>) -> Unit,
    onDeleteMaterial: (String) -> Unit,
    onUpdateBuiltInChapterTitle: (chapterId: String, newTitle: String, classLevel: ClassLevel, oldChapterTitle: String) -> Unit,
    onRenameCustomChapter: (classLevel: ClassLevel, oldTitle: String, newTitle: String) -> Unit,
    onSaveSubChapterOrder: (classLevel: ClassLevel, chapterOrderKey: String, orderedSubChapterIds: List<String>) -> Unit,
    onReorderChapters: (classLevel: ClassLevel, updates: List<ChapterRenumberUpdate>) -> Unit = { _, _ -> },
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var showInputForm by remember { mutableStateOf(false) }
    var inputMode by remember { mutableStateOf(BulkInputMode.MANUAL) }
    var classLevel by remember { mutableStateOf(ClassLevel.X) }

    // Manual fields — "Bab $chapterNumber: " is added automatically
    var chapterNumber by remember(classLevel) { mutableIntStateOf(1) }
    var chapterTitle by remember { mutableStateOf("") }
    var subChapterTitle by remember { mutableStateOf("") }
    var summary by remember { mutableStateOf("") }
    var contentBody by remember { mutableStateOf("") }
    var formula by remember { mutableStateOf("") }
    var imageUri by remember { mutableStateOf("") }
    var imageDraft by remember { mutableStateOf("") }
    var videoUri by remember { mutableStateOf("") }
    var videoDraft by remember { mutableStateOf("") }
    var simulationUrl by remember { mutableStateOf("") }
    var simDraft by remember { mutableStateOf("") }

    // Edit, Delete, Search & Filters
    var editingChapter by remember { mutableStateOf<AdminChapterEntry?>(null) }
    var editingMaterial by remember { mutableStateOf<PhysicsMaterialDoc?>(null) }
    var deletingMaterial by remember { mutableStateOf<PhysicsMaterialDoc?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var listFilterClass by remember { mutableStateOf<ClassLevel?>(null) }
    var listFilterSource by remember { mutableStateOf<String?>(null) }

    // Copas / Upload fields
    var pasteText by remember { mutableStateOf("") }
    var uploadedText by remember { mutableStateOf("") }
    var uploadedFileName by remember { mutableStateOf("") }

    val chaptersInClass = remember(classLevel, materials, chapterTitleOverrides) {
        val builtIns = CurriculumCatalog.chaptersForClass(classLevel, chapterTitleOverrides)
        val classMaterials = materials.filter { it.classLevel == classLevel.code }

        val builtInEntries = builtIns.map { ch ->
            val (num, clean) = CurriculumCatalog.extractChapterNumberAndTitle(ch.title, ch.number)
            val matchingCustom = classMaterials.count {
                !CurriculumCatalog.isSystemSubChapterId(it.id) &&
                    it.chapterTitle.trim().equals(ch.title.trim(), ignoreCase = true)
            }
            AdminChapterEntry(
                key = "builtin_${ch.id}",
                number = num,
                fullTitle = ch.title,
                cleanTitle = clean,
                builtInChapterId = ch.id,
                customCount = matchingCustom
            )
        }
        val builtInTitleKeys = builtInEntries.map { it.fullTitle.trim().lowercase() }.toSet()

        val customEntries = classMaterials
            .filter { it.chapterTitle.trim().lowercase() !in builtInTitleKeys }
            .groupBy { it.chapterTitle.trim().lowercase() }
            .values
            .mapIndexed { idx, group ->
                val raw = group.first().chapterTitle.trim()
                val (num, clean) = CurriculumCatalog.extractChapterNumberAndTitle(raw, builtInEntries.size + idx + 1)
                AdminChapterEntry(
                    key = "custom_${classLevel.code}_${raw.lowercase()}",
                    number = num,
                    fullTitle = raw,
                    cleanTitle = clean,
                    builtInChapterId = null,
                    customCount = group.size
                )
            }

        (builtInEntries + customEntries).sortedWith(compareBy({ it.number }, { it.fullTitle }))
    }

    val nextAvailableChapterNumber = remember(chaptersInClass) {
        ((chaptersInClass.maxOfOrNull { it.number } ?: 0) + 1).coerceIn(1, 99)
    }

    val mergedAllSubChapters = remember(materials, chapterTitleOverrides) {
        CurriculumCatalog.mergeSubChapters(materials, chapterTitleOverrides)
    }

    val subChaptersByOrderKey = remember(mergedAllSubChapters, classLevel, chapterTitleOverrides) {
        mergedAllSubChapters
            .filter { it.classLevel == classLevel }
            .groupBy { sub ->
                CurriculumCatalog.canonicalChapterOrderKey(sub.classLevel, sub.chapterTitle, chapterTitleOverrides)
            }
    }

    val adminMaterialIds = remember(materials) {
        materials.map { it.id }.toSet()
    }

    val mergedAllMaterialDocs = remember(materials, chapterTitleOverrides) {
        CurriculumCatalog.mergedMaterialDocs(materials, chapterTitleOverrides)
    }

    val mergedMaterialDocById = remember(mergedAllMaterialDocs) {
        mergedAllMaterialDocs.associateBy { it.id }
    }

    val filteredListMaterials = remember(mergedAllMaterialDocs, listFilterClass, listFilterSource, searchQuery) {
        val q = searchQuery.trim().lowercase()
        mergedAllMaterialDocs.filter { mat ->
            val isSys = CurriculumCatalog.isSystemSubChapterId(mat.id)
            val matchClass = listFilterClass == null || mat.classLevel.equals(listFilterClass!!.code, ignoreCase = true)
            val matchSource = when (listFilterSource) {
                "ADMIN" -> !isSys
                "SYSTEM" -> isSys
                else -> true
            }
            val matchQuery = q.isEmpty() ||
                mat.chapterTitle.lowercase().contains(q) ||
                mat.subChapterTitle.lowercase().contains(q) ||
                mat.summary.lowercase().contains(q)
            matchClass && matchSource && matchQuery
        }
    }

    var expandedOrderChapterKeys by remember(classLevel) { mutableStateOf(emptySet<String>()) }

    fun moveChapterAndRenumber(fromIndex: Int, toIndex: Int) {
        if (fromIndex == toIndex || fromIndex !in chaptersInClass.indices || toIndex !in chaptersInClass.indices) return
        val reordered = chaptersInClass.toMutableList()
        val moved = reordered.removeAt(fromIndex)
        reordered.add(toIndex, moved)
        val updates = reordered.mapIndexed { idx, entry ->
            val newNum = idx + 1
            val newTitle = CurriculumCatalog.formatChapterTitle(newNum, entry.cleanTitle)
                .ifBlank { "Bab $newNum" }
            ChapterRenumberUpdate(
                builtInChapterId = entry.builtInChapterId,
                oldTitle = entry.fullTitle,
                newTitle = newTitle
            )
        }
        onReorderChapters(classLevel, updates)
    }

    val openDocLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val content = ImportParsers.readTextFromUri(context, uri)
            if (!content.isNullOrBlank()) {
                uploadedText = content
                uploadedFileName = uri.lastPathSegment?.substringAfterLast('/') ?: "materi.csv"
            } else {
                onNotify("Gagal membaca isi file materi.")
            }
        }
    }
    val createTemplateLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            val ok = ImportParsers.writeTextToUri(context, uri, ImportParsers.MATERIAL_TEMPLATE_CSV)
            onNotify(if (ok) "Template CSV materi berhasil disimpan." else "Gagal menyimpan template materi.")
        }
    }

    editingChapter?.let { targetChapter ->
        EditChapterTitleDialog(
            classLevel = classLevel,
            chapter = targetChapter,
            onDismiss = { editingChapter = null },
            onSave = { formattedTitle ->
                if (targetChapter.builtInChapterId != null) {
                    onUpdateBuiltInChapterTitle(
                        targetChapter.builtInChapterId,
                        formattedTitle,
                        classLevel,
                        targetChapter.fullTitle
                    )
                } else {
                    onRenameCustomChapter(classLevel, targetChapter.fullTitle, formattedTitle)
                }
                editingChapter = null
            }
        )
    }

    editingMaterial?.let { targetMaterial ->
        EditMaterialDialog(
            material = targetMaterial,
            onDismiss = { editingMaterial = null },
            onNotify = onNotify,
            onSave = { editedLevel, chapTitle, subTitle, sum, body, form, img, vid, sim ->
                onUpdateMaterial(
                    targetMaterial.id,
                    editedLevel,
                    chapTitle,
                    subTitle,
                    sum,
                    body,
                    form,
                    img,
                    vid,
                    sim,
                    targetMaterial.estimatedMinutes.toInt().coerceIn(1, 120)
                )
                editingMaterial = null
            }
        )
    }

    deletingMaterial?.let { targetMaterial ->
        val isSysDelete = CurriculumCatalog.isSystemSubChapterId(targetMaterial.id)
        AlertDialog(
            onDismissRequest = { deletingMaterial = null },
            icon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(if (isSysDelete) "Hapus Materi Sistem dari Daftar?" else "Hapus Materi dari Database?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (isSysDelete) {
                            "Materi bawaan sistem ini akan disembunyikan dari daftar Materi, Latihan, dan Kuis siswa setelah sinkronisasi:"
                        } else {
                            "Materi tambahan admin ini akan dihapus permanen dari penyimpanan lokal & cloud setelah sinkronisasi:"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.small) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Kelas ${targetMaterial.classLevel} • ${targetMaterial.chapterTitle}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = targetMaterial.subChapterTitle,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteMaterial(targetMaterial.id)
                        deletingMaterial = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_material_button")
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingMaterial = null }) {
                    Text("Batal")
                }
            }
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // 1. Summary & Collapsible Add / Import Materi Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.MenuBook,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Kelola Materi Fisika",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${chaptersInClass.size} bab di ${classLevel.label} • ${mergedAllMaterialDocs.size} total materi",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            onClick = { showInputForm = !showInputForm },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("admin_toggle_add_material_form")
                        ) {
                            Icon(
                                imageVector = if (showInputForm) Icons.Rounded.ExpandLess else Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (showInputForm) "Tutup" else "Tambah")
                        }
                    }

                    ClassSelectorRow(
                        selected = classLevel,
                        onSelect = {
                            classLevel = it
                            chapterTitle = ""
                        }
                    )

                    AnimatedVisibility(visible = showInputForm) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            HorizontalDivider()
                            InputModeSelectorRow(selected = inputMode, onSelect = { inputMode = it }, tagPrefix = "material_mode")

                            when (inputMode) {
                                BulkInputMode.MANUAL -> {
                                    // Section A: Bab & Sub Bab
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
                                        shape = MaterialTheme.shapes.medium,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "1. Bab & Sub Bab (Wajib)",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                items(chaptersInClass, key = { it.key }) { entry ->
                                                    val isSelected = chapterNumber == entry.number &&
                                                        chapterTitle.trim().equals(entry.cleanTitle, ignoreCase = true)
                                                    FilterChip(
                                                        selected = isSelected,
                                                        onClick = {
                                                            chapterNumber = entry.number
                                                            chapterTitle = entry.cleanTitle
                                                        },
                                                        label = { Text("Bab ${entry.number}: ${entry.cleanTitle}", maxLines = 1) }
                                                    )
                                                }
                                                item {
                                                    FilterChip(
                                                        selected = chapterNumber == nextAvailableChapterNumber && chapterTitle.isBlank(),
                                                        onClick = {
                                                            chapterNumber = nextAvailableChapterNumber
                                                            chapterTitle = ""
                                                        },
                                                        label = { Text("+ Bab $nextAvailableChapterNumber Baru", maxLines = 1) }
                                                    )
                                                }
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "Nomor Bab Otomatis",
                                                    style = MaterialTheme.typography.labelLarge
                                                )
                                                Surface(
                                                    color = MaterialTheme.colorScheme.primaryContainer,
                                                    shape = MaterialTheme.shapes.medium
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                        modifier = Modifier.padding(horizontal = 4.dp)
                                                    ) {
                                                        IconButton(
                                                            onClick = { if (chapterNumber > 1) chapterNumber-- },
                                                            enabled = chapterNumber > 1,
                                                            modifier = Modifier.testTag("admin_bab_number_minus")
                                                        ) {
                                                            Icon(Icons.Rounded.Remove, contentDescription = "Kurangi nomor Bab")
                                                        }
                                                        Text(
                                                            text = "Bab $chapterNumber",
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                                        )
                                                        IconButton(
                                                            onClick = { if (chapterNumber < 99) chapterNumber++ },
                                                            enabled = chapterNumber < 99,
                                                            modifier = Modifier.testTag("admin_bab_number_plus")
                                                        ) {
                                                            Icon(Icons.Rounded.Add, contentDescription = "Tambah nomor Bab")
                                                        }
                                                    }
                                                }
                                            }

                                            OutlinedTextField(
                                                value = chapterTitle,
                                                onValueChange = { raw ->
                                                    val match = Regex("""^\s*bab\s+(\d+)\s*[:.\-]\s*(.*)$""", RegexOption.IGNORE_CASE).matchEntire(raw)
                                                    if (match != null) {
                                                        match.groupValues[1].toIntOrNull()?.let { parsedNum ->
                                                            chapterNumber = parsedNum.coerceIn(1, 99)
                                                        }
                                                        chapterTitle = match.groupValues[2]
                                                    } else {
                                                        chapterTitle = raw
                                                    }
                                                },
                                                label = { Text("Judul Bab $chapterNumber * (isi judulnya saja)") },
                                                prefix = {
                                                    Text(
                                                        text = "Bab $chapterNumber: ",
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                },
                                                placeholder = { Text("Contoh: Pengukuran & Besaran") },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth().testTag("admin_chapter_title_input")
                                            )
                                            val previewChapter = remember(chapterNumber, chapterTitle) {
                                                CurriculumCatalog.formatChapterTitle(chapterNumber, chapterTitle)
                                            }
                                            if (previewChapter.isNotBlank()) {
                                                Text(
                                                    text = "Tampil di menu Materi sebagai: $previewChapter",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            OutlinedTextField(
                                                value = subChapterTitle,
                                                onValueChange = { subChapterTitle = it },
                                                label = { Text("Sub Bab * (Wajib)") },
                                                modifier = Modifier.fillMaxWidth().testTag("admin_subchapter_title_input")
                                            )
                                        }
                                    }

                                    // Section B: Konten & Rumus
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
                                        shape = MaterialTheme.shapes.medium,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "2. Ringkasan, Penjelasan & Rumus (Opsional)",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            OutlinedTextField(
                                                value = summary,
                                                onValueChange = { summary = it },
                                                label = { Text("Ringkasan Singkat (dukung LaTeX \$...\$)") },
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            OutlinedTextField(
                                                value = contentBody,
                                                onValueChange = { contentBody = it },
                                                label = { Text("Isi Penjelasan Materi (dukung LaTeX \$...\$)") },
                                                minLines = 3,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            OutlinedTextField(
                                                value = formula,
                                                onValueChange = { formula = it },
                                                label = { Text("Rumus LaTeX / KaTeX (mis. \\frac{F}{A})") },
                                                modifier = Modifier.fillMaxWidth()
                                            )

                                            if (formula.isNotBlank() || LatexEngine.containsLatexSyntax(summary) || LatexEngine.containsLatexSyntax(contentBody)) {
                                                Surface(
                                                    color = MaterialTheme.colorScheme.surface,
                                                    shape = MaterialTheme.shapes.medium,
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        Text("Pratinjau Rumus LaTeX:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                                        if (formula.isNotBlank()) {
                                                            LatexDisplayFormulaBox(latex = formula)
                                                        }
                                                        if (LatexEngine.containsLatexSyntax(summary)) {
                                                            MathText(text = summary, style = MaterialTheme.typography.bodyMedium)
                                                        }
                                                        if (LatexEngine.containsLatexSyntax(contentBody)) {
                                                            MathText(text = contentBody, style = MaterialTheme.typography.bodySmall)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Section C: Multi-Media Pembelajaran
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text(
                                            text = "3. Media Pembelajaran (Bisa > 1 Gambar, Video & Simulasi)",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        MultiMediaUploadSection(
                                            encodedMediaUris = imageUri,
                                            onEncodedMediaUrisChange = { imageUri = it },
                                            draftUrl = imageDraft,
                                            onDraftUrlChange = { imageDraft = it },
                                            isVideo = false,
                                            sectionTitle = "Gambar Materi (Bisa > 1)",
                                            fieldLabel = "URL Gambar / Link Google Drive",
                                            addUrlButtonLabel = "Tambah URL Gambar ke Daftar",
                                            onNotify = onNotify,
                                            testTagPrefix = "admin_material_image",
                                            driveFolder = DriveMediaFolder.MATERI,
                                            classLevelCode = classLevel.code
                                        )
                                        MultiMediaUploadSection(
                                            encodedMediaUris = videoUri,
                                            onEncodedMediaUrisChange = { videoUri = it },
                                            draftUrl = videoDraft,
                                            onDraftUrlChange = { videoDraft = it },
                                            isVideo = true,
                                            sectionTitle = "Video Pembelajaran (Bisa > 1)",
                                            fieldLabel = "Link Video (YouTube / Drive / MP4)",
                                            addUrlButtonLabel = "Tambah Link Video ke Daftar",
                                            onNotify = onNotify,
                                            testTagPrefix = "admin_material_video",
                                            driveFolder = DriveMediaFolder.MATERI,
                                            classLevelCode = classLevel.code
                                        )
                                        MultiSimulationLinksSection(
                                            encodedSimulationUrls = simulationUrl,
                                            onEncodedSimulationUrlsChange = { simulationUrl = it },
                                            draftUrl = simDraft,
                                            onDraftUrlChange = { simDraft = it },
                                            testTagPrefix = "admin_material_sim"
                                        )
                                    }

                                    Button(
                                        onClick = {
                                            val formattedChapter = CurriculumCatalog.formatChapterTitle(chapterNumber, chapterTitle)
                                            val finalImages = MaterialMediaListCodec.encode(
                                                MaterialMediaListCodec.decode(imageUri) + listOfNotNull(imageDraft.trim().takeIf { it.isNotEmpty() })
                                            )
                                            val finalVideos = MaterialMediaListCodec.encode(
                                                MaterialMediaListCodec.decode(videoUri) + listOfNotNull(videoDraft.trim().takeIf { it.isNotEmpty() })
                                            )
                                            val finalSims = MaterialMediaListCodec.encode(
                                                MaterialMediaListCodec.decode(simulationUrl) + listOfNotNull(simDraft.trim().takeIf { it.isNotEmpty() })
                                            )
                                            onAddMaterial(
                                                classLevel,
                                                formattedChapter,
                                                subChapterTitle,
                                                summary,
                                                contentBody,
                                                formula,
                                                finalImages,
                                                finalVideos,
                                                finalSims,
                                                8
                                            )
                                            chapterTitle = ""
                                            subChapterTitle = ""
                                            summary = ""
                                            contentBody = ""
                                            formula = ""
                                            imageUri = ""
                                            imageDraft = ""
                                            videoUri = ""
                                            videoDraft = ""
                                            simulationUrl = ""
                                            simDraft = ""
                                            showInputForm = false
                                        },
                                        enabled = chapterTitle.trim().isNotBlank() && subChapterTitle.trim().isNotBlank(),
                                        modifier = Modifier.fillMaxWidth().testTag("admin_add_material_button")
                                    ) {
                                        Text("Simpan Materi Fisika")
                                    }
                                }

                                BulkInputMode.COPAS -> {
                                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
                                        Text(
                                            text = "Format Copas Materi (pemisah ; atau Tab Excel):\n[Tingkat opsional];Judul Bab*;Sub Bab*;Ringkasan;Isi Materi;Rumus LaTeX;Gambar;Video;Simulasi\nHanya Judul Bab & Sub Bab wajib diisi. Untuk > 1 media, pisahkan URL dengan tanda |",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                clipboard.setText(AnnotatedString(ImportParsers.MATERIAL_COPY_PASTE_EXAMPLE))
                                                onNotify("Contoh format copas materi disalin ke clipboard.")
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Salin Contoh", maxLines = 1)
                                        }
                                        OutlinedButton(
                                            onClick = { pasteText = ImportParsers.MATERIAL_COPY_PASTE_EXAMPLE },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Isi Contoh", maxLines = 1)
                                        }
                                    }
                                    OutlinedTextField(
                                        value = pasteText,
                                        onValueChange = { pasteText = it },
                                        label = { Text("Tempel (Copas) Daftar Materi") },
                                        minLines = 5,
                                        maxLines = 10,
                                        modifier = Modifier.fillMaxWidth().testTag("admin_material_paste_input")
                                    )
                                    val parsed = remember(pasteText, classLevel) { ImportParsers.parseMaterialsText(pasteText, classLevel) }
                                    if (pasteText.isNotBlank()) {
                                        Text(
                                            text = "${parsed.items.size} materi valid siap diimpor.",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        parsed.items.firstOrNull { it.formula.isNotBlank() }?.let { sample ->
                                            LatexDisplayFormulaBox(latex = sample.formula)
                                        }
                                        parsed.warnings.take(3).forEach { warn ->
                                            Text(warn, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                    Button(
                                        onClick = {
                                            onAddMaterialsBatch(parsed.items)
                                            pasteText = ""
                                            showInputForm = false
                                        },
                                        enabled = parsed.items.isNotEmpty(),
                                        modifier = Modifier.fillMaxWidth().testTag("admin_import_material_paste_button")
                                    ) {
                                        Text("Impor ${parsed.items.size} Materi")
                                    }
                                }

                                BulkInputMode.UPLOAD -> {
                                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
                                        Text(
                                            text = "Format File CSV/TXT Materi:\nTingkat;Judul Bab;Sub Bab;Ringkasan;Isi Materi;Rumus LaTeX;URL Gambar;URL Video;Link Simulasi\nUntuk > 1 gambar/video/simulasi dalam 1 kolom, pisahkan URL dengan tanda |",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { createTemplateLauncher.launch("template_materi_fisika.csv") },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Unduh Template Materi (.csv)")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            openDocLauncher.launch(arrayOf("text/*", "text/csv", "text/comma-separated-values", "application/csv", "*/*"))
                                        },
                                        modifier = Modifier.fillMaxWidth().testTag("admin_upload_material_file_button")
                                    ) {
                                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (uploadedFileName.isBlank()) "Pilih File CSV / TXT Materi (HP / Drive)" else "File: $uploadedFileName")
                                    }
                                    val parsed = remember(uploadedText, classLevel) { ImportParsers.parseMaterialsText(uploadedText, classLevel) }
                                    if (uploadedText.isNotBlank()) {
                                        Text(
                                            text = "${parsed.items.size} materi siap diimpor dari file.",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        parsed.warnings.take(3).forEach { warn ->
                                            Text(warn, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                    Button(
                                        onClick = {
                                            onAddMaterialsBatch(parsed.items)
                                            uploadedText = ""
                                            uploadedFileName = ""
                                            showInputForm = false
                                        },
                                        enabled = parsed.items.isNotEmpty(),
                                        modifier = Modifier.fillMaxWidth().testTag("admin_import_material_file_button")
                                    ) {
                                        Text("Impor ${parsed.items.size} Materi dari File")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Reorder Chapters (Auto-Renumber Bab 1..N) & Sub-Chapters Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.SwapVert, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "Daftar Bab & Urutan Sub Bab (${classLevel.label})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "Pindahkan posisi Bab (nomor Bab 1, 2, 3... otomatis menyesuaikan), atau ketuk Bab untuk mengatur urutan sub bab di dalamnya.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        chaptersInClass.forEachIndexed { idx, entry ->
                            val orderKey = entry.builtInChapterId ?: entry.fullTitle.trim().lowercase()
                            val subsInChapter = subChaptersByOrderKey[orderKey].orEmpty()
                            val isExpanded = entry.key in expandedOrderChapterKeys
                            val isFirstBab = idx == 0
                            val isLastBab = idx == chaptersInClass.lastIndex

                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = if (isExpanded) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                },
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (isFirstBab || isExpanded) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                    }
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                expandedOrderChapterKeys = if (isExpanded) {
                                                    expandedOrderChapterKeys - entry.key
                                                } else {
                                                    expandedOrderChapterKeys + entry.key
                                                }
                                            }
                                            .padding(vertical = 4.dp)
                                            .testTag("admin_expand_chapter_order_${entry.key}"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Surface(
                                            color = if (isFirstBab) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
                                            shape = MaterialTheme.shapes.small
                                        ) {
                                            Text(
                                                text = "Bab ${entry.number}",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isFirstBab) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }

                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = entry.cleanTitle.ifBlank { entry.fullTitle },
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = buildString {
                                                    append("${subsInChapter.size} sub bab • ")
                                                    if (entry.builtInChapterId != null) {
                                                        if (entry.customCount > 0) append("Bawaan + ${entry.customCount} admin")
                                                        else append("Bawaan")
                                                    } else {
                                                        append("Admin")
                                                    }
                                                    if (isFirstBab) append(" • Bebas Tamu")
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isExpanded || isFirstBab) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        IconButton(
                                            onClick = {
                                                expandedOrderChapterKeys = if (isExpanded) {
                                                    expandedOrderChapterKeys - entry.key
                                                } else {
                                                    expandedOrderChapterKeys + entry.key
                                                }
                                            },
                                            modifier = Modifier.testTag("admin_toggle_order_${entry.key}")
                                        ) {
                                            Icon(
                                                imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                                contentDescription = if (isExpanded) "Tutup daftar sub bab" else "Atur urutan sub bab",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }

                                    // Bab reorder & edit controls bar (all >=48.dp touch targets)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (isExpanded) "Ketuk lagi untuk tutup" else "Ketuk judul untuk sub bab",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (chaptersInClass.size > 1) {
                                                IconButton(
                                                    onClick = { moveChapterAndRenumber(idx, 0) },
                                                    enabled = !isFirstBab,
                                                    modifier = Modifier.testTag("admin_bab_move_top_${entry.key}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.VerticalAlignTop,
                                                        contentDescription = "Taruh ${entry.fullTitle} di Bab 1",
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { moveChapterAndRenumber(idx, idx - 1) },
                                                    enabled = !isFirstBab,
                                                    modifier = Modifier.testTag("admin_bab_move_up_${entry.key}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.KeyboardArrowUp,
                                                        contentDescription = "Naikkan ${entry.fullTitle}",
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { moveChapterAndRenumber(idx, idx + 1) },
                                                    enabled = !isLastBab,
                                                    modifier = Modifier.testTag("admin_bab_move_down_${entry.key}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                                        contentDescription = "Turunkan ${entry.fullTitle}",
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                }
                                            }
                                            IconButton(
                                                onClick = { editingChapter = entry },
                                                modifier = Modifier.testTag("admin_edit_chapter_${entry.key}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Edit,
                                                    contentDescription = "Edit judul ${entry.fullTitle}",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(19.dp)
                                                )
                                            }
                                        }
                                    }

                                    if (isExpanded) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                        if (subsInChapter.isEmpty()) {
                                            Text(
                                                text = "Belum ada sub bab pada bab ini.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(vertical = 8.dp)
                                            )
                                        } else {
                                            ChapterSubChapterReorderList(
                                                chapterKey = "${classLevel.code}|$orderKey",
                                                subChapters = subsInChapter,
                                                overriddenSystemIds = adminMaterialIds,
                                                onCommitOrder = { newOrderedIds ->
                                                    onSaveSubChapterOrder(classLevel, orderKey, newOrderedIds)
                                                },
                                                onEditMaterial = { subId ->
                                                    editingMaterial = mergedMaterialDocById[subId]
                                                        ?: mergedAllSubChapters.firstOrNull { it.id == subId }?.toMaterialDoc()
                                                },
                                                onDeleteMaterial = { subId ->
                                                    deletingMaterial = mergedMaterialDocById[subId]
                                                        ?: mergedAllSubChapters.firstOrNull { it.id == subId }?.toMaterialDoc()
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Search & Filter Material List Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Daftar Materi Sistem & Admin",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = "${filteredListMaterials.size} tampil",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Cari Bab, Sub Bab, atau ringkasan...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Rounded.Clear, contentDescription = "Bersihkan pencarian")
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_mat_search_input")
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = listFilterClass == null,
                            onClick = { listFilterClass = null },
                            label = { Text("Semua", maxLines = 1) },
                            modifier = Modifier.weight(1f).testTag("admin_mat_filter_level_all")
                        )
                        ClassLevel.entries.forEach { lvl ->
                            FilterChip(
                                selected = listFilterClass == lvl,
                                onClick = { listFilterClass = lvl },
                                label = { Text(lvl.code, maxLines = 1) },
                                modifier = Modifier.weight(1f).testTag("admin_mat_filter_level_${lvl.code.lowercase()}")
                            )
                        }
                    }
                    val adminOnlyCount = mergedAllMaterialDocs.count { !CurriculumCatalog.isSystemSubChapterId(it.id) }
                    val systemOnlyCount = mergedAllMaterialDocs.size - adminOnlyCount
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = listFilterSource == null,
                            onClick = { listFilterSource = null },
                            label = { Text("Semua (${mergedAllMaterialDocs.size})", maxLines = 1) },
                            modifier = Modifier.weight(1f).testTag("admin_mat_filter_source_all")
                        )
                        FilterChip(
                            selected = listFilterSource == "ADMIN",
                            onClick = { listFilterSource = "ADMIN" },
                            label = { Text("Admin ($adminOnlyCount)", maxLines = 1) },
                            modifier = Modifier.weight(1f).testTag("admin_mat_filter_source_admin")
                        )
                        FilterChip(
                            selected = listFilterSource == "SYSTEM",
                            onClick = { listFilterSource = "SYSTEM" },
                            label = { Text("Sistem ($systemOnlyCount)", maxLines = 1) },
                            modifier = Modifier.weight(1f).testTag("admin_mat_filter_source_system")
                        )
                    }
                }
            }
        }

        if (filteredListMaterials.isEmpty()) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Text(
                        text = "Tidak ada materi yang cocok dengan filter atau pencarian saat ini.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        } else {
            items(filteredListMaterials, key = { it.id }) { mat ->
                val isSysMat = CurriculumCatalog.isSystemSubChapterId(mat.id)
                val isOverriddenSys = isSysMat && mat.id in adminMaterialIds
                val sourceBadgeText = when {
                    isOverriddenSys -> "Sistem • Diedit"
                    isSysMat -> "Materi Sistem"
                    else -> "Materi Admin"
                }
                val imgCount = mat.imageUriList().size
                val vidCount = mat.videoUriList().size
                val simCount = mat.simulationUrlList().size

                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    color = if (isSysMat) {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer
                                    },
                                    shape = MaterialTheme.shapes.small
                                ) {
                                    Text(
                                        text = sourceBadgeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSysMat) {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        },
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = "Kelas ${mat.classLevel}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = mat.chapterTitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(mat.subChapterTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            if (mat.summary.isNotBlank()) {
                                MathText(
                                    text = mat.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (mat.formula.isNotBlank()) {
                                MathText(
                                    text = mat.formula,
                                    forceMathBlock = true,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (imgCount > 0 || vidCount > 0 || simCount > 0) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (imgCount > 0) {
                                        MediaCountBadge(
                                            icon = Icons.Rounded.Image,
                                            label = "$imgCount Gambar"
                                        )
                                    }
                                    if (vidCount > 0) {
                                        MediaCountBadge(
                                            icon = Icons.Rounded.PlayCircle,
                                            label = "$vidCount Video"
                                        )
                                    }
                                    if (simCount > 0) {
                                        MediaCountBadge(
                                            icon = Icons.Rounded.Science,
                                            label = "$simCount Simulasi"
                                        )
                                    }
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { editingMaterial = mat },
                                modifier = Modifier.testTag("admin_edit_material_${mat.id}")
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit ${mat.subChapterTitle}", tint = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(
                                onClick = { deletingMaterial = mat },
                                modifier = Modifier.testTag("admin_delete_material_${mat.id}")
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Hapus ${mat.subChapterTitle}", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaCountBadge(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.small
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ChapterSubChapterReorderList(
    chapterKey: String,
    subChapters: List<PhysicsSubChapter>,
    overriddenSystemIds: Set<String>,
    onCommitOrder: (List<String>) -> Unit,
    onEditMaterial: (String) -> Unit,
    onDeleteMaterial: (String) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val workingList = remember(chapterKey) { mutableStateListOf<PhysicsSubChapter>() }
    val rowHeights = remember(chapterKey) { mutableStateMapOf<String, Float>() }
    var draggedItemId by remember(chapterKey) { mutableStateOf<String?>(null) }
    var dragOffsetY by remember(chapterKey) { mutableFloatStateOf(0f) }

    val latestSubChapters by rememberUpdatedState(subChapters)
    val latestOnCommit by rememberUpdatedState(onCommitOrder)

    LaunchedEffect(subChapters, draggedItemId) {
        if (draggedItemId == null) {
            workingList.clear()
            workingList.addAll(subChapters)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (workingList.size > 1) {
            Text(
                text = "Geser ikon garis (=) ke atas/bawah atau tekan tombol panah untuk mengatur urutan sub bab.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp)
            )
        }

        workingList.forEachIndexed { idx, sub ->
            key(sub.id) {
                val isDragging = draggedItemId == sub.id
                val isFirst = idx == 0
                val isLast = idx == workingList.lastIndex

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (isDragging) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                    } else if (isFirst) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    border = BorderStroke(
                        width = if (isDragging) 1.5.dp else 1.dp,
                        color = if (isDragging) {
                            MaterialTheme.colorScheme.primary
                        } else if (isFirst) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                        }
                    ),
                    tonalElevation = if (isDragging) 6.dp else 0.dp,
                    shadowElevation = if (isDragging) 6.dp else 0.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(if (isDragging) 10f else 0f)
                        .graphicsLayer {
                            translationY = if (isDragging) dragOffsetY else 0f
                            scaleX = if (isDragging) 1.02f else 1f
                            scaleY = if (isDragging) 1.02f else 1f
                        }
                        .onGloballyPositioned { coords ->
                            rowHeights[sub.id] = coords.size.height.toFloat()
                        }
                        .testTag("admin_reorder_sub_row_${sub.id}")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (workingList.size > 1) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(40.dp)
                                        .pointerInput(sub.id) {
                                            detectVerticalDragGestures(
                                                onDragStart = {
                                                    draggedItemId = sub.id
                                                    dragOffsetY = 0f
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                },
                                                onVerticalDrag = { change, dragAmount ->
                                                    change.consume()
                                                    dragOffsetY += dragAmount
                                                    val rowGapPx = 6.dp.toPx()
                                                    while (dragOffsetY < 0f) {
                                                        val idxNow = workingList.indexOfFirst { it.id == sub.id }
                                                        if (idxNow <= 0) break
                                                        val prevId = workingList[idxNow - 1].id
                                                        val prevHeight = (rowHeights[prevId] ?: 120f) + rowGapPx
                                                        if (-dragOffsetY >= prevHeight * 0.45f) {
                                                            val moved = workingList.removeAt(idxNow)
                                                            workingList.add(idxNow - 1, moved)
                                                            dragOffsetY += prevHeight
                                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        } else {
                                                            break
                                                        }
                                                    }
                                                    while (dragOffsetY > 0f) {
                                                        val idxNow = workingList.indexOfFirst { it.id == sub.id }
                                                        if (idxNow < 0 || idxNow >= workingList.lastIndex) break
                                                        val nextId = workingList[idxNow + 1].id
                                                        val nextHeight = (rowHeights[nextId] ?: 120f) + rowGapPx
                                                        if (dragOffsetY >= nextHeight * 0.45f) {
                                                            val moved = workingList.removeAt(idxNow)
                                                            workingList.add(idxNow + 1, moved)
                                                            dragOffsetY -= nextHeight
                                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        } else {
                                                            break
                                                        }
                                                    }
                                                },
                                                onDragEnd = {
                                                    val finalIds = workingList.map { it.id }
                                                    draggedItemId = null
                                                    dragOffsetY = 0f
                                                    if (finalIds != latestSubChapters.map { it.id }) {
                                                        latestOnCommit(finalIds)
                                                    }
                                                },
                                                onDragCancel = {
                                                    draggedItemId = null
                                                    dragOffsetY = 0f
                                                }
                                            )
                                        }
                                        .testTag("admin_drag_handle_${sub.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DragHandle,
                                        contentDescription = "Geser urutan ${sub.title}",
                                        tint = if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = if (isFirst) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = "#${idx + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isFirst) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = sub.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isFirst) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val isOverriddenSys = !sub.isCustomAdmin && sub.id in overriddenSystemIds
                                Text(
                                    text = when {
                                        sub.isCustomAdmin && isFirst -> "Admin • Paling atas"
                                        sub.isCustomAdmin -> "Materi Admin"
                                        isOverriddenSys && isFirst -> "Sistem (Diedit) • Paling atas"
                                        isOverriddenSys -> "Materi Sistem • Diedit"
                                        isFirst -> "Bawaan • Paling atas"
                                        else -> "Materi Sistem"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isFirst) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (workingList.size > 1) {
                                IconButton(
                                    onClick = {
                                        val currentIdx = workingList.indexOfFirst { it.id == sub.id }
                                        if (currentIdx > 0) {
                                            val moved = workingList.removeAt(currentIdx)
                                            workingList.add(0, moved)
                                            latestOnCommit(workingList.map { it.id })
                                        }
                                    },
                                    enabled = !isFirst,
                                    modifier = Modifier.testTag("admin_move_top_${sub.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.VerticalAlignTop,
                                        contentDescription = "Taruh ${sub.title} paling atas",
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val currentIdx = workingList.indexOfFirst { it.id == sub.id }
                                        if (currentIdx > 0) {
                                            val moved = workingList.removeAt(currentIdx)
                                            workingList.add(currentIdx - 1, moved)
                                            latestOnCommit(workingList.map { it.id })
                                        }
                                    },
                                    enabled = !isFirst,
                                    modifier = Modifier.testTag("admin_move_up_${sub.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowUp,
                                        contentDescription = "Naikkan ${sub.title}",
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val currentIdx = workingList.indexOfFirst { it.id == sub.id }
                                        if (currentIdx in 0 until workingList.lastIndex) {
                                            val moved = workingList.removeAt(currentIdx)
                                            workingList.add(currentIdx + 1, moved)
                                            latestOnCommit(workingList.map { it.id })
                                        }
                                    },
                                    enabled = !isLast,
                                    modifier = Modifier.testTag("admin_move_down_${sub.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "Turunkan ${sub.title}",
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onEditMaterial(sub.id) },
                                modifier = Modifier.testTag("admin_reorder_edit_${sub.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Edit ${sub.title}",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            IconButton(
                                onClick = { onDeleteMaterial(sub.id) },
                                modifier = Modifier.testTag("admin_reorder_delete_${sub.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = "Hapus ${sub.title}",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditChapterTitleDialog(
    classLevel: ClassLevel,
    chapter: AdminChapterEntry,
    onDismiss: () -> Unit,
    onSave: (formattedChapterTitle: String) -> Unit
) {
    var babNumber by remember(chapter.key) { mutableIntStateOf(chapter.number.coerceIn(1, 99)) }
    var cleanTitle by remember(chapter.key) { mutableStateOf(chapter.cleanTitle) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
        title = { Text("Edit Judul Bab (${classLevel.label})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Nomor Bab", style = MaterialTheme.typography.labelLarge)
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { if (babNumber > 1) babNumber-- },
                                enabled = babNumber > 1
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Kurangi nomor Bab")
                            }
                            Text(
                                text = "Bab $babNumber",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            IconButton(
                                onClick = { if (babNumber < 99) babNumber++ },
                                enabled = babNumber < 99
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Tambah nomor Bab")
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = cleanTitle,
                    onValueChange = { raw ->
                        val match = Regex("""^\s*bab\s+(\d+)\s*[:.\-]\s*(.*)$""", RegexOption.IGNORE_CASE).matchEntire(raw)
                        if (match != null) {
                            match.groupValues[1].toIntOrNull()?.let { babNumber = it.coerceIn(1, 99) }
                            cleanTitle = match.groupValues[2]
                        } else {
                            cleanTitle = raw
                        }
                    },
                    label = { Text("Judul Bab $babNumber *") },
                    prefix = {
                        Text(
                            text = "Bab $babNumber: ",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_chapter_dialog_input")
                )
                val preview = CurriculumCatalog.formatChapterTitle(babNumber, cleanTitle)
                if (preview.isNotBlank()) {
                    Text(
                        text = "Tampil sebagai: $preview",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(CurriculumCatalog.formatChapterTitle(babNumber, cleanTitle)) },
                enabled = cleanTitle.trim().isNotBlank(),
                modifier = Modifier.testTag("edit_chapter_dialog_save")
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
private fun EditMaterialDialog(
    material: PhysicsMaterialDoc,
    onDismiss: () -> Unit,
    onNotify: (String) -> Unit,
    onSave: (
        classLevel: ClassLevel,
        chapterTitle: String,
        subChapterTitle: String,
        summary: String,
        contentBody: String,
        formula: String,
        imageUri: String,
        videoUri: String,
        simulationUrl: String
    ) -> Unit
) {
    val isSystemMaterial = CurriculumCatalog.isSystemSubChapterId(material.id)
    var editedClassLevel by remember(material.id) { mutableStateOf(ClassLevel.fromCode(material.classLevel)) }
    val initialPair = remember(material.id) {
        CurriculumCatalog.extractChapterNumberAndTitle(material.chapterTitle, 1)
    }
    var babNumber by remember(material.id) { mutableIntStateOf(initialPair.first) }
    var cleanChapterTitle by remember(material.id) { mutableStateOf(initialPair.second) }
    var subChapterTitle by remember(material.id) { mutableStateOf(material.subChapterTitle) }
    var summary by remember(material.id) { mutableStateOf(material.summary) }
    var contentBody by remember(material.id) { mutableStateOf(material.contentBody) }
    var formula by remember(material.id) { mutableStateOf(material.formula) }
    var imageUri by remember(material.id) { mutableStateOf(material.imageUri) }
    var imageDraft by remember(material.id) { mutableStateOf("") }
    var videoUri by remember(material.id) { mutableStateOf(material.videoUri) }
    var videoDraft by remember(material.id) { mutableStateOf("") }
    var simulationUrl by remember(material.id) { mutableStateOf(material.simulationUrl) }
    var simDraft by remember(material.id) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
        title = {
            Text(
                if (isSystemMaterial) "Edit Materi Sistem (${editedClassLevel.label})"
                else "Edit Materi Admin (${editedClassLevel.label})"
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ClassSelectorRow(
                    selected = editedClassLevel,
                    onSelect = { editedClassLevel = it }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Nomor Bab", style = MaterialTheme.typography.labelLarge)
                    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.medium) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { if (babNumber > 1) babNumber-- }, enabled = babNumber > 1) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Kurangi nomor Bab")
                            }
                            Text(
                                text = "Bab $babNumber",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            IconButton(onClick = { if (babNumber < 99) babNumber++ }, enabled = babNumber < 99) {
                                Icon(Icons.Rounded.Add, contentDescription = "Tambah nomor Bab")
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = cleanChapterTitle,
                    onValueChange = { raw ->
                        val match = Regex("""^\s*bab\s+(\d+)\s*[:.\-]\s*(.*)$""", RegexOption.IGNORE_CASE).matchEntire(raw)
                        if (match != null) {
                            match.groupValues[1].toIntOrNull()?.let { babNumber = it.coerceIn(1, 99) }
                            cleanChapterTitle = match.groupValues[2]
                        } else {
                            cleanChapterTitle = raw
                        }
                    },
                    label = { Text("Judul Bab $babNumber *") },
                    prefix = {
                        Text(
                            text = "Bab $babNumber: ",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_material_chapter_input")
                )
                OutlinedTextField(
                    value = subChapterTitle,
                    onValueChange = { subChapterTitle = it },
                    label = { Text("Sub Bab *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_material_subchapter_input")
                )
                OutlinedTextField(
                    value = summary,
                    onValueChange = { summary = it },
                    label = { Text("Ringkasan Singkat") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = contentBody,
                    onValueChange = { contentBody = it },
                    label = { Text("Isi Penjelasan Materi") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = formula,
                    onValueChange = { formula = it },
                    label = { Text("Rumus LaTeX / KaTeX") },
                    modifier = Modifier.fillMaxWidth()
                )
                MultiMediaUploadSection(
                    encodedMediaUris = imageUri,
                    onEncodedMediaUrisChange = { imageUri = it },
                    draftUrl = imageDraft,
                    onDraftUrlChange = { imageDraft = it },
                    isVideo = false,
                    sectionTitle = "Daftar Gambar (${MaterialMediaListCodec.decode(imageUri).size})",
                    fieldLabel = "URL Gambar / Google Drive",
                    addUrlButtonLabel = "Tambah URL Gambar",
                    onNotify = onNotify,
                    testTagPrefix = "edit_material_image",
                    driveFolder = DriveMediaFolder.MATERI,
                    classLevelCode = editedClassLevel.code
                )
                MultiMediaUploadSection(
                    encodedMediaUris = videoUri,
                    onEncodedMediaUrisChange = { videoUri = it },
                    draftUrl = videoDraft,
                    onDraftUrlChange = { videoDraft = it },
                    isVideo = true,
                    sectionTitle = "Daftar Video (${MaterialMediaListCodec.decode(videoUri).size})",
                    fieldLabel = "URL Video / Google Drive",
                    addUrlButtonLabel = "Tambah Link Video",
                    onNotify = onNotify,
                    testTagPrefix = "edit_material_video",
                    driveFolder = DriveMediaFolder.MATERI,
                    classLevelCode = editedClassLevel.code
                )
                MultiSimulationLinksSection(
                    encodedSimulationUrls = simulationUrl,
                    onEncodedSimulationUrlsChange = { simulationUrl = it },
                    draftUrl = simDraft,
                    onDraftUrlChange = { simDraft = it },
                    testTagPrefix = "edit_material_sim"
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalImages = MaterialMediaListCodec.encode(
                        MaterialMediaListCodec.decode(imageUri) + listOfNotNull(imageDraft.trim().takeIf { it.isNotEmpty() })
                    )
                    val finalVideos = MaterialMediaListCodec.encode(
                        MaterialMediaListCodec.decode(videoUri) + listOfNotNull(videoDraft.trim().takeIf { it.isNotEmpty() })
                    )
                    val finalSims = MaterialMediaListCodec.encode(
                        MaterialMediaListCodec.decode(simulationUrl) + listOfNotNull(simDraft.trim().takeIf { it.isNotEmpty() })
                    )
                    onSave(
                        editedClassLevel,
                        CurriculumCatalog.formatChapterTitle(babNumber, cleanChapterTitle),
                        subChapterTitle.trim(),
                        summary,
                        contentBody,
                        formula,
                        finalImages,
                        finalVideos,
                        finalSims
                    )
                },
                enabled = cleanChapterTitle.trim().isNotBlank() && subChapterTitle.trim().isNotBlank(),
                modifier = Modifier.testTag("edit_material_dialog_save")
            ) {
                Text("Simpan Perubahan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
