package com.drdisagree.xmorphclock.ui.home

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.drdisagree.pixellauncherenhanced.R
import com.drdisagree.xmorphclock.ui.components.GlassDialogFrame
import com.drdisagree.xmorphclock.ui.components.InputField
import com.drdisagree.xmorphclock.ui.components.MarqueeText
import com.drdisagree.xmorphclock.ui.components.fadingEdges
import com.drdisagree.xmorphclock.ui.theme.OnInk
import com.drdisagree.xmorphclock.ui.theme.OnInkMuted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class LaunchableAppOption(
    val packageName: String,
    val label: String,
    val icon: ImageBitmap?
)

@Composable
fun AppIconPickerDialog(
    visible: Boolean,
    initialRequireUnlock: Boolean = true,
    showUnlockToggle: Boolean = true,
    onPick: (packageName: String, label: String, requireUnlock: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var query by remember(visible) { mutableStateOf("") }
    var requireUnlock by remember(visible, initialRequireUnlock) { mutableStateOf(initialRequireUnlock) }
    val apps by produceState<List<LaunchableAppOption>?>(initialValue = null, visible) {
        if (!visible) return@produceState
        value = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val seen = HashSet<String>()
            pm.queryIntentActivities(intent, 0)
                .mapNotNull { info ->
                    val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                    if (!seen.add(pkg)) return@mapNotNull null
                    val label = info.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
                    val bmp = runCatching {
                        val d = info.loadIcon(pm)
                        val out = Bitmap.createBitmap(72, 72, Bitmap.Config.ARGB_8888)
                        val c = Canvas(out)
                        d.setBounds(0, 0, 72, 72)
                        d.draw(c)
                        out.asImageBitmap()
                    }.getOrNull()
                    LaunchableAppOption(pkg, label, bmp)
                }
                .sortedBy { it.label.lowercase() }
        }
    }
    val filtered = remember(apps, query) {
        val list = apps ?: return@remember null
        val q = query.trim().lowercase()
        if (q.isEmpty()) list else list.filter { it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q) }
    }
    GlassDialogFrame(
        visible = visible,
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = stringResource(R.string.app_icon_pick),
                style = MaterialTheme.typography.titleMedium,
                color = OnInk
            )
            InputField(
                value = query,
                hint = stringResource(R.string.app_icon_search),
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth()
            )
            if (showUnlockToggle) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(OnInk.copy(alpha = 0.06f))
                        .clickable { requireUnlock = !requireUnlock }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_icon_require_unlock),
                            style = MaterialTheme.typography.bodyMedium,
                            color = OnInk
                        )
                        Text(
                            text = stringResource(R.string.app_icon_require_unlock_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = OnInkMuted
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(checked = requireUnlock, onCheckedChange = { requireUnlock = it })
                }
            }
            val listState = rememberLazyListState()
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .fadingEdges(listState, Orientation.Vertical),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                items(filtered.orEmpty(), key = { it.packageName }) { app ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(OnInk.copy(alpha = 0.06f))
                            .clickable(role = Role.Button) {
                                onPick(app.packageName, app.label, requireUnlock)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (app.icon != null) {
                            Image(
                                bitmap = app.icon,
                                contentDescription = null,
                                modifier = Modifier.size(34.dp).clip(RoundedCornerShape(8.dp))
                            )
                            Spacer(Modifier.width(12.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            MarqueeText(
                                text = app.label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = OnInk
                            )
                            MarqueeText(
                                text = app.packageName,
                                style = MaterialTheme.typography.bodySmall,
                                color = OnInkMuted
                            )
                        }
                    }
                }
            }
        }
    }
}
