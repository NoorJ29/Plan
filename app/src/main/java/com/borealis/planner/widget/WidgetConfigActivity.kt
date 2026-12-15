package com.borealis.planner.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color as AColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.borealis.planner.R
import com.borealis.planner.data.CategoryPalette
import com.borealis.planner.data.Day
import com.borealis.planner.data.PlannerLogic
import com.borealis.planner.data.PlannerStore
import com.borealis.planner.ui.components.AuroraSky
import com.borealis.planner.ui.components.Eyebrow
import com.borealis.planner.ui.components.glass
import com.borealis.planner.ui.theme.Aurora
import com.borealis.planner.ui.theme.BorealisTheme
import kotlinx.coroutines.launch

/**
 * Opens when a Borealis widget is added (or its settings are opened from the home screen):
 * pick whether it shows Today or one of your lists.
 */
class WidgetConfigActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AColor.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val widgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        // Leaving without choosing still keeps the widget (showing Today).
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        val store = PlannerStore.get(this)
        store.ensureFresh()

        setContent {
            BorealisTheme {
                val state by store.state.collectAsStateWithLifecycle()
                val today = Day.today()
                val current = PlannerLogic.widgetList(state, widgetId)
                val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

                fun choose(listId: String?) {
                    store.setWidgetList(widgetId, listId)
                    lifecycleScope.launch {
                        WidgetUpdater.updateNow(applicationContext)
                        finish()
                    }
                }

                Box(Modifier.fillMaxSize().background(Aurora.Night)) {
                    AuroraSky(0.4f, Modifier.fillMaxSize(), calm = true)
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = top + 24.dp, bottom = bottom + 32.dp),
                    ) {
                        item {
                            Column {
                            Eyebrow("Widget", color = Aurora.Borealis)
                            Spacer(Modifier.height(8.dp))
                            Text("What should it show?", style = MaterialTheme.typography.headlineMedium, color = Aurora.Frost)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "You can switch any time by tapping the list name on the widget.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Aurora.Mist,
                            )
                            Spacer(Modifier.height(18.dp))
                            }
                        }
                        item {
                            val p = PlannerLogic.progress(state, today)
                            Option(
                                "Today",
                                "${p.left} left today · switch to Tomorrow on the widget",
                                Aurora.Borealis,
                                current == null,
                                R.drawable.ic_sun,
                            ) { choose(null) }
                        }
                        val tops = PlannerLogic.topCategories(state)
                        for (c in tops) {
                            item(key = c.id) {
                                Column {
                                val color = Color(CategoryPalette.argb(c.color))
                                val sum = PlannerLogic.listSummary(state, c.id, today)
                                Option(c.name, "${sum.open} open" + if (sum.today > 0) " · ${sum.today} today" else "", color, current == c.id, R.drawable.ic_folder) { choose(c.id) }
                                for (sub in PlannerLogic.subcategories(state, c.id)) {
                                    val ss = PlannerLogic.listSummary(state, sub.id, today)
                                    Option(sub.name, "${ss.open} open", color, current == sub.id, R.drawable.ic_subtask, indent = 26.dp) { choose(sub.id) }
                                }
                                }
                            }
                        }
                        item {
                            Column {
                            val sum = PlannerLogic.listSummary(state, PlannerLogic.INBOX, today)
                            Option("Inbox", "${sum.open} without a list", Aurora.Mist, current == PlannerLogic.INBOX, R.drawable.ic_layers) { choose(PlannerLogic.INBOX) }
                            if (tops.isEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    "Make lists in the app (Lists tab) to show one here.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Aurora.Haze,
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

@Composable
private fun Option(title: String, subtitle: String, color: Color, selected: Boolean, icon: Int, indent: Dp = 0.dp, onClick: () -> Unit) {
    Row(
        Modifier
            .padding(start = indent, top = 5.dp, bottom = 5.dp)
            .fillMaxWidth()
            .glass(RoundedCornerShape(20.dp), tint = color, fillAlpha = if (selected) 0.14f else 0.05f, strokeAlpha = if (selected) 0.4f else 0.14f, veil = 0.4f)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, tint = color, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Aurora.Frost, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Aurora.Mist, maxLines = 1)
        }
        if (selected) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        }
    }
}
