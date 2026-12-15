package com.borealis.planner.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.borealis.planner.MainActivity
import com.borealis.planner.R
import com.borealis.planner.data.Day
import com.borealis.planner.data.PlannerLogic
import com.borealis.planner.data.PlannerStore
import com.borealis.planner.ui.components.AuroraSky
import com.borealis.planner.ui.components.Haptics
import com.borealis.planner.ui.components.LocalHaptics
import com.borealis.planner.ui.components.ToastData
import com.borealis.planner.ui.components.ToastHost
import com.borealis.planner.ui.components.glass
import com.borealis.planner.ui.components.pressable
import com.borealis.planner.ui.lists.ListDetailScreen
import com.borealis.planner.ui.lists.ListsScreen
import com.borealis.planner.ui.lists.UpcomingScreen
import com.borealis.planner.ui.plan.CategoryManagerSheet
import com.borealis.planner.ui.plan.EditorTarget
import com.borealis.planner.ui.plan.PlanScreen
import com.borealis.planner.ui.plan.TaskEditorSheet
import com.borealis.planner.ui.settings.SettingsScreen
import com.borealis.planner.ui.settings.UpdateBanner
import com.borealis.planner.ui.settings.UpdateSheet
import com.borealis.planner.ui.settings.rememberUpdateController
import com.borealis.planner.ui.theme.Aurora
import com.borealis.planner.update.Updater

enum class Tab(val label: String, @DrawableRes val icon: Int) {
    TODAY("Today", R.drawable.ic_sun),
    LISTS("Lists", R.drawable.ic_folder),
    UPCOMING("Upcoming", R.drawable.ic_calendar),
}

@Composable
fun BorealisRoot(store: PlannerStore, addRequest: MutableState<Long?>, openRequest: MutableState<String?>) {
    val state by store.state.collectAsStateWithLifecycle()
    val today = if (state.lastRollover > 0) state.lastRollover else Day.today()

    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    var day by rememberSaveable { mutableLongStateOf(today) }
    var seenToday by rememberSaveable { mutableLongStateOf(today) }
    /** The list open on top of the tabs: a category id, [PlannerLogic.INBOX], or null. */
    var openList by rememberSaveable { mutableStateOf<String?>(null) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var editor by remember { mutableStateOf<EditorTarget?>(null) }
    var managingCategories by remember { mutableStateOf(false) }
    val updates = rememberUpdateController(store)
    var toast by remember { mutableStateOf<ToastData?>(null) }
    val showToast: (ToastData) -> Unit = { toast = it }

    // When the date rolls over while you were looking at "today", follow it.
    LaunchedEffect(today) {
        if (day == seenToday) day = today
        seenToday = today
    }
    val requested = addRequest.value
    LaunchedEffect(requested) {
        if (requested != null) {
            val cat = MainActivity.pendingCategory.also { MainActivity.pendingCategory = null }
            if (Day.isDated(requested)) {
                tab = Tab.TODAY
                day = requested
            }
            editor = EditorTarget.New(requested, cat)
            addRequest.value = null
        }
    }
    val open = openRequest.value
    LaunchedEffect(open) {
        if (open != null) {
            settingsOpen = false
            if (open == MainActivity.TODAY) {
                openList = null
                tab = Tab.TODAY
                day = today
            } else {
                tab = Tab.LISTS
                openList = open
            }
            openRequest.value = null
        }
    }
    // A list that was deleted closes itself.
    LaunchedEffect(openList, state.categories) {
        val l = openList
        if (l != null && l != PlannerLogic.INBOX && PlannerLogic.category(state, l) == null) openList = null
    }

    val context = LocalContext.current
    LaunchedEffect(Unit) { if (Updater.shouldAutoCheck(context)) updates.check(auto = true) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    BackHandler(enabled = settingsOpen || openList != null || tab != Tab.TODAY) {
        when {
            settingsOpen -> settingsOpen = false
            openList != null -> openList = null
            else -> tab = Tab.TODAY
        }
    }

    val view = LocalView.current
    val haptics = remember(view, state.settings.haptics) { Haptics(view, state.settings.haptics) }
    val progress = PlannerLogic.progress(state, today)
    val sky = if (progress.total == 0) 0.3f else progress.fraction
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val overlay = settingsOpen || openList != null

    CompositionLocalProvider(LocalHaptics provides haptics) {
        Box(Modifier.fillMaxSize().background(Aurora.Night)) {
            AuroraSky(sky, Modifier.fillMaxSize(), calm = state.settings.calmSky)

            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    (fadeIn(tween(260)) + slideInVertically(tween(300)) { it / 30 }) togetherWith fadeOut(tween(140))
                },
                label = "tabs",
            ) { t ->
                when (t) {
                    Tab.TODAY -> PlanScreen(
                        state = state,
                        today = today,
                        day = day,
                        onSelectDay = { day = it },
                        onAdd = { cat -> editor = EditorTarget.New(day, cat) },
                        onEdit = { editor = EditorTarget.Existing(it) },
                        onOpenList = { openList = it },
                        onOpenSettings = { settingsOpen = true },
                        topBanner = { UpdateBanner(updates, Modifier.padding(bottom = 14.dp)) },
                        store = store,
                        showToast = showToast,
                    )
                    Tab.LISTS -> ListsScreen(
                        state = state,
                        today = today,
                        store = store,
                        onOpenList = { openList = it },
                        onManage = { managingCategories = true },
                        onAdd = { editor = EditorTarget.New(Day.SOMEDAY, null) },
                        onOpenSettings = { settingsOpen = true },
                    )
                    Tab.UPCOMING -> UpcomingScreen(
                        state = state,
                        today = today,
                        store = store,
                        onAdd = { d -> editor = EditorTarget.New(d, null) },
                        onEdit = { editor = EditorTarget.Existing(it) },
                        onOpenSettings = { settingsOpen = true },
                        showToast = showToast,
                    )
                }
            }

            if (!overlay) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(bottomInset + 120.dp)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Aurora.Night.copy(alpha = 0.92f)))),
                )
                GlassNavBar(tab, onSelect = { tab = it }, modifier = Modifier.align(Alignment.BottomCenter))
            }

            AnimatedVisibility(
                visible = openList != null && !settingsOpen,
                enter = slideInHorizontally(tween(320)) { it / 3 } + fadeIn(tween(220)),
                exit = slideOutHorizontally(tween(260)) { it / 3 } + fadeOut(tween(180)),
            ) {
                var shown by remember { mutableStateOf(openList) }
                if (openList != null) shown = openList
                shown?.let { id ->
                    Box(Modifier.fillMaxSize().background(Aurora.Night)) {
                        AuroraSky(0.35f, Modifier.fillMaxSize(), calm = true)
                        ListDetailScreen(
                            state = state,
                            today = today,
                            listId = id,
                            store = store,
                            onBack = { openList = null },
                            onEdit = { editor = EditorTarget.Existing(it) },
                            onAdd = { cat, d -> editor = EditorTarget.New(d, cat) },
                            onManage = { managingCategories = true },
                            showToast = showToast,
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = settingsOpen,
                enter = slideInHorizontally(tween(320)) { it / 3 } + fadeIn(tween(220)),
                exit = slideOutHorizontally(tween(260)) { it / 3 } + fadeOut(tween(180)),
            ) {
                Box(Modifier.fillMaxSize().background(Aurora.Night)) {
                    AuroraSky(0.3f, Modifier.fillMaxSize(), calm = true)
                    SettingsScreen(
                        state = state,
                        store = store,
                        showToast = showToast,
                        updates = updates,
                        onManageCategories = { managingCategories = true },
                        onBack = { settingsOpen = false },
                    )
                }
            }

            ToastHost(
                toast,
                onDismiss = { toast = null },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = bottomInset + if (overlay) 24.dp else 96.dp),
            )
        }

        if (managingCategories) {
            CategoryManagerSheet(state, store) { managingCategories = false }
        }
        UpdateSheet(updates, store)

        editor?.let { target ->
            TaskEditorSheet(
                target = target,
                state = state,
                today = today,
                store = store,
                onDismiss = { editor = null },
                showToast = showToast,
            )
        }
    }
}

@Composable
private fun GlassNavBar(selected: Tab, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 12.dp)
            .fillMaxWidth()
            .height(68.dp)
            .glass(RoundedCornerShape(26.dp), veil = 0.9f, fillAlpha = 0.07f, strokeAlpha = 0.18f)
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Tab.entries.forEach { t ->
            val isSel = t == selected
            val tint by animateColorAsState(if (isSel) Aurora.Borealis else Aurora.Mist, label = "navTint")
            val text by animateColorAsState(if (isSel) Aurora.Frost else Aurora.Haze, label = "navText")
            val haptics = com.borealis.planner.ui.components.rememberHaptics()
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        if (isSel) Brush.verticalGradient(listOf(Aurora.Borealis.copy(alpha = 0.20f), Aurora.Glacier.copy(alpha = 0.06f)))
                        else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent)),
                    )
                    .pressable {
                        if (!isSel) haptics.tick()
                        onSelect(t)
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(painterResource(t.icon), t.label, tint = tint, modifier = Modifier.size(22.dp))
                Spacer(Modifier.height(3.dp))
                Text(t.label, style = MaterialTheme.typography.labelMedium, color = text)
            }
        }
    }
}
