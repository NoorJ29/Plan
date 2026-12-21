package com.borealis.planner.ui.plan

import android.text.format.DateFormat
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.borealis.planner.R
import com.borealis.planner.ui.components.GlassChip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import com.borealis.planner.data.Day
import com.borealis.planner.data.PlannerLogic
import com.borealis.planner.data.PlannerState
import com.borealis.planner.data.PlannerStore
import com.borealis.planner.data.Priority
import com.borealis.planner.data.Task
import com.borealis.planner.ui.components.Celebration
import com.borealis.planner.ui.components.ConfirmRepeatDelete
import com.borealis.planner.ui.components.DateDialog
import com.borealis.planner.ui.components.Eyebrow
import com.borealis.planner.ui.components.GlowButton
import com.borealis.planner.ui.components.IconOrb
import com.borealis.planner.ui.components.PillButton
import com.borealis.planner.ui.components.SectionHeader
import com.borealis.planner.ui.components.ToastData
import com.borealis.planner.ui.components.Tone
import com.borealis.planner.ui.components.glass
import com.borealis.planner.ui.components.pressable
import com.borealis.planner.ui.components.rememberHaptics
import com.borealis.planner.ui.components.rememberNowMinutes
import com.borealis.planner.ui.theme.Aurora
import com.borealis.planner.ui.theme.Readout
import com.borealis.planner.ui.theme.Unbounded

@Composable
fun PlanScreen(
    state: PlannerState,
    today: Long,
    day: Long,
    onSelectDay: (Long) -> Unit,
    onAdd: (String?) -> Unit,
    onEdit: (String) -> Unit,
    onOpenList: (String) -> Unit,
    onOpenSettings: () -> Unit,
    store: PlannerStore,
    showToast: (ToastData) -> Unit,
    topBanner: (@Composable () -> Unit)? = null,
) {
    LaunchedEffect(day, today) {
        if (day != today && day != today + 1) onSelectDay(today)
        store.ensureDay(day)
    }
    val open = remember(state, day) { PlannerLogic.openOn(state, day) }
    val done = remember(state, day) { PlannerLogic.doneOn(state, day) }
    val missed = remember(state, day, today) { if (day == today) PlannerLogic.missed(state, today) else emptyList() }
    val dayTasks = remember(state, day) { PlannerLogic.dayTasks(state, day) }
    val progress = PlannerLogic.progress(state, day)
    val grouped = state.categories.isNotEmpty()
    val labelOf: (Task) -> String? = { t -> PlannerLogic.pathLabel(state, t.categoryId) }
    val tintOf: (Task) -> Color? = { t -> categoryColor(state, t.categoryId) }

    var showDone by rememberSaveable { mutableStateOf(true) }
    var expandedId by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf<Task?>(null) }
    var celebrate by remember { mutableIntStateOf(0) }
    var lastLeft by remember(day) { mutableIntStateOf(progress.left) }
    LaunchedEffect(progress.left, progress.total, day) {
        if (day == today && progress.total > 0 && progress.left == 0 && lastLeft > 0) celebrate++
        lastLeft = progress.left
    }

    val context = LocalContext.current
    val use24 = DateFormat.is24HourFormat(context)
    val now by rememberNowMinutes()
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val cb = remember(store, today) {
        CardCallbacks(
            toggle = { t -> store.toggleDone(t.id) },
            subtask = { t, sid -> store.toggleSubtask(t.id, sid) },
            move = { t, to ->
                store.move(t.id, to)
                showToast(ToastData("Moved to ${Day.label(to, today)}", "Undo") { store.replace(t) })
            },
            letGo = { t ->
                store.letGo(t.id)
                showToast(ToastData("Let go of “${t.title}”", "Undo") { store.replace(t) })
            },
            delete = { t ->
                if (t.isRecurring) {
                    confirmDelete = t
                } else {
                    store.delete(t.id, false)
                    showToast(ToastData("Deleted “${t.title}”", "Undo") { store.restore(t) })
                }
            },
            edit = { t -> onEdit(t.id) },
        )
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = top + 16.dp, bottom = bottom + 180.dp),
        ) {
            if (topBanner != null && day == today) {
                item(key = "banner") { topBanner() }
            }
            item(key = "header") {
                PlanHeader(state, today, day, progress, dayTasks, missed.size, now, use24, onOpenSettings)
            }
            item(key = "switcher") {
                DaySwitcher(today, day, onSelectDay, Modifier.padding(top = 20.dp, bottom = 4.dp))
            }

            if (missed.isNotEmpty()) {
                item(key = "missed-header") {
                    SectionHeader("Couldn't finish", count = missed.size, color = Aurora.Ember) {
                        PillButton(
                            "Move all here",
                            {
                                store.moveAllMissed(today)
                                showToast(ToastData("Moved ${missed.size} to today"))
                            },
                            icon = R.drawable.ic_arrow_right,
                            tone = Tone.Warm,
                        )
                    }
                }
                items(missed, key = { it.id }) { t ->
                    TaskCard(
                        t, CardMode.Missed, today, use24, now,
                        expanded = expandedId == t.id,
                        onExpand = { expandedId = if (expandedId == t.id) null else t.id },
                        cb = cb,
                        modifier = Modifier.animateItem(),
                        category = labelOf(t),
                        categoryTint = tintOf(t),
                    )
                }
            }
            if (open.isEmpty() && done.isEmpty() && missed.isEmpty()) {
                item(key = "empty") { EmptyDay(day, today) { onAdd(null) } }
            }
            if (open.isNotEmpty()) {
                if (!grouped) {
                    item(key = "open-header") {
                        SectionHeader(if (day < today) "Not done" else "To do", count = open.size)
                    }
                }
                if (grouped) {
                    val groups = PlannerLogic.groupByCategory(state, open)
                    val dayInGroup: (String?) -> List<Task> = { gid ->
                        dayTasks.filter { t -> if (gid == null) PlannerLogic.category(state, t.categoryId) == null else PlannerLogic.inCategory(state, t, gid) }
                    }
                    for (g in groups) {
                        val key = g.category?.id ?: "none"
                        val color = g.category?.let { categoryColor(it.color) } ?: Aurora.Mist
                        val isCollapsed = key in state.collapsed
                        item(key = "g-$key") {
                            val all = dayInGroup(g.category?.id)
                            CategoryHeader(
                                name = g.category?.name ?: "Inbox",
                                color = color,
                                open = g.tasks.size,
                                done = all.count { it.done },
                                total = all.size,
                                collapsed = isCollapsed,
                                onToggle = { store.toggleCollapsed(key) },
                                onAdd = { onAdd(g.category?.id) },
                                onOpen = { onOpenList(g.category?.id ?: PlannerLogic.INBOX) },
                                modifier = Modifier.animateItem(),
                            )
                        }
                        if (!isCollapsed) {
                            for (sg in g.subs) {
                                val sub = sg.sub
                                if (sub != null) {
                                    item(key = "s-${sub.id}") { SubHeader(sub.name, color, sg.tasks.size, Modifier.animateItem()) }
                                }
                                items(sg.tasks, key = { it.id }) { t ->
                                    TaskCard(
                                        t, CardMode.Open, today, use24, now,
                                        expanded = expandedId == t.id,
                                        onExpand = { expandedId = if (expandedId == t.id) null else t.id },
                                        cb = cb,
                                        modifier = Modifier.animateItem(),
                                        indent = if (sub != null) 14.dp else 0.dp,
                                    )
                                }
                            }
                        }
                    }
                } else {
                    items(open, key = { it.id }) { t ->
                        TaskCard(
                            t, CardMode.Open, today, use24, now,
                            expanded = expandedId == t.id,
                            onExpand = { expandedId = if (expandedId == t.id) null else t.id },
                            cb = cb,
                            modifier = Modifier.animateItem(),
                            category = labelOf(t),
                            categoryTint = tintOf(t),
                        )
                    }
                }
            }
            if (done.isNotEmpty()) {
                item(key = "done-header") {
                    SectionHeader("Done", count = done.size, color = Aurora.Borealis) {
                        Text(
                            if (showDone) "Hide" else "Show",
                            style = MaterialTheme.typography.labelLarge,
                            color = Aurora.Mist,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showDone = !showDone }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
                if (showDone) {
                    items(done, key = { it.id }) { t ->
                        TaskCard(
                            t, CardMode.Done, today, use24, now,
                            expanded = expandedId == t.id,
                            onExpand = { expandedId = if (expandedId == t.id) null else t.id },
                            cb = cb,
                            modifier = Modifier.animateItem(),
                            category = labelOf(t),
                            categoryTint = tintOf(t),
                        )
                    }
                }
            }
        }

        AddOrb({ onAdd(null) }, Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = bottom + 92.dp))
        Celebration(celebrate, Modifier.fillMaxSize())
    }

    confirmDelete?.let { t ->
        ConfirmRepeatDelete(
            onJustThis = {
                store.delete(t.id, false)
                confirmDelete = null
                showToast(ToastData("Removed this day only"))
            },
            onWhole = {
                store.delete(t.id, true)
                confirmDelete = null
                showToast(ToastData("“${t.title}” won't repeat any more"))
            },
            onDismiss = { confirmDelete = null },
        )
    }
}

// ================================================================== categories

@Composable
private fun CategoryHeader(
    name: String,
    color: Color,
    open: Int,
    done: Int,
    total: Int,
    collapsed: Boolean,
    onToggle: () -> Unit,
    onAdd: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    Row(
        modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable { haptics.tick(); onOpen() }
            .padding(start = 6.dp, end = 0.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(12.dp))
        Text(name, style = MaterialTheme.typography.titleMedium, color = Aurora.Frost, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        Spacer(Modifier.width(8.dp))
        Text("$open", style = Readout.copy(fontSize = 14.sp), color = Aurora.Mist)
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.size(40.dp).clip(CircleShape).clickable { haptics.tick(); onAdd() },
            contentAlignment = Alignment.Center,
        ) { Icon(painterResource(R.drawable.ic_add), "Add a task to $name", tint = Aurora.Mist, modifier = Modifier.size(18.dp)) }
        Box(
            Modifier.size(40.dp).clip(CircleShape).clickable { haptics.tick(); onToggle() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(if (collapsed) R.drawable.ic_chevron_right else R.drawable.ic_chevron_down),
                if (collapsed) "Show $name" else "Fold $name",
                tint = Aurora.Haze,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SubHeader(name: String, color: Color, count: Int, modifier: Modifier = Modifier) {
    Row(modifier.padding(start = 18.dp, top = 6.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ic_subtask), null, tint = color.copy(alpha = 0.85f), modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(8.dp))
        Text(name, style = MaterialTheme.typography.labelLarge, color = Aurora.Mist, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(8.dp))
        Text("$count", style = Readout, color = color.copy(alpha = 0.8f))
    }
}

// ================================================================== header

@OptIn(ExperimentalTextApi::class)
@Composable
private fun PlanHeader(
    state: PlannerState,
    today: Long,
    day: Long,
    progress: PlannerLogic.Progress,
    dayTasks: List<Task>,
    missedCount: Int,
    now: Int,
    use24: Boolean,
    onOpenSettings: () -> Unit,
) {
    val next = if (day == today) PlannerLogic.nextUp(state, today, now) else null
    val label = Day.label(day, today)
    val phrase = if (day == today || day == today + 1 || day == today - 1) label.lowercase() else label
    val firstTimed = dayTasks.filter { !it.done && it.time != null }.minByOrNull { it.time ?: 0 }

    val title = when (day) {
        today -> "Today"
        today + 1 -> "Tomorrow"
        else -> Day.label(day, today)
    }
    val status = when {
        progress.total == 0 -> "Nothing planned"
        progress.left == 0 -> "All ${progress.total} done"
        day > today -> "${progress.total} planned"
        else -> "${progress.left} of ${progress.total} left"
    }
    val detail = when {
        next != null -> "Next: " + next.title + (next.time?.let { " at " + Day.formatTime(it, use24) } ?: "")
        day > today && firstTimed != null -> "First at " + Day.formatTime(firstTimed.time ?: 0, use24) + ": " + firstTimed.title
        day == today && progress.total == 0 && missedCount > 0 -> "$missedCount left over from before, below."
        else -> null
    }

    Column(Modifier.fillMaxWidth().padding(start = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.displayMedium, color = Aurora.Frost, modifier = Modifier.weight(1f))
            IconOrb(R.drawable.ic_settings, "Settings", onClick = onOpenSettings)
        }
        Text(
            java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM").format(Day.date(day)) + " · " + status,
            style = MaterialTheme.typography.bodyMedium,
            color = Aurora.Mist,
        )
        if (detail != null) {
            Spacer(Modifier.height(2.dp))
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = Aurora.Frost, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (progress.total > 0) {
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Aurora.Line)) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progress.fraction.coerceIn(0.01f, 1f))
                        .clip(RoundedCornerShape(2.dp))
                        .background(Aurora.Borealis),
                )
            }
        }
    }
}

// ================================================================== day switcher

@Composable
private fun DaySwitcher(today: Long, day: Long, onSelect: (Long) -> Unit, modifier: Modifier = Modifier) {
    var picking by remember { mutableStateOf(false) }
    val index = if (day == today + 1) 1 else 0
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(52.dp)
            .glass(RoundedCornerShape(14.dp))
            .padding(4.dp),
    ) {
        val seg = maxWidth / 2
        val x by animateDpAsState(seg * index, spring(dampingRatio = 0.72f, stiffness = 480f), label = "seg")
        val shape = RoundedCornerShape(14.dp)
        Box(
            Modifier
                .offset(x = x)
                .width(seg)
                .fillMaxHeight()
                .clip(shape)
                .background(Aurora.Panel)
                .border(1.dp, Aurora.Line, shape),
        )
        Row(Modifier.fillMaxSize()) {
            Segment("Today", R.drawable.ic_sun, index == 0) { onSelect(today) }
            Segment("Tomorrow", R.drawable.ic_moon, index == 1) { onSelect(today + 1) }
        }
    }
    if (picking) {
        DateDialog(initial = day, onDismiss = { picking = false }, onPick = onSelect)
    }
}

@Composable
private fun RowScope.Segment(label: String, @DrawableRes icon: Int, selected: Boolean, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    val color = if (selected) Aurora.Frost else Aurora.Mist
    Row(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                haptics.tick()
                onClick()
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        Icon(painterResource(icon), null, tint = if (selected) Aurora.Borealis else Aurora.Haze, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = color, maxLines = 1)
    }
}

// ================================================================== empty + add

@Composable
private fun EmptyDay(day: Long, today: Long, onAdd: () -> Unit) {
    val label = Day.label(day, today)
    val phrase = if (day in (today - 1)..(today + 1)) label.lowercase() else label
    Column(
        Modifier
            .padding(top = 20.dp)
            .fillMaxWidth()
            .glass(RoundedCornerShape(28.dp), tint = Aurora.Ion, veil = 0.4f)
            .padding(24.dp),
    ) {
        Icon(painterResource(R.drawable.ic_sparkle), null, tint = Aurora.Ion, modifier = Modifier.size(26.dp))
        Spacer(Modifier.height(14.dp))
        Text(
            if (day >= today) "Nothing planned for $phrase" else "Nothing was planned for $phrase",
            style = MaterialTheme.typography.titleLarge,
            color = Aurora.Frost,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Add what you want to get done. Try typing “Gym 6pm !!” — the time and priority fill themselves in.",
            style = MaterialTheme.typography.bodyMedium,
            color = Aurora.Mist,
        )
        if (day >= today) {
            Spacer(Modifier.height(18.dp))
            GlowButton("Add a task", onAdd, icon = R.drawable.ic_add, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun AddOrb(onClick: () -> Unit, modifier: Modifier = Modifier) {
    com.borealis.planner.ui.lists.AddButton(onClick, modifier.padding(4.dp), "Add a task")
}
