package com.borealis.planner.ui.lists

import android.text.format.DateFormat
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.borealis.planner.R
import com.borealis.planner.data.Category
import com.borealis.planner.data.CategoryPalette
import com.borealis.planner.data.Day
import com.borealis.planner.data.PlannerLogic
import com.borealis.planner.data.PlannerState
import com.borealis.planner.data.PlannerStore
import com.borealis.planner.data.Task
import com.borealis.planner.ui.components.ConfirmRepeatDelete
import com.borealis.planner.ui.components.Eyebrow
import com.borealis.planner.ui.components.GlassChip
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
import com.borealis.planner.ui.plan.CardCallbacks
import com.borealis.planner.ui.plan.CardMode
import com.borealis.planner.ui.plan.InlineNameField
import com.borealis.planner.ui.plan.TaskCard
import com.borealis.planner.ui.plan.categoryColor
import com.borealis.planner.ui.theme.Aurora
import com.borealis.planner.ui.theme.Readout
import com.borealis.planner.ui.theme.Unbounded
import kotlinx.coroutines.launch

// ================================================================== shared bits

/** Card actions shared by the list and upcoming screens. */
@Composable
private fun rememberCallbacks(
    store: PlannerStore,
    today: Long,
    showToast: (ToastData) -> Unit,
    onEdit: (String) -> Unit,
    onAskDelete: (Task) -> Unit,
): CardCallbacks = remember(store, today) {
    CardCallbacks(
        toggle = { t -> store.toggleDone(t.id) },
        subtask = { t, sid -> store.toggleSubtask(t.id, sid) },
        move = { t, to ->
            store.move(t.id, to)
            showToast(ToastData("Planned for ${Day.label(to, today)}", "Undo") { store.replace(t) })
        },
        letGo = { t ->
            store.letGo(t.id)
            showToast(ToastData("Let go of “${t.title}”", "Undo") { store.replace(t) })
        },
        delete = { t ->
            if (t.isRecurring) onAskDelete(t) else {
                store.delete(t.id, false)
                showToast(ToastData("Deleted “${t.title}”", "Undo") { store.restore(t) })
            }
        },
        edit = { t -> onEdit(t.id) },
    )
}

@Composable
private fun RepeatDeleteDialog(task: Task?, store: PlannerStore, showToast: (ToastData) -> Unit, onDone: () -> Unit) {
    val t = task ?: return
    ConfirmRepeatDelete(
        onJustThis = { store.delete(t.id, false); onDone(); showToast(ToastData("Removed this day only")) },
        onWhole = { store.delete(t.id, true); onDone(); showToast(ToastData("“${t.title}” won't repeat any more")) },
        onDismiss = onDone,
    )
}

@Composable
private fun BigTitle(text: String, @Suppress("UNUSED_PARAMETER") colors: List<Color>, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier,
        style = MaterialTheme.typography.displayMedium,
        color = Aurora.Frost,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

/** The add button: a solid accent circle. */
@Composable
fun AddButton(onClick: () -> Unit, modifier: Modifier = Modifier, label: String = "Add task") {
    val haptics = rememberHaptics()
    Box(
        modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(Aurora.Borealis)
            .clickable { haptics.confirm(); onClick() }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(R.drawable.ic_add), null, tint = Aurora.Night, modifier = Modifier.size(26.dp))
    }
}

@Composable
private fun AddOrb(onClick: () -> Unit, modifier: Modifier = Modifier, @Suppress("UNUSED_PARAMETER") color: Color = Aurora.Borealis) {
    AddButton(onClick, modifier.padding(4.dp))
}

/**
 * The fastest way to fill a list: type, press Enter, type the next one. The keyboard stays up.
 * Dates and times typed in ("tomorrow 5pm") are understood; otherwise items have no date.
 */
@Composable
fun QuickAddField(placeholder: String, color: Color, onAdd: (String) -> Unit, modifier: Modifier = Modifier, autoFocus: Boolean = false) {
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(autoFocus) { if (autoFocus) runCatching { focus.requestFocus() } }
    val haptics = rememberHaptics()
    val style = MaterialTheme.typography.bodyLarge.copy(color = Aurora.Frost)
    fun submit() {
        val t = text.trim()
        if (t.isNotEmpty()) {
            haptics.tick()
            onAdd(t)
            text = ""
        }
    }
    Row(
        modifier
            .fillMaxWidth()
            .glass(RoundedCornerShape(14.dp))
            .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_add), null, tint = color, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        BasicTextField(
            value = text,
            onValueChange = { v -> if ('\n' in v) { text = v.replace("\n", ""); submit() } else { text = v.take(200) } },
            singleLine = true,
            textStyle = style,
            cursorBrush = SolidColor(color),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            modifier = Modifier.weight(1f).padding(vertical = 10.dp).focusRequester(focus),
            decorationBox = { inner ->
                Box {
                    if (text.isEmpty()) Text(placeholder, style = style.copy(color = Aurora.Haze), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    inner()
                }
            },
        )
        if (text.isNotBlank()) {
            PillButton("Add", { submit() }, tone = Tone.Accent)
        }
    }
}

private fun summaryText(sum: PlannerLogic.ListSummary): String = buildList {
    add(if (sum.open == 0) "All done" else "${sum.open} open")
    if (sum.today > 0) add("${sum.today} today")
    if (sum.overdue > 0) add("${sum.overdue} overdue")
}.joinToString(" · ")

// ================================================================== Lists overview

@Composable
fun ListsScreen(
    state: PlannerState,
    today: Long,
    store: PlannerStore,
    onOpenList: (String) -> Unit,
    onManage: () -> Unit,
    onAdd: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val tops = remember(state.categories) { PlannerLogic.topCategories(state) }
    val inbox = remember(state, today) { PlannerLogic.listSummary(state, PlannerLogic.INBOX, today) }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var adding by rememberSaveable { mutableStateOf(false) }
    val totalOpen = remember(state, today) { tops.sumOf { PlannerLogic.listSummary(state, it.id, today).open } + inbox.open }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().imePadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = top + 12.dp, bottom = bottom + 170.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "head") {
                Column(Modifier.padding(start = 4.dp, bottom = 6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BigTitle("Lists", emptyList(), Modifier.weight(1f))
                        IconOrb(R.drawable.ic_settings, "Settings", onClick = onOpenSettings)
                    }
                    Text(
                        when {
                            tops.isEmpty() -> "One list for each part of your life, with subcategories inside."
                            totalOpen == 0 -> "Nothing open. Add something below."
                            else -> "$totalOpen open across ${tops.size} ${if (tops.size == 1) "list" else "lists"}"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Aurora.Mist,
                    )
                }
            }
            val suggestions = listOf("Uni", "Work", "Home", "Personal", "Errands").filter { n -> tops.none { it.name.equals(n, ignoreCase = true) } }
            if (tops.size < 3 && suggestions.isNotEmpty()) {
                item(key = "starter") {
                    Column(Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
                        Text(if (tops.isEmpty()) "Start with" else "Add more", style = MaterialTheme.typography.titleSmall, color = Aurora.Frost)
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            suggestions.forEach { n ->
                                GlassChip(n, false, { store.addCategory(n, null, tops.size) }, icon = R.drawable.ic_add)
                            }
                        }
                    }
                }
            }
            items(tops, key = { it.id }) { c ->
                ListBlock(state, c, today, onOpenList)
            }
            item(key = "inbox") {
                InboxRow(inbox) { onOpenList(PlannerLogic.INBOX) }
            }
            item(key = "new") {
                Column(Modifier.padding(top = 6.dp)) {
                    if (adding) {
                        InlineNameField(
                            "New list, e.g. Groceries",
                            onSubmit = { name ->
                                val made = store.addCategory(name, null, tops.size)
                                adding = false
                                made?.let { onOpenList(it.id) }
                            },
                            onCancel = { adding = false },
                        )
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PillButton("New list", { adding = true }, icon = R.drawable.ic_add, tone = Tone.Accent)
                            if (tops.isNotEmpty()) PillButton("Edit lists", onManage, icon = R.drawable.ic_edit)
                        }
                    }
                }
            }
        }
        AddButton(onAdd, Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = bottom + 92.dp), "Add a task")
    }
}

/** One list and its subcategories, as a single block. */
@Composable
private fun ListBlock(state: PlannerState, c: Category, today: Long, onOpenList: (String) -> Unit) {
    val color = categoryColor(c.color)
    val sum = PlannerLogic.listSummary(state, c.id, today)
    val subs = PlannerLogic.subcategories(state, c.id)
    val haptics = rememberHaptics()
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(16.dp))) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { haptics.tick(); onOpenList(c.id) }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(c.name, style = MaterialTheme.typography.titleMedium, color = Aurora.Frost, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val detail = buildList {
                    if (sum.today > 0) add("${sum.today} today")
                    if (sum.overdue > 0) add("${sum.overdue} overdue")
                }.joinToString(" · ")
                if (detail.isNotEmpty()) {
                    Text(detail, style = MaterialTheme.typography.bodySmall, color = if (sum.overdue > 0) Aurora.Ember else Aurora.Mist)
                }
            }
            Text(if (sum.open == 0) "Done" else "${sum.open}", style = Readout.copy(fontSize = 15.sp), color = if (sum.open == 0) Aurora.Borealis else Aurora.Frost)
            Spacer(Modifier.width(6.dp))
            Icon(painterResource(R.drawable.ic_chevron_right), null, tint = Aurora.Haze, modifier = Modifier.size(18.dp))
        }
        subs.forEach { sub ->
            val ss = PlannerLogic.listSummary(state, sub.id, today)
            Box(Modifier.padding(start = 42.dp).fillMaxWidth().height(1.dp).background(Aurora.Line))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { haptics.tick(); onOpenList(sub.id) }
                    .padding(start = 42.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(sub.name, style = MaterialTheme.typography.bodyLarge, color = Aurora.Frost, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (ss.overdue > 0) {
                    Text("${ss.overdue} overdue", style = MaterialTheme.typography.bodySmall, color = Aurora.Ember)
                    Spacer(Modifier.width(10.dp))
                }
                Text("${ss.open}", style = Readout.copy(fontSize = 14.sp), color = Aurora.Mist)
                Spacer(Modifier.width(6.dp))
                Icon(painterResource(R.drawable.ic_chevron_right), null, tint = Aurora.Haze, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun InboxRow(sum: PlannerLogic.ListSummary, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .glass(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_layers), null, tint = Aurora.Mist, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Inbox", style = MaterialTheme.typography.titleMedium, color = Aurora.Frost)
            Text(
                if (sum.open == 0) "Tasks without a list land here" else "Not in a list yet",
                style = MaterialTheme.typography.bodySmall,
                color = Aurora.Mist,
            )
        }
        Text("${sum.open}", style = Readout.copy(fontSize = 15.sp), color = Aurora.Frost)
        Spacer(Modifier.width(6.dp))
        Icon(painterResource(R.drawable.ic_chevron_right), null, tint = Aurora.Haze, modifier = Modifier.size(18.dp))
    }
}

// ================================================================== One list

@Composable
fun ListDetailScreen(
    state: PlannerState,
    today: Long,
    listId: String,
    store: PlannerStore,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onAdd: (String?, Long) -> Unit,
    onManage: () -> Unit,
    showToast: (ToastData) -> Unit,
) {
    val isInbox = listId == PlannerLogic.INBOX
    val cat = if (isInbox) null else PlannerLogic.category(state, listId)
    val parent = cat?.parentId?.let { PlannerLogic.category(state, it) }
    val color = PlannerLogic.colorOf(state, listId)?.let { categoryColor(it) } ?: Aurora.Mist
    val name = PlannerLogic.listName(state, listId)
    val open = remember(state, listId, today) { PlannerLogic.listOpen(state, listId, today) }
    val sections = remember(state, listId, open) { PlannerLogic.sections(state, listId, open) }
    val done = remember(state, listId) { PlannerLogic.listDone(state, listId, System.currentTimeMillis()) }
    val sum = remember(state, listId, today) { PlannerLogic.listSummary(state, listId, today) }
    val categoryForNew: String? = if (isInbox) null else listId

    val context = LocalContext.current
    val use24 = DateFormat.is24HourFormat(context)
    val now by rememberNowMinutes()
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var expandedId by rememberSaveable { mutableStateOf<String?>(null) }
    var showDone by rememberSaveable { mutableStateOf(false) }
    var addingSub by rememberSaveable { mutableStateOf(false) }
    var addingTo by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf<Task?>(null) }
    val cb = rememberCallbacks(store, today, showToast, onEdit) { confirmDelete = it }

    fun quickAdd(text: String, cat: String?) {
        if (store.addToList(text, cat)) {
            val added = store.current.tasks.lastOrNull()
            if (added != null && Day.isDated(added.day)) showToast(ToastData("Added for ${Day.label(added.day, today)}"))
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().imePadding(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = top + 12.dp, bottom = bottom + 150.dp),
        ) {
            item(key = "head") {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconOrb(R.drawable.ic_chevron_left, "Back", onClick = onBack, size = 42.dp)
                        Spacer(Modifier.weight(1f))
                        if (!isInbox) IconOrb(R.drawable.ic_edit, "Edit lists", onClick = onManage, size = 42.dp)
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
                        Spacer(Modifier.width(8.dp))
                        Eyebrow(
                            when {
                                isInbox -> "No list"
                                parent != null -> parent.name + " ›"
                                else -> "List"
                            },
                            color = color,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    BigTitle(name, emptyList())
                    Spacer(Modifier.height(6.dp))
                    Text(summaryText(sum), style = MaterialTheme.typography.bodyLarge, color = Aurora.Mist)
                    if (sum.today + sum.doneToday > 0) {
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Aurora.Line)) {
                                Box(
                                    Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(sum.todayFraction.coerceIn(0.02f, 1f))
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(color),
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Text("${sum.doneToday}/${sum.today + sum.doneToday} today", style = Readout, color = Aurora.Mist)
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    QuickAddField("Add to $name…", color, { quickAdd(it, categoryForNew) })
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Enter adds another. Type “tomorrow” or “5pm” to give it a day.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Aurora.Haze,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
            }

            if (open.isEmpty()) {
                item(key = "empty") {
                    Column(
                        Modifier
                            .padding(top = 18.dp)
                            .fillMaxWidth()
                            .glass(RoundedCornerShape(16.dp))
                            .padding(20.dp),
                    ) {
                        Text(if (done.isEmpty()) "Nothing here yet" else "All done here", style = MaterialTheme.typography.titleMedium, color = Aurora.Frost)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Add items above — they don't need a date. Give one a day when you're ready, and it shows up in Today.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Aurora.Mist,
                        )
                    }
                }
            }

            for (sec in sections) {
                val sub = sec.sub
                if (sub != null) {
                    item(key = "sub-${sub.id}") {
                        Column {
                            Row(
                                Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(painterResource(R.drawable.ic_subtask), null, tint = color, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(sub.name, style = MaterialTheme.typography.titleMedium, color = Aurora.Frost, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                Spacer(Modifier.width(8.dp))
                                Text("${sec.tasks.size}", style = Readout, color = color)
                                Spacer(Modifier.weight(1f))
                                IconOrb(R.drawable.ic_add, "Add to ${sub.name}", onClick = { addingTo = if (addingTo == sub.id) null else sub.id }, size = 34.dp, tint = color)
                            }
                            if (addingTo == sub.id) {
                                QuickAddField("Add to ${sub.name}…", color, { quickAdd(it, sub.id) }, Modifier.padding(top = 4.dp, bottom = 4.dp), autoFocus = true)
                            }
                            if (sec.tasks.isEmpty() && addingTo != sub.id) {
                                Text("Empty", style = MaterialTheme.typography.bodySmall, color = Aurora.Haze, modifier = Modifier.padding(start = 24.dp, bottom = 4.dp))
                            }
                        }
                    }
                } else if (sec.tasks.isNotEmpty() && sections.size > 1) {
                    item(key = "direct") { SectionHeader("In $name", count = sec.tasks.size, color = color) }
                }
                items(sec.tasks, key = { it.id }) { t ->
                    TaskCard(
                        t, if (t.day < today) CardMode.Missed else CardMode.Open, today, use24, now,
                        expanded = expandedId == t.id,
                        onExpand = { expandedId = if (expandedId == t.id) null else t.id },
                        cb = cb,
                        modifier = Modifier.animateItem(),
                        indent = if (sub != null) 12.dp else 0.dp,
                        showDay = true,
                    )
                }
            }

            if (!isInbox && cat?.parentId == null) {
                item(key = "add-sub") {
                    Column {
                    Spacer(Modifier.height(16.dp))
                    if (addingSub) {
                        InlineNameField(
                            "Subcategory, e.g. BIO101",
                            onSubmit = { n -> store.addCategory(n, listId); addingSub = false },
                            onCancel = { addingSub = false },
                        )
                    } else {
                        PillButton("Add subcategory", { addingSub = true }, icon = R.drawable.ic_subtask)
                    }
                    }
                }
            }

            if (done.isNotEmpty()) {
                item(key = "done-head") {
                    SectionHeader("Done this week", count = done.size, color = Aurora.Borealis) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (showDone) "Hide" else "Show",
                                style = MaterialTheme.typography.labelLarge,
                                color = Aurora.Mist,
                                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { showDone = !showDone }.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                            Text(
                                "Clear",
                                style = MaterialTheme.typography.labelLarge,
                                color = Aurora.Flare,
                                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                                    val before = store.current
                                    store.clearDone(listId)
                                    showToast(ToastData("Cleared ${done.size} done", "Undo") { store.update { before } })
                                }.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
                if (showDone) {
                    items(done, key = { "d-" + it.id }) { t ->
                        TaskCard(
                            t, CardMode.Done, today, use24, now,
                            expanded = expandedId == t.id,
                            onExpand = { expandedId = if (expandedId == t.id) null else t.id },
                            cb = cb,
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }
        AddOrb({ onAdd(categoryForNew, Day.SOMEDAY) }, Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = bottom + 18.dp), color = if (isInbox) Aurora.Borealis else color)
    }
    RepeatDeleteDialog(confirmDelete, store, showToast) { confirmDelete = null }
}
