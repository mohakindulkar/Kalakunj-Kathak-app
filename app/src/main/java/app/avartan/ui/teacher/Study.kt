package app.avartan.ui.teacher

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import app.avartan.R
import app.avartan.data.ClassData
import app.avartan.data.Exam
import app.avartan.data.Material
import app.avartan.data.MediaType
import app.avartan.data.Role
import app.avartan.data.Shelf
import app.avartan.ui.Gone
import app.avartan.ui.LocalRepo
import app.avartan.ui.Nav
import app.avartan.ui.Route
import app.avartan.ui.Send
import app.avartan.ui.classData
import app.avartan.ui.guide.spot
import app.avartan.ui.label
import app.avartan.ui.mediumDate
import app.avartan.ui.parts.Avatar
import app.avartan.ui.parts.Chips
import app.avartan.ui.parts.CornerButton
import app.avartan.ui.parts.DeleteButton
import app.avartan.ui.parts.EmptyNote
import app.avartan.ui.parts.Field
import app.avartan.ui.parts.FormLabel
import app.avartan.ui.parts.GroupRow
import app.avartan.ui.parts.Heading
import app.avartan.ui.parts.LocalSnack
import app.avartan.ui.parts.MainButton
import app.avartan.ui.parts.Page
import app.avartan.ui.parts.SoftButton
import app.avartan.ui.parts.SymTile
import app.avartan.ui.parts.Symbol
import app.avartan.ui.student.me
import app.avartan.ui.theme.Sym
import app.avartan.ui.theme.blocks
import java.io.File
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val MediaType.sym: Sym get() = when (this) {
    MediaType.Photo -> Sym.Image
    MediaType.Video -> Sym.Videocam
    MediaType.Audio -> Sym.Headphones
    MediaType.Document -> Sym.Description
    MediaType.Link -> Sym.PlayCircle
}

object Shelves {
    fun folder(ctx: Context) = File(ctx.filesDir, "shelf").apply { mkdirs() }

    /** Copies a picked file into the app, so it still opens if the original is moved or deleted. */
    fun keep(ctx: Context, uri: Uri): Triple<String, String, MediaType> {
        val mime = ctx.contentResolver.getType(uri).orEmpty()
        val name = ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "file"
        val type = when {
            mime.startsWith("image/") -> MediaType.Photo
            mime.startsWith("video/") -> MediaType.Video
            mime.startsWith("audio/") -> MediaType.Audio
            else -> MediaType.Document
        }
        val safe = name.filter { it.isLetterOrDigit() || it in "._- " }.takeLast(80).ifBlank { "file" }
        val stored = "${System.currentTimeMillis()}-$safe"
        val input = ctx.contentResolver.openInputStream(uri) ?: throw IOException("Can't open $uri")
        input.use { i -> File(folder(ctx), stored).outputStream().use { i.copyTo(it) } }
        return Triple(stored, name.substringBeforeLast('.'), type)
    }

    fun open(ctx: Context, m: Material): Boolean {
        if (m.isLink) return Send.open(ctx, m.source)
        val f = File(folder(ctx), File(m.source).name)
        if (!f.exists()) return false
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, ctx.contentResolver.getType(uri)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return runCatching { ctx.startActivity(view) }.isSuccess
    }

    fun forget(ctx: Context, m: Material) { if (!m.isLink) File(folder(ctx), File(m.source).name).delete() }
}

@Composable
fun StudyButton(nav: Nav) = CornerButton(Sym.MenuBook, stringResource(R.string.tab_study), blocks.news, Modifier.spot("study")) { nav.go(Route.Study) }

/** Everything to watch and read, and the exams, on one page. A shelf shows up once something is on it. */
@Composable
fun StudyPage(nav: Nav) {
    val data = classData()
    val repo = LocalRepo.current
    val ctx = LocalContext.current
    val teacher = repo.prefs.collectAsState().value.role == Role.Teacher
    val me = me()
    val list = if (teacher) data.materials else me?.let(data::materialsFor).orEmpty()
    Page(stringResource(R.string.tab_study), nav::back, block = blocks.news, bottom = if (!teacher) null else ({
        MainButton(stringResource(R.string.share_something), { nav.go(Route.NewMaterial) }, sym = Sym.Add)
    })) {
        if (list.isEmpty()) item(key = "empty") {
            EmptyNote(Sym.MenuBook, stringResource(R.string.shelf_empty), stringResource(if (teacher) R.string.shelf_empty_teacher else R.string.shelf_empty_student))
        }
        Shelf.entries.forEach { shelf ->
            val here = list.filter { it.shelf == shelf }.sortedByDescending { it.addedOn }
            if (here.isNotEmpty()) item(key = "shelf-$shelf") { Heading(stringResource(shelf.label), first = true) }
            here.forEachIndexed { i, m ->
                item(key = m.id) {
                    MaterialRow(data, m, i, here.size, teacher) { Shelves.forget(ctx, m); repo.deleteMaterial(m.id) }
                    if (i == here.lastIndex) Spacer(Modifier.height(8.dp))
                }
            }
        }
        if (teacher) {
            item(key = "exams-head") { Heading(stringResource(R.string.exams), action = stringResource(R.string.add_exam), onAction = { nav.go(Route.EditExam()) }) }
            val exams = data.exams.sortedByDescending { it.date }
            if (exams.isEmpty()) item(key = "no-exams") { Text(stringResource(R.string.no_exams), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            exams.forEachIndexed { i, e ->
                item(key = e.id) {
                    GroupRow(i, exams.size, e.title, sub = mediumDate(e.date), leading = { SymTile(Sym.Trophy) },
                        trailing = { Symbol(Sym.ChevronRight) }, onClick = { nav.go(Route.ExamPage(e.id)) })
                }
            }
        }
    }
}

@Composable
private fun MaterialRow(data: ClassData, m: Material, i: Int, n: Int, teacher: Boolean, onDelete: () -> Unit) {
    val ctx = LocalContext.current
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val lost = stringResource(R.string.cant_open)
    val to = if (teacher) m.batchIds.mapNotNull { data.batch(it)?.name }.joinToString(", ").ifEmpty { stringResource(R.string.everyone) } else null
    GroupRow(
        i, n, m.title, sub = listOfNotNull(m.note.takeIf { it.isNotBlank() }, to).joinToString("\n"),
        leading = { SymTile(m.type.sym, bg = blocks.news.bg, fg = blocks.news.on) },
        trailing = { if (teacher) DeleteButton(m.title, onDelete) else Symbol(Sym.OpenInNew, size = 20.dp) },
        onClick = { if (!Shelves.open(ctx, m)) scope.launch { snack.showSnackbar(lost) } },
    )
}

@Composable
fun NewMaterialPage(nav: Nav) {
    val repo = LocalRepo.current
    val ctx = LocalContext.current
    val data = classData()
    val scope = rememberCoroutineScope()
    var title by rememberSaveable { mutableStateOf("") }
    var link by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var shelf by rememberSaveable { mutableStateOf(Shelf.Lessons) }
    var batches by rememberSaveable { mutableStateOf(listOf<String>()) }
    var file by rememberSaveable { mutableStateOf<String?>(null) }
    var type by rememberSaveable { mutableStateOf(MediaType.Link) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    fun take(uri: Uri?) {
        if (uri == null) return
        busy = true; failed = false
        scope.launch {
            try {
                val (stored, name, t) = withContext(Dispatchers.IO) { Shelves.keep(ctx, uri) }
                file = stored; type = t; link = ""
                if (title.isBlank()) title = name
            } catch (_: IOException) { failed = true } catch (_: SecurityException) { failed = true }
            busy = false
        }
    }
    val media = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { take(it) }
    val docs = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { take(it) }
    val url = link.trim().let { if (it.isNotEmpty() && !it.startsWith("http")) "https://$it" else it }

    Page(stringResource(R.string.share_something), nav::back, bottom = {
        MainButton(stringResource(R.string.put_on_shelf), {
            repo.addMaterial(Material("", title.trim(), shelf, if (file != null) type else MediaType.Link, file ?: url, batches.toSet(), repo.today(), note.trim()))
            nav.back()
        }, sym = Sym.Check, enabled = title.isNotBlank() && (file != null || url.length > 10), busy = busy)
    }) {
        item {
            FormLabel(stringResource(R.string.which_shelf))
            Chips(Shelf.entries.map { it to stringResource(it.label) }, { it == shelf }, { shelf = it })
            FormLabel(stringResource(R.string.link_or_file))
            if (file == null) {
                Field(link, { link = it }, stringResource(R.string.paste_link), hint = stringResource(R.string.paste_link_hint), type = KeyboardType.Uri)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SoftButton(stringResource(R.string.photo_or_video), { media.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }, sym = Sym.PhotoLibrary)
                    SoftButton(stringResource(R.string.file), { docs.launch(arrayOf("application/pdf", "audio/*", "image/*", "video/*", "application/msword", "text/plain")) }, sym = Sym.UploadFile)
                }
                if (failed) Text(stringResource(R.string.cant_open), Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.error)
            } else {
                GroupRow(0, 1, file.orEmpty().substringAfter('-'), leading = { SymTile(type.sym) }, trailing = { IconButton({ File(Shelves.folder(ctx), file.orEmpty()).delete(); file = null }) { Symbol(Sym.Close, label = stringResource(R.string.clear)) } })
                Text(stringResource(R.string.file_note), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(20.dp))
            Field(title, { title = it }, stringResource(R.string.material_title))
            Field(note, { note = it }, stringResource(R.string.material_note), lines = 2)
            if (data.batches.size > 1) {
                FormLabel(stringResource(R.string.who_for))
                Chips(listOf("" to stringResource(R.string.everyone)) + data.batches.map { it.id to it.name }, { if (it.isEmpty()) batches.isEmpty() else it in batches }, {
                    batches = if (it.isEmpty()) emptyList() else if (it in batches) batches - it else batches + it
                })
            }
        }
    }
}

@Composable
fun EditExamPage(nav: Nav, id: String?) {
    val repo = LocalRepo.current
    val data = classData()
    val old = data.exams.firstOrNull { it.id == id }
    var title by rememberSaveable { mutableStateOf(old?.title.orEmpty()) }
    var date by rememberSaveable { mutableStateOf((old?.date ?: repo.today()).toString()) }
    var outOf by rememberSaveable { mutableStateOf((old?.outOf ?: 100).toString()) }
    var batches by rememberSaveable { mutableStateOf(old?.batchIds.orEmpty().toList()) }
    Page(stringResource(if (old == null) R.string.add_exam else R.string.edit), nav::back, bottom = {
        MainButton(stringResource(R.string.save), {
            val e = (old ?: Exam("", "", repo.today())).copy(title = title.trim(), date = LocalDate.parse(date), outOf = outOf.toInt(), batchIds = batches.toSet())
            val saved = repo.saveExam(e)
            if (old == null) nav.swap(Route.ExamPage(saved)) else nav.back()
        }, sym = Sym.Check, enabled = title.isNotBlank() && (outOf.toIntOrNull() ?: 0) > 0)
    }) {
        item {
            Field(title, { title = it }, stringResource(R.string.exam_name), hint = stringResource(R.string.exam_name_hint))
            Field(outOf, { outOf = it.filter(Char::isDigit).take(4) }, stringResource(R.string.marks_out_of), type = KeyboardType.Number)
            DateField(stringResource(R.string.exam_date), LocalDate.parse(date)) { date = it.toString() }
            if (data.batches.size > 1) {
                FormLabel(stringResource(R.string.who_for))
                Chips(listOf("" to stringResource(R.string.everyone)) + data.batches.map { it.id to it.name }, { if (it.isEmpty()) batches.isEmpty() else it in batches }, {
                    batches = if (it.isEmpty()) emptyList() else if (it in batches) batches - it else batches + it
                })
            }
        }
    }
}

private val TypedSaver = listSaver<SnapshotStateMap<String, String>, String>(
    save = { m -> m.flatMap { listOf(it.key, it.value) } },
    restore = { l -> mutableStateMapOf(*l.chunked(2).map { (k, v) -> k to v }.toTypedArray()) },
)

@Composable
fun ExamPage(nav: Nav, id: String) {
    val repo = LocalRepo.current
    val data = classData()
    val e = data.exams.firstOrNull { it.id == id } ?: return Gone(nav)
    val students = data.active.filter { e.batchIds.isEmpty() || it.batchId in e.batchIds }
    val typed = rememberSaveable(id, saver = TypedSaver) { mutableStateMapOf<String, String>().apply { e.marks.forEach { (k, v) -> put(k, v.toString()) } } }
    val over = typed.values.any { (it.toIntOrNull() ?: 0) > e.outOf }
    Page(e.title, nav::back, actions = {
        IconButton({ nav.go(Route.EditExam(id)) }) { Symbol(Sym.Edit, label = stringResource(R.string.edit)) }
        DeleteButton(e.title) { repo.deleteExam(id) }
    }, bottom = {
        MainButton(stringResource(R.string.save_marks), {
            repo.saveExam(e.copy(marks = typed.mapNotNull { (k, v) -> v.toIntOrNull()?.let { k to it } }.toMap()))
            nav.back()
        }, sym = Sym.Check, enabled = !over)
    }) {
        item {
            Text("${mediumDate(e.date)}, ${stringResource(R.string.out_of, e.outOf)}", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(18.dp))
        }
        students.forEach { s ->
            item(key = s.id) {
                Row(if (s == students.first()) Modifier.fillMaxWidth().spot("first") else Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(s, 44.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) { Text(s.name, style = MaterialTheme.typography.titleMedium) }
                    Spacer(Modifier.width(10.dp))
                    val v = typed[s.id].orEmpty()
                    Field(v, { typed[s.id] = it.filter(Char::isDigit).take(4) }, stringResource(R.string.marks), Modifier.width(116.dp),
                        type = KeyboardType.Number, error = stringResource(R.string.too_high).takeIf { (v.toIntOrNull() ?: 0) > e.outOf })
                }
            }
        }
    }
}
