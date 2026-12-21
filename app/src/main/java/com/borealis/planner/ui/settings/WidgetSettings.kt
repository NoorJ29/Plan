package com.borealis.planner.ui.settings

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.borealis.planner.R
import com.borealis.planner.data.PlannerState
import com.borealis.planner.data.PlannerStore
import com.borealis.planner.data.WidgetTheme
import com.borealis.planner.ui.components.AuroraSwitch
import com.borealis.planner.ui.components.Eyebrow
import com.borealis.planner.ui.components.GlassChip
import com.borealis.planner.ui.components.PillButton
import com.borealis.planner.ui.components.SettingRow
import com.borealis.planner.ui.components.ToastData
import com.borealis.planner.ui.components.Tone
import com.borealis.planner.ui.components.glass
import com.borealis.planner.ui.theme.Aurora
import com.borealis.planner.widget.LargeWidgetReceiver
import com.borealis.planner.widget.MediumWidgetReceiver
import com.borealis.planner.widget.SmallWidgetReceiver
import com.borealis.planner.widget.StripWidgetReceiver
import com.borealis.planner.widget.WidgetPalettes

/** One of the four widget sizes, as offered in Settings. */
private data class WidgetSize(val name: String, val cells: String, val blurb: String, @DrawableRes val preview: Int, val receiver: Class<*>, val wide: Boolean)

private val sizes = listOf(
    WidgetSize("Large", "4 × 4", "A whole list, by subcategory, with steps", R.drawable.widget_preview_large, LargeWidgetReceiver::class.java, true),
    WidgetSize("Medium", "4 × 2", "Progress on the left, next items on the right", R.drawable.widget_preview_medium, MediumWidgetReceiver::class.java, true),
    WidgetSize("Small", "2 × 2", "A compact checklist", R.drawable.widget_preview_small, SmallWidgetReceiver::class.java, false),
    WidgetSize("Strip", "4 × 1", "Just the next thing; tick it and the next appears", R.drawable.widget_preview_strip, StripWidgetReceiver::class.java, false),
)

fun pinWidget(context: Context, receiver: Class<*>): Boolean {
    val mgr = AppWidgetManager.getInstance(context)
    if (!mgr.isRequestPinAppWidgetSupported) return false
    return mgr.requestPinAppWidget(ComponentName(context, receiver), null, null)
}

@Composable
fun WidgetSettings(state: PlannerState, store: PlannerStore, showToast: (ToastData) -> Unit) {
    val context = LocalContext.current
    val style = state.settings.widget
    fun pin(w: WidgetSize) {
        if (!pinWidget(context, w.receiver)) {
            showToast(ToastData("Long-press your home screen, tap Widgets, then Borealis › ${w.name} list."))
        }
    }

    Eyebrow("Widgets", Modifier.padding(top = 26.dp, bottom = 6.dp))
    Text(
        "Four sizes. Each shows Today or one of your lists; pick when you add it, or tap the list name on the widget to switch.",
        style = MaterialTheme.typography.bodySmall,
        color = Aurora.Mist,
        modifier = Modifier.padding(bottom = 12.dp),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        sizes.take(2).forEach { w -> SizeCard(w, Modifier.weight(1f)) { pin(w) } }
    }
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        sizes.drop(2).forEach { w -> SizeCard(w, Modifier.weight(1f)) { pin(w) } }
    }

    Spacer(Modifier.height(12.dp))
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(16.dp))) {
        SettingRow("Show ticked items", "Keep today's done items at the bottom of big widgets.", icon = R.drawable.ic_check, iconTint = Aurora.Borealis) {
            AuroraSwitch(style.showDone) { v -> store.settings { it.copy(widget = it.widget.copy(showDone = v)) } }
        }
        Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(1.dp).background(Aurora.Line))
        SettingRow(
            "Today card on the lock screen",
            "A quiet pinned card with what's left today and a Done button. For real lock-screen widgets on a Galaxy, " +
                "use Good Lock › LockStar and add the Strip widget.",
            icon = R.drawable.ic_lock,
            iconTint = Aurora.Ion,
        ) {
            AuroraSwitch(state.settings.lockCard) { v -> store.settings { it.copy(lockCard = v) } }
        }
    }
}

@Composable
private fun SizeCard(w: WidgetSize, modifier: Modifier, onAdd: () -> Unit) {
    Column(
        modifier
            .glass(RoundedCornerShape(16.dp))
            .clickable(onClick = onAdd)
            .padding(12.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1.35f)
                .clip(RoundedCornerShape(12.dp))
                .background(Aurora.Night),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painterResource(w.preview),
                contentDescription = "${w.name} widget preview",
                contentScale = ContentScale.Fit,
                modifier = Modifier.padding(8.dp).fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(w.name, style = MaterialTheme.typography.titleSmall, color = Aurora.Frost)
            Spacer(Modifier.width(6.dp))
            Text(w.cells, style = MaterialTheme.typography.labelMedium, color = Aurora.Glacier)
        }
        Text(w.blurb, style = MaterialTheme.typography.bodySmall, color = Aurora.Mist, maxLines = 2, minLines = 2)
        Spacer(Modifier.height(8.dp))
        PillButton("Add", onAdd, icon = R.drawable.ic_add, tone = Tone.Accent)
    }
}
