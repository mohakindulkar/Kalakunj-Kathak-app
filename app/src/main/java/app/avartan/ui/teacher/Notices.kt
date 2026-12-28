package app.avartan.ui.teacher

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.avartan.R
import app.avartan.data.Notice
import app.avartan.data.NoticeKind
import app.avartan.ui.LocalRepo
import app.avartan.ui.Nav
import app.avartan.ui.Send
import app.avartan.ui.classData
import app.avartan.ui.clockTime
import app.avartan.ui.dayLabel
import app.avartan.ui.guide.spot
import app.avartan.ui.label
import app.avartan.ui.parts.Chips
import app.avartan.ui.parts.DeleteButton
import app.avartan.ui.parts.EmptyNote
import app.avartan.ui.parts.Field
import app.avartan.ui.parts.FormLabel
import app.avartan.ui.parts.MainButton
import app.avartan.ui.parts.Page
import app.avartan.ui.parts.SwitchRow
import app.avartan.ui.parts.SymTile
import app.avartan.ui.parts.Symbol
import app.avartan.ui.parts.TabPage
import app.avartan.ui.theme.Sym
import app.avartan.ui.theme.blocks
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

val NoticeKind.sym: Sym get() = when (this) {
    NoticeKind.General -> Sym.Campaign
    NoticeKind.Cancelled -> Sym.EventBusy
    NoticeKind.TimeChange -> Sym.Schedule
    NoticeKind.Fees -> Sym.Payments
    NoticeKind.Event -> Sym.Celebration
    NoticeKind.Holiday -> Sym.Event
}

@Composable
fun NoticesTab(nav: Nav, pad: PaddingValues) {
    val data = classData()
    val repo = LocalRepo.current
    val list = data.notices.sortedWith(compareByDescending<Notice> { it.pinned }.thenByDescending { it.postedAt })
    TabPage(pad, blocks.news, stringResource(R.string.tab_notices), action = { StudyButton(nav) }, extraBottom = true) {
        if (list.isEmpty()) item { EmptyNote(Sym.Campaign, stringResource(R.string.no_notices), stringResource(R.string.no_notices_teacher)) }
        list.forEach { n ->
            item(key = n.id) {
                val to = n.batchIds.mapNotNull { data.batch(it)?.name }.joinToString(", ").ifEmpty { stringResource(R.string.everyone) }
                NoticeCard(n, repo.today(), Modifier.animateItem(), to = stringResource(R.string.to_x, to)) {
                    val ctx = LocalContext.current
                    IconButton({ Send.share(ctx, "${n.title}\n${n.body}\n${data.institute?.name.orEmpty()}") }) { Symbol(Sym.Share, label = stringResource(R.string.share)) }
                    DeleteButton(n.title) { repo.deleteNotice(n.id) }
                }
            }
        }
    }
}

@Composable
fun NoticeCard(n: Notice, today: LocalDate, modifier: Modifier = Modifier, to: String? = null, unread: Boolean = false, actions: (@Composable () -> Unit)? = null) {
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme
    val at = Instant.ofEpochMilli(n.postedAt).atZone(ZoneId.systemDefault())
    val loud = n.kind == NoticeKind.Cancelled
    val b = blocks.news
    Surface(modifier.fillMaxWidth().padding(bottom = 10.dp), shape = MaterialTheme.shapes.large, color = if (loud) c.errorContainer else if (unread) b.bg else c.surfaceContainer, contentColor = if (loud) c.onErrorContainer else if (unread) b.on else c.onSurface) {
        Row(Modifier.padding(start = 18.dp, top = 18.dp, end = 10.dp, bottom = if (actions == null) 18.dp else 6.dp)) {
            SymTile(n.kind.sym, bg = if (loud) c.error else if (unread) b.act else b.bg, fg = if (loud) c.onError else if (unread) b.onAct else b.on)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(n.title, style = MaterialTheme.typography.titleMedium)
                if (n.body.isNotBlank()) { Spacer(Modifier.height(3.dp)); Text(n.body, Modifier.padding(end = 8.dp), style = MaterialTheme.typography.bodyMedium) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(top = 6.dp)) {
                        Text("${ctx.dayLabel(at.toLocalDate(), today)}, ${clockTime(at.toLocalTime())}", style = MaterialTheme.typography.bodySmall)
                        if (to != null) Text(to, style = MaterialTheme.typography.bodySmall)
                    }
                    if (n.pinned) Symbol(Sym.PushPin, size = 20.dp, fill = 1f, label = stringResource(R.string.pinned))
                    actions?.invoke()
                }
            }
        }
    }
}

@Composable
fun NewNoticePage(nav: Nav, kindName: String) {
    val repo = LocalRepo.current
    val ctx = LocalContext.current
    val data = classData()
    var kind by rememberSaveable { mutableStateOf(NoticeKind.entries.firstOrNull { it.name == kindName } ?: NoticeKind.General) }
    var title by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf("") }
    var batches by rememberSaveable { mutableStateOf(listOf<String>()) }
    var pinned by rememberSaveable { mutableStateOf(false) }
    var whatsapp by rememberSaveable { mutableStateOf(true) }
    Page(stringResource(R.string.new_notice), nav::back, bottom = {
        MainButton(stringResource(R.string.post_notice), {
            val n = repo.post(title, body, kind, batches.toSet(), pinned)
            nav.back()
            if (whatsapp) Send.share(ctx, "${n.title}\n${n.body}\n${data.institute?.name.orEmpty()}")
        }, sym = Sym.Send, enabled = title.isNotBlank())
    }) {
        item {
            FormLabel(stringResource(R.string.about_what))
            Chips(NoticeKind.entries.map { it to stringResource(it.label) }, { it == kind }, { kind = it })
            Spacer(Modifier.height(20.dp))
            Field(title, { title = it }, stringResource(R.string.notice_title))
            Field(body, { body = it }, stringResource(R.string.notice_body), lines = 4)
            if (data.batches.size > 1) {
                FormLabel(stringResource(R.string.who_for))
                Chips(listOf("" to stringResource(R.string.everyone)) + data.batches.map { it.id to it.name }, { if (it.isEmpty()) batches.isEmpty() else it in batches }, {
                    batches = if (it.isEmpty()) emptyList() else if (it in batches) batches - it else batches + it
                })
            }
            Spacer(Modifier.height(20.dp))
            SwitchRow(0, 2, Sym.PushPin, stringResource(R.string.pin_notice), stringResource(R.string.pin_notice_body), pinned) { pinned = it }
            Box(Modifier.spot("whatsapp")) { SwitchRow(1, 2, Sym.Chat, stringResource(R.string.also_whatsapp), stringResource(R.string.also_whatsapp_body), whatsapp) { whatsapp = it } }
        }
    }
}
