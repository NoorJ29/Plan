package com.borealis.planner.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateFormat
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.borealis.planner.AppScope
import com.borealis.planner.MainActivity
import com.borealis.planner.data.CategoryPalette
import com.borealis.planner.data.Day
import com.borealis.planner.data.PlannerLogic
import com.borealis.planner.data.PlannerState
import com.borealis.planner.data.PlannerStore
import com.borealis.planner.data.Priority
import com.borealis.planner.data.Subtask
import com.borealis.planner.data.Task
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// =================================================================== plumbing

object WidgetKeys {
    val taskId = ActionParameters.Key<String>("task_id")
    val widgetId = ActionParameters.Key<Int>("widget_id")
    val tomorrow = ActionParameters.Key<Boolean>("tomorrow")
    val stepId = ActionParameters.Key<String>("step_id")
}

object WidgetUpdater {
    private var job: Job? = null

    @Synchronized
    fun request(context: Context) {
        val app = context.applicationContext
        job?.cancel()
        job = AppScope.scope.launch {
            delay(200)
            updateNow(app)
        }
    }

    suspend fun updateNow(context: Context) {
        for (w in listOf(LargeListWidget(), MediumListWidget(), SmallListWidget(), StripListWidget())) {
            try {
                w.updateAll(context)
            } catch (e: Exception) {
                Log.w("WidgetUpdater", "Widget refresh failed", e)
            }
        }
    }
}

class ToggleTaskAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[WidgetKeys.taskId] ?: return
        PlannerStore.get(context).toggleDone(id)
        WidgetUpdater.updateNow(context)
    }
}

class ToggleStepAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val task = parameters[WidgetKeys.taskId] ?: return
        val step = parameters[WidgetKeys.stepId] ?: return
        PlannerStore.get(context).toggleSubtask(task, step)
        WidgetUpdater.updateNow(context)
    }
}

/** Steps a widget through Today → each list → Today. */
class CycleCategoryAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val wid = parameters[WidgetKeys.widgetId] ?: return
        PlannerStore.get(context).cycleWidgetCategory(wid)
        WidgetUpdater.updateNow(context)
    }
}

class SetWidgetDayAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val wid = parameters[WidgetKeys.widgetId] ?: return
        val tomorrow = parameters[WidgetKeys.tomorrow] ?: false
        PlannerStore.get(context).setWidgetDay(wid, tomorrow)
        WidgetUpdater.updateNow(context)
    }
}

private fun openList(context: Context, listId: String?): Action =
    actionStartActivity(
        Intent(context, MainActivity::class.java)
            .setAction(MainActivity.ACTION_OPEN)
            .setData(Uri.parse("borealis://open/" + (listId ?: MainActivity.TODAY)))
            .putExtra(MainActivity.EXTRA_LIST, listId ?: MainActivity.TODAY)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
    )

private fun addTask(context: Context, day: Long, categoryId: String?): Action =
    actionStartActivity(
        Intent(context, MainActivity::class.java)
            .setAction(MainActivity.ACTION_ADD)
            .setData(Uri.parse("borealis://add/" + day + "/" + (categoryId ?: "all")))
            .putExtra(MainActivity.EXTRA_DAY, day)
            .putExtra(MainActivity.EXTRA_CATEGORY, categoryId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
    )

private fun toggle(t: Task): Action = actionRunCallback<ToggleTaskAction>(actionParametersOf(WidgetKeys.taskId to t.id))

private fun cycle(appWidgetId: Int): Action = actionRunCallback<CycleCategoryAction>(actionParametersOf(WidgetKeys.widgetId to appWidgetId))

private fun color(argb: Int) = ColorProvider(Color(argb))

private fun withAlpha(argb: Int, a: Float): Int = (((a.coerceIn(0f, 1f) * 255).toInt()) shl 24) or (argb and 0x00FFFFFF)

private const val EMBER = 0xFFFFB65C.toInt()

// =================================================================== the four sizes

/**
 * One list widget, laid out four ways by its size: a slim strip, a small checklist,
 * a two-pane medium card and a full large list. Each size is its own entry in the
 * widget picker (and resizing one simply switches layout).
 */
open class ListWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val store = PlannerStore.get(context)
        store.ensureFresh()
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        provideContent {
            val state by store.state.collectAsState()
            ListWidgetContent(state, appWidgetId)
        }
    }
}

class LargeListWidget : ListWidget()
class MediumListWidget : ListWidget()
class SmallListWidget : ListWidget()
class StripListWidget : ListWidget()

abstract class ListWidgetReceiver : GlanceAppWidgetReceiver() {
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        PlannerStore.get(context).forgetWidgets(appWidgetIds)
    }
}

/** Large, 4 × 4. (Kept under its old name so widgets already on a home screen carry over.) */
class TodayWidgetReceiver : ListWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = LargeListWidget()
}

/** Medium, 4 × 2. */
class MediumWidgetReceiver : ListWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MediumListWidget()
}

/** Small, 2 × 2. (Old name kept so placed widgets carry over.) */
class OrbWidgetReceiver : ListWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SmallListWidget()
}

/** Strip, 4 × 1. (Old name kept so placed widgets carry over.) */
class NextUpWidgetReceiver : ListWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StripListWidget()
}

typealias LargeWidgetReceiver = TodayWidgetReceiver
typealias SmallWidgetReceiver = OrbWidgetReceiver
typealias StripWidgetReceiver = NextUpWidgetReceiver

// =================================================================== what a widget shows

private class Model(
    val appWidgetId: Int,
    /** Null means Today (or Tomorrow). */
    val listId: String?,
    val tomorrow: Boolean,
    val today: Long,
    val day: Long,
    val title: String,
    val eyebrow: String,
    val open: List<Task>,
    val done: List<Task>,
    val next: Task?,
    val missed: Int,
    val palette: WidgetPalette,
    val dotArgb: Int,
    val hasLists: Boolean,
) {
    val left: Int get() = open.size
    val total: Int get() = open.size + done.size
    val fraction: Float get() = if (total == 0) 0f else done.size.toFloat() / total
    val addDay: Long get() = if (listId == null) day else Day.SOMEDAY
    val addCategory: String? get() = listId?.takeIf { it != PlannerLogic.INBOX }
}

private fun model(state: PlannerState, appWidgetId: Int): Model {
    val style = state.settings.widget
    val base = WidgetPalettes.of(style.theme)
    val today = Day.today()
    val listId = PlannerLogic.widgetList(state, appWidgetId)
    if (listId == null) {
        val tomorrow = appWidgetId in state.widgetTomorrow
        val day = if (tomorrow) today + 1 else today
        val open = PlannerLogic.openOn(state, day)
        val done = PlannerLogic.doneOn(state, day)
        return Model(
            appWidgetId, null, tomorrow, today, day,
            title = if (tomorrow) "Tomorrow" else "Today",
            eyebrow = Day.eyebrow(day),
            open = open,
            done = done,
            next = if (tomorrow) open.firstOrNull() else PlannerLogic.nextUp(state, today, Day.minutesNow()),
            missed = if (tomorrow) 0 else PlannerLogic.missed(state, today).size,
            palette = base,
            dotArgb = base.accent,
            hasLists = state.categories.isNotEmpty(),
        )
    }
    val colorIdx = PlannerLogic.colorOf(state, listId)
    val tint = colorIdx?.let { CategoryPalette.argb(it) }
    val palette = tint?.let { WidgetPalettes.tinted(base, it) } ?: base
    val open = PlannerLogic.listOpen(state, listId, today)
    val dayStart = Day.epochMillis(today, 0)
    val done = PlannerLogic.listDone(state, listId, System.currentTimeMillis(), 1).filter { (it.doneAt ?: 0L) >= dayStart }
    val cat = PlannerLogic.category(state, listId)
    val parent = cat?.parentId?.let { PlannerLogic.category(state, it) }
    return Model(
        appWidgetId, listId, false, today, today,
        title = PlannerLogic.listName(state, listId),
        eyebrow = (parent?.name?.let { "$it ›" } ?: if (listId == PlannerLogic.INBOX) "No list" else "List").uppercase(),
        open = open,
        done = done,
        next = open.firstOrNull(),
        missed = 0,
        palette = palette,
        dotArgb = tint ?: base.muted,
        hasLists = true,
    )
}

/** "Today", "Fri 18 Dec", "Overdue" for list items; the time for day items. */
private fun metaOf(t: Task, m: Model, use24: Boolean, withSteps: Boolean = true): String = buildString {
    if (m.listId != null && Day.isDated(t.day)) append(if (t.day < m.today) "Overdue" else Day.label(t.day, m.today))
    t.time?.let {
        if (isNotEmpty()) append(" · ")
        append(Day.formatTime(it, use24))
    }
    if (withSteps && t.subtasks.isNotEmpty()) {
        if (isNotEmpty()) append(" · ")
        append("${t.subtasksDone}/${t.subtasks.size}")
    }
}

private fun overdue(t: Task, m: Model): Boolean = Day.isDated(t.day) && t.day < m.today

@Composable
private fun ListWidgetContent(state: PlannerState, appWidgetId: Int) {
    val context = LocalContext.current
    val size = LocalSize.current
    val m = model(state, appWidgetId)
    val style = state.settings.widget
    val bg = WidgetArt.background(context, size.width.value, size.height.value, style, if (m.total == 0) 0.3f else m.fraction, palette = m.palette)
    val use24 = DateFormat.is24HourFormat(context)

    Box(
        GlanceModifier
            .fillMaxSize()
            .background(ImageProvider(bg), ContentScale.FillBounds)
            .appWidgetBackground(),
    ) {
        when {
            size.height < 100.dp -> StripLayout(m, use24, size.width.value)
            size.width < 200.dp -> SmallLayout(m, use24, size.height.value)
            size.height < 210.dp -> MediumLayout(m, use24, size.width.value, size.height.value)
            else -> LargeLayout(m, state, style.showDone, use24, size.width.value)
        }
    }
}

// =================================================================== pieces

@Composable
private fun RingCount(m: Model, sizeDp: Float, stroke: Float, fontSp: Float, label: String = "${m.left}") {
    val context = LocalContext.current
    Box(GlanceModifier.size(sizeDp.dp), contentAlignment = Alignment.Center) {
        Image(
            ImageProvider(WidgetArt.ring(context, sizeDp, m.fraction, m.palette, stroke)),
            contentDescription = "${m.done.size} of ${m.total} done",
            modifier = GlanceModifier.fillMaxSize(),
        )
        Text(
            label,
            style = TextStyle(color = color(m.palette.text), fontSize = fontSp.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
            maxLines = 1,
        )
    }
}

@Composable
private fun Check(t: Task, m: Model, sizeDp: Float) {
    val context = LocalContext.current
    val ring = if (!t.done && overdue(t, m)) EMBER else null
    Image(
        ImageProvider(WidgetArt.check(context, t.done, m.palette, sizeDp, ring)),
        contentDescription = if (t.done) "Mark ${t.title} not done" else "Mark ${t.title} done",
        modifier = GlanceModifier.size((sizeDp + 10f).dp).padding(5.dp).clickable(toggle(t)),
    )
}

@Composable
private fun Plus(m: Model, sizeDp: Float) {
    val context = LocalContext.current
    Image(
        ImageProvider(WidgetArt.plus(context, m.palette, sizeDp)),
        contentDescription = "Add to ${m.title}",
        modifier = GlanceModifier.size(sizeDp.dp).clickable(addTask(context, m.addDay, m.addCategory)),
    )
}

@Composable
private fun PriorityTick(p: Priority) {
    if (p == Priority.NONE) return
    Spacer(GlanceModifier.width(6.dp))
    Box(GlanceModifier.width(3.dp).height(14.dp).cornerRadius(2.dp).background(color(WidgetPalettes.priority(p)))) {}
}

/** The list switcher: a dot, the name and a small arrow. Tap to step to the next list. */
@Composable
private fun SourcePill(m: Model, maxChars: Int = 14) {
    Row(
        GlanceModifier
            .cornerRadius(14.dp)
            .background(color(withAlpha(m.palette.accent, 0.16f)))
            .clickable(cycle(m.appWidgetId))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(GlanceModifier.size(7.dp).cornerRadius(4.dp).background(color(m.dotArgb))) {}
        Spacer(GlanceModifier.width(6.dp))
        Text(
            (if (m.listId == null) "Today" else m.title).take(maxChars) + "  ▾",
            style = TextStyle(color = color(m.palette.text), fontSize = 12.sp, fontWeight = FontWeight.Medium),
            maxLines = 1,
        )
    }
}

@Composable
private fun DayPill(label: String, selected: Boolean, m: Model, tomorrow: Boolean) {
    Box(
        GlanceModifier
            .cornerRadius(14.dp)
            .background(color(if (selected) withAlpha(m.palette.accent, 0.30f) else 0x14FFFFFF))
            .clickable(
                actionRunCallback<SetWidgetDayAction>(
                    actionParametersOf(WidgetKeys.widgetId to m.appWidgetId, WidgetKeys.tomorrow to tomorrow),
                ),
            )
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            label,
            style = TextStyle(
                color = color(if (selected) m.palette.text else m.palette.muted),
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
        )
    }
}

@Composable
private fun EmptyNote(m: Model, text: String, modifier: GlanceModifier) {
    val context = LocalContext.current
    Box(modifier.clickable(addTask(context, m.addDay, m.addCategory)), contentAlignment = Alignment.Center) {
        Text(text, style = TextStyle(color = color(m.palette.muted), fontSize = 12.sp, textAlign = TextAlign.Center))
    }
}

private fun emptyText(m: Model): String = when {
    m.listId != null && m.done.isNotEmpty() -> "All done in ${m.title} ✓"
    m.listId != null -> "Nothing in ${m.title} yet. Tap to add."
    m.tomorrow -> "Plan tomorrow — tap to add."
    m.done.isNotEmpty() -> "All clear ✓"
    else -> "Nothing planned. Tap to add."
}

// =================================================================== Strip · 4 × 1

@Composable
private fun StripLayout(m: Model, use24: Boolean, widthDp: Float) {
    val context = LocalContext.current
    val next = m.next
    Row(
        GlanceModifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(GlanceModifier.clickable(cycle(m.appWidgetId))) { RingCount(m, 40f, 3.5f, 13f) }
        Spacer(GlanceModifier.width(10.dp))
        Column(GlanceModifier.defaultWeight().clickable(openList(context, m.listId))) {
            Text(
                (m.title + " · " + if (m.left == 0) "clear" else "${m.left} left").uppercase(),
                style = TextStyle(color = color(m.palette.accent), fontSize = 10.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
            Text(
                next?.title ?: if (m.done.isNotEmpty()) "All done — nice." else "Nothing planned",
                style = TextStyle(color = color(m.palette.text), fontSize = 15.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
            val meta = next?.let { metaOf(it, m, use24, withSteps = false) }.orEmpty()
            if (meta.isNotEmpty()) {
                Text(
                    meta,
                    style = TextStyle(color = color(if (next != null && overdue(next, m)) EMBER else m.palette.muted), fontSize = 11.sp),
                    maxLines = 1,
                )
            }
        }
        if (next != null) {
            Spacer(GlanceModifier.width(4.dp))
            Check(next, m, 24f)
        }
        if (widthDp >= 220f) {
            Spacer(GlanceModifier.width(4.dp))
            Plus(m, 30f)
        }
    }
}

// =================================================================== Small · 2 × 2

@Composable
private fun SmallLayout(m: Model, use24: Boolean, heightDp: Float) {
    val context = LocalContext.current
    val rowH = 27f
    val fit = ((heightDp - 62f) / rowH).toInt().coerceIn(1, 8)
    val shown = m.open.take(fit)
    val more = m.open.size - shown.size
    Column(GlanceModifier.fillMaxSize().padding(start = 12.dp, end = 10.dp, top = 11.dp, bottom = 8.dp)) {
        Row(
            GlanceModifier.fillMaxWidth().clickable(cycle(m.appWidgetId)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(GlanceModifier.defaultWeight()) {
                Text(
                    (if (m.listId == null) Day.short(m.day) else m.eyebrow).uppercase(),
                    style = TextStyle(color = color(m.palette.accent), fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
                Text(
                    m.title + "  ▾",
                    style = TextStyle(color = color(m.palette.text), fontSize = 15.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
            }
            RingCount(m, 32f, 3f, 11f)
        }
        Spacer(GlanceModifier.height(6.dp))
        if (shown.isEmpty()) {
            EmptyNote(m, emptyText(m), GlanceModifier.fillMaxWidth().defaultWeight())
        } else {
            Column(GlanceModifier.fillMaxWidth().defaultWeight()) {
                shown.forEach { t ->
                    Row(GlanceModifier.fillMaxWidth().height(rowH.dp), verticalAlignment = Alignment.CenterVertically) {
                        Check(t, m, 16f)
                        Spacer(GlanceModifier.width(2.dp))
                        Text(
                            t.title,
                            style = TextStyle(color = color(m.palette.text), fontSize = 12.5.sp),
                            maxLines = 1,
                            modifier = GlanceModifier.defaultWeight().clickable(openList(context, m.listId)),
                        )
                        PriorityTick(t.priority)
                    }
                }
            }
            if (more > 0) {
                Text(
                    "+$more more",
                    style = TextStyle(color = color(m.palette.muted), fontSize = 10.5.sp, fontWeight = FontWeight.Medium),
                    modifier = GlanceModifier.padding(start = 6.dp).clickable(openList(context, m.listId)),
                )
            }
        }
    }
}

// =================================================================== Medium · 4 × 2

@Composable
private fun MediumLayout(m: Model, use24: Boolean, widthDp: Float, heightDp: Float) {
    val context = LocalContext.current
    val leftW = (widthDp * 0.36f).coerceIn(104f, 150f)
    val rowH = 29f
    val fit = ((heightDp - 50f) / rowH).toInt().coerceIn(1, 8)
    val shown = m.open.take(fit)
    val more = m.open.size - shown.size
    Row(GlanceModifier.fillMaxSize().padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 10.dp)) {
        // Left: what this is and how it's going.
        Column(GlanceModifier.width(leftW.dp).fillMaxHeight()) {
            Column(GlanceModifier.fillMaxWidth().clickable(cycle(m.appWidgetId))) {
                Text(
                    (if (m.listId == null) Day.short(m.day) else m.eyebrow).uppercase(),
                    style = TextStyle(color = color(m.palette.accent), fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
                Text(
                    m.title + " ▾",
                    style = TextStyle(color = color(m.palette.text), fontSize = 17.sp, fontWeight = FontWeight.Bold),
                    maxLines = 2,
                )
            }
            Spacer(GlanceModifier.defaultWeight())
            Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.clickable(openList(context, m.listId))) {
                RingCount(m, 46f, 4f, 15f)
                Spacer(GlanceModifier.width(8.dp))
                Column {
                    Text(
                        if (m.left == 0) "clear" else "left",
                        style = TextStyle(color = color(m.palette.text), fontSize = 12.sp, fontWeight = FontWeight.Medium),
                    )
                    Text("${m.done.size} done", style = TextStyle(color = color(m.palette.muted), fontSize = 10.5.sp))
                }
            }
        }
        Spacer(GlanceModifier.width(10.dp))
        Box(GlanceModifier.width(1.dp).fillMaxHeight().background(color(0x1FFFFFFF))) {}
        Spacer(GlanceModifier.width(8.dp))
        // Right: the next items, tickable.
        Column(GlanceModifier.defaultWeight().fillMaxHeight()) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when {
                        m.missed > 0 -> "${m.missed} from earlier"
                        m.left == 0 -> "Nothing left"
                        else -> "Up next"
                    },
                    style = TextStyle(color = color(if (m.missed > 0) EMBER else m.palette.muted), fontSize = 10.5.sp, fontWeight = FontWeight.Medium),
                    modifier = GlanceModifier.defaultWeight().clickable(openList(context, m.listId)),
                    maxLines = 1,
                )
                Plus(m, 24f)
            }
            if (shown.isEmpty()) {
                EmptyNote(m, emptyText(m), GlanceModifier.fillMaxWidth().defaultWeight())
            } else {
                Column(GlanceModifier.fillMaxWidth().defaultWeight()) {
                    shown.forEach { t ->
                        Row(GlanceModifier.fillMaxWidth().height(rowH.dp), verticalAlignment = Alignment.CenterVertically) {
                            Check(t, m, 17f)
                            Spacer(GlanceModifier.width(2.dp))
                            Text(
                                t.title,
                                style = TextStyle(color = color(m.palette.text), fontSize = 13.sp),
                                maxLines = 1,
                                modifier = GlanceModifier.defaultWeight().clickable(openList(context, m.listId)),
                            )
                            val meta = metaOf(t, m, use24, withSteps = false)
                            if (meta.isNotEmpty()) {
                                Spacer(GlanceModifier.width(6.dp))
                                Text(
                                    meta,
                                    style = TextStyle(color = color(if (overdue(t, m)) EMBER else m.palette.muted), fontSize = 10.5.sp),
                                    maxLines = 1,
                                )
                            }
                            PriorityTick(t.priority)
                        }
                    }
                }
                if (more > 0) {
                    Text(
                        "+$more more",
                        style = TextStyle(color = color(m.palette.muted), fontSize = 10.5.sp, fontWeight = FontWeight.Medium),
                        modifier = GlanceModifier.padding(start = 8.dp).clickable(openList(context, m.listId)),
                    )
                }
            }
        }
    }
}

// =================================================================== Large · 4 × 4

/** One line in the large widget's list. */
private sealed class Line(val key: String) {
    class Header(val name: String, val colorArgb: Int, val left: Int, k: String) : Line("h-$k")
    class Sub(val name: String, val colorArgb: Int, val left: Int, k: String) : Line("s-$k")
    class Item(val task: Task, val indent: Boolean) : Line("t-" + task.id)
    class Step(val task: Task, val step: Subtask, val indent: Boolean) : Line("p-" + task.id + "-" + step.id)
    class DoneDivider(val count: Int) : Line("done")
}

private fun buildLines(state: PlannerState, m: Model, showDone: Boolean): List<Line> {
    val out = ArrayList<Line>()
    fun addTask(t: Task, indent: Boolean) {
        out += Line.Item(t, indent)
        if (!t.done) t.subtasks.take(6).forEach { st -> out += Line.Step(t, st, indent) }
    }
    if (m.listId == null) {
        if (state.categories.isEmpty()) {
            m.open.forEach { addTask(it, false) }
        } else {
            for (g in PlannerLogic.groupByCategory(state, m.open)) {
                val c = g.category
                val argb = c?.let { CategoryPalette.argb(it.color) } ?: m.palette.muted
                out += Line.Header(c?.name ?: "Inbox", argb, g.tasks.size, c?.id ?: "none")
                for (sg in g.subs) {
                    val sub = sg.sub
                    if (sub != null) out += Line.Sub(sub.name, argb, sg.tasks.size, sub.id)
                    sg.tasks.forEach { addTask(it, sub != null) }
                }
            }
        }
    } else {
        for (sec in PlannerLogic.sections(state, m.listId, m.open)) {
            val sub = sec.sub
            if (sub != null) {
                if (sec.tasks.isEmpty()) continue
                out += Line.Sub(sub.name, m.dotArgb, sec.tasks.size, sub.id)
            }
            sec.tasks.forEach { addTask(it, sub != null) }
        }
    }
    if (showDone && m.done.isNotEmpty()) {
        if (m.open.isNotEmpty()) out += Line.DoneDivider(m.done.size)
        m.done.take(12).forEach { out += Line.Item(it, false) }
    }
    return out
}

@Composable
private fun LargeLayout(m: Model, state: PlannerState, showDone: Boolean, use24: Boolean, widthDp: Float) {
    val context = LocalContext.current
    val lines = buildLines(state, m, showDone)
    Column(GlanceModifier.fillMaxSize().padding(start = 14.dp, end = 12.dp, top = 13.dp, bottom = 6.dp)) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(GlanceModifier.defaultWeight().clickable(openList(context, m.listId))) {
                Text(
                    m.eyebrow,
                    style = TextStyle(color = color(m.palette.accent), fontSize = 10.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
                Text(
                    m.title,
                    style = TextStyle(color = color(m.palette.text), fontSize = 22.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
                Text(
                    buildList {
                        add(if (m.left == 0) "Nothing left" else "${m.left} left")
                        if (m.done.isNotEmpty()) add("${m.done.size} done")
                    }.joinToString(" · "),
                    style = TextStyle(color = color(m.palette.muted), fontSize = 11.sp),
                    maxLines = 1,
                )
            }
            Box(GlanceModifier.clickable(openList(context, m.listId))) {
                RingCount(m, 50f, 4.5f, 12f, if (m.total == 0) "–" else "${m.done.size}/${m.total}")
            }
        }
        Spacer(GlanceModifier.height(6.dp))
        Image(
            ImageProvider(WidgetArt.bar(context, widthDp - 26f, 4f, m.fraction, m.palette)),
            contentDescription = null,
            modifier = GlanceModifier.fillMaxWidth().height(4.dp),
            contentScale = ContentScale.FillBounds,
        )
        Spacer(GlanceModifier.height(8.dp))
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (m.hasLists) {
                SourcePill(m, if (widthDp < 260f) 9 else 14)
                Spacer(GlanceModifier.width(6.dp))
            }
            if (m.listId == null && widthDp >= 240f) {
                DayPill("Today", !m.tomorrow, m, false)
                Spacer(GlanceModifier.width(5.dp))
                DayPill(if (widthDp < 290f) "Tmrw" else "Tomorrow", m.tomorrow, m, true)
            }
            Spacer(GlanceModifier.defaultWeight())
            Plus(m, 30f)
        }
        if (m.missed > 0) {
            Spacer(GlanceModifier.height(6.dp))
            Row(
                GlanceModifier
                    .fillMaxWidth()
                    .cornerRadius(12.dp)
                    .background(color(withAlpha(EMBER, 0.14f)))
                    .clickable(openList(context, null))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${m.missed} couldn't get done earlier",
                    style = TextStyle(color = color(EMBER), fontSize = 12.sp, fontWeight = FontWeight.Medium),
                    modifier = GlanceModifier.defaultWeight(),
                    maxLines = 1,
                )
                Text("Plan ›", style = TextStyle(color = color(EMBER), fontSize = 12.sp, fontWeight = FontWeight.Bold))
            }
        }
        Spacer(GlanceModifier.height(4.dp))
        if (lines.isEmpty()) {
            EmptyNote(m, emptyText(m), GlanceModifier.fillMaxWidth().defaultWeight())
        } else {
            LazyColumn(GlanceModifier.fillMaxWidth().defaultWeight()) {
                items(lines, itemId = { it.key.hashCode().toLong() }) { line ->
                    when (line) {
                        is Line.Header -> HeaderRow(line, m)
                        is Line.Sub -> SubRow(line, m)
                        is Line.Item -> TaskRow(line.task, line.indent, m, use24)
                        is Line.Step -> StepRow(line, m)
                        is Line.DoneDivider -> DoneRow(line, m)
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderRow(h: Line.Header, m: Model) {
    Row(GlanceModifier.fillMaxWidth().padding(top = 9.dp, bottom = 1.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(GlanceModifier.size(8.dp).cornerRadius(4.dp).background(color(h.colorArgb))) {}
        Spacer(GlanceModifier.width(7.dp))
        Text(
            h.name.uppercase(),
            style = TextStyle(color = color(h.colorArgb), fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
        )
        Text("${h.left} left", style = TextStyle(color = color(m.palette.muted), fontSize = 10.sp))
    }
}

@Composable
private fun SubRow(s: Line.Sub, m: Model) {
    Row(GlanceModifier.fillMaxWidth().padding(start = 8.dp, top = 6.dp, bottom = 1.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("›", style = TextStyle(color = color(s.colorArgb), fontSize = 12.sp, fontWeight = FontWeight.Bold))
        Spacer(GlanceModifier.width(6.dp))
        Text(
            s.name,
            style = TextStyle(color = color(m.palette.text), fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
        )
        Text("${s.left}", style = TextStyle(color = color(withAlpha(s.colorArgb, 0.85f)), fontSize = 10.sp))
    }
}

@Composable
private fun TaskRow(t: Task, indent: Boolean, m: Model, use24: Boolean) {
    val context = LocalContext.current
    val meta = metaOf(t, m, use24)
    Row(
        GlanceModifier.fillMaxWidth().padding(start = if (indent) 12.dp else 0.dp, top = 1.dp, bottom = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Check(t, m, 19f)
        Spacer(GlanceModifier.width(3.dp))
        Column(GlanceModifier.defaultWeight().clickable(openList(context, m.listId))) {
            Text(
                t.title,
                style = TextStyle(
                    color = color(if (t.done) m.palette.muted else m.palette.text),
                    fontSize = 14.sp,
                    fontWeight = if (t.done) FontWeight.Normal else FontWeight.Medium,
                    textDecoration = if (t.done) TextDecoration.LineThrough else null,
                ),
                maxLines = 2,
            )
            if (meta.isNotEmpty() && !t.done) {
                Text(
                    meta,
                    style = TextStyle(color = color(if (overdue(t, m)) EMBER else m.palette.muted), fontSize = 11.sp),
                    maxLines = 1,
                )
            }
        }
        if (!t.done) PriorityTick(t.priority)
    }
}

@Composable
private fun StepRow(s: Line.Step, m: Model) {
    val context = LocalContext.current
    Row(
        GlanceModifier
            .fillMaxWidth()
            .padding(start = if (s.indent) 40.dp else 28.dp)
            .clickable(
                actionRunCallback<ToggleStepAction>(
                    actionParametersOf(WidgetKeys.taskId to s.task.id, WidgetKeys.stepId to s.step.id),
                ),
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            ImageProvider(WidgetArt.check(context, s.step.done, m.palette, 14f)),
            contentDescription = if (s.step.done) "Mark step not done" else "Mark step done",
            modifier = GlanceModifier.size(22.dp).padding(4.dp),
        )
        Spacer(GlanceModifier.width(2.dp))
        Text(
            s.step.title,
            style = TextStyle(
                color = color(if (s.step.done) m.palette.muted else withAlpha(m.palette.text, 0.88f)),
                fontSize = 12.sp,
                textDecoration = if (s.step.done) TextDecoration.LineThrough else null,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun DoneRow(d: Line.DoneDivider, m: Model) {
    Row(GlanceModifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "DONE · ${d.count}",
            style = TextStyle(color = color(m.palette.accent), fontSize = 10.sp, fontWeight = FontWeight.Bold),
        )
    }
}
