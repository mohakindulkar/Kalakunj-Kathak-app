package app.avartan.ui.parts

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import app.avartan.R
import app.avartan.data.Mark
import app.avartan.data.Student
import app.avartan.ui.theme.LocalStatus
import app.avartan.ui.theme.Sym
import app.avartan.ui.theme.Wide

/**
 * A student in the roll. Here, they wear their own lively shape in full colour; away, they shrink
 * to a plain grey circle. You can check a whole class from across the room.
 */
@Composable
fun MarkTile(student: Student, mark: Mark, modifier: Modifier = Modifier, size: Dp = 92.dp, onTap: (() -> Unit)?, onLong: (() -> Unit)?) {
    val c = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val away = mark == Mark.Absent
    val t by animateFloatAsState(if (away) 1f else 0f, motion.defaultSpatialSpec(), label = "morph")
    val (bg, fg) = avatarColors(student.id)
    val fill by animateColorAsState(if (away) c.surfaceContainerHighest else bg, motion.defaultEffectsSpec(), label = "bg")
    val ink by animateColorAsState(if (away) c.onSurfaceVariant else fg, motion.defaultEffectsSpec(), label = "fg")
    val morph = remember(student.id) { Morph(StudentShapes.of(student.id), StudentShapes.rest) }
    val state = stringResource(when (mark) { Mark.Present -> R.string.mark_here; Mark.Late -> R.string.mark_late; Mark.Absent -> R.string.mark_absent })
    val status = LocalStatus.current
    val source = remember { MutableInteractionSource() }
    val lateLabel = stringResource(R.string.mark_late)

    Column(
        modifier.then(
            if (onTap == null) Modifier else Modifier.clip(MaterialTheme.shapes.large)
                .combinedClickable(source, indication = null, role = Role.Checkbox, onLongClickLabel = lateLabel, onLongClick = onLong, onClick = onTap)
                .springy(source).semantics { stateDescription = state }
        ).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(size).graphicsLayer { val s = 1f - 0.2f * t; scaleX = s; scaleY = s; rotationZ = -40f * t }
                    .clip(MorphShape(morph, t.coerceIn(0f, 1f))).background(fill),
            )
            val sp = with(LocalDensity.current) { (size * 0.27f).toSp() }
            BasicText(
                student.initials, Modifier.clearAndSetSemantics { }, maxLines = 1, softWrap = false,
                style = MaterialTheme.typography.titleMedium.copy(color = ink, fontSize = sp, lineHeight = sp * 1.2f, fontFamily = Wide, fontWeight = FontWeight(700)),
            )
            if (mark != Mark.Present) {
                val badge = if (away) status.late else status.due
                Box(Modifier.align(Alignment.BottomEnd).size(size * 0.31f).clip(androidx.compose.foundation.shape.CircleShape).background(badge), contentAlignment = Alignment.Center) {
                    Symbol(if (away) Sym.Close else Sym.Schedule, size = size * 0.2f, tint = c.surface, fill = 1f)
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(student.first, Modifier.alpha(if (away) 0.72f else 1f).padding(horizontal = 4.dp), style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
