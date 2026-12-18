package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cinetra.shared.model.PosterSizePreference
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.GlassCard
import com.cinetra.shared.ui.GlassChip
import com.example.data.DetailsLayoutPreferences
import com.example.data.DetailsSectionKey
import com.example.data.TvDefaultTab

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailsLayoutCustomizeSheet(
    layoutPrefs: DetailsLayoutPreferences,
    onMoveSection: (String, Int) -> Unit,
    onToggleSection: (String, Boolean) -> Unit,
    onSelectTvDefaultTab: (TvDefaultTab) -> Unit,
    onSelectPosterSize: (PosterSizePreference) -> Unit,
    onResetDefault: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val ordered = layoutPrefs.normalizedOrder()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (palette.isDark) Color(0xFF141114) else Color.White,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .testTag("details_layout_customize_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Customize Details Page",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "Reorder blocks, toggle visibility, pick default TV tab & poster size",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }
                TextButton(
                    onClick = onResetDefault,
                    modifier = Modifier.height(48.dp).testTag("details_layout_reset_button"),
                ) {
                    Icon(Icons.Default.RestartAlt, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reset", color = palette.accentBright, fontWeight = FontWeight.Bold)
                }
            }

            // Poster Size S / M / L
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Details Header Poster Size",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PosterSizePreference.entries.forEach { pref ->
                        val title = when (pref) {
                            PosterSizePreference.SMALL -> "Small (S)"
                            PosterSizePreference.MEDIUM -> "Medium (M)"
                            PosterSizePreference.LARGE -> "Large (L)"
                        }
                        GlassChip(
                            selected = layoutPrefs.posterSize == pref,
                            onClick = { onSelectPosterSize(pref) },
                            label = title,
                            modifier = Modifier.height(48.dp),
                            testTag = "details_poster_size_${pref.label.lowercase()}",
                        )
                    }
                }
            }

            // TV Series Default First Tab
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "TV Series Default Section Focus",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TvDefaultTab.entries.forEach { tab ->
                        GlassChip(
                            selected = layoutPrefs.defaultTvFirstTab == tab,
                            onClick = { onSelectTvDefaultTab(tab) },
                            label = tab.label,
                            modifier = Modifier.height(48.dp),
                            testTag = "details_tv_tab_${tab.name.lowercase()}",
                        )
                    }
                }
            }

            // Section Reorder & Visibility
            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(260.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(ordered, key = { _, k -> k }) { index, key ->
                    val visible = key !in layoutPrefs.hiddenSections
                    val displayName = DetailsSectionKey.displayNameFor(key)
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                IconButton(
                                    onClick = { onMoveSection(key, -1) },
                                    enabled = index > 0,
                                    modifier = Modifier.size(48.dp).testTag("details_move_up_$key"),
                                ) {
                                    Icon(
                                        Icons.Default.ArrowUpward,
                                        contentDescription = "Move $displayName up",
                                        tint = if (index > 0) palette.accentBright else palette.textMuted.copy(alpha = 0.4f),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { onMoveSection(key, 1) },
                                    enabled = index < ordered.lastIndex,
                                    modifier = Modifier.size(48.dp).testTag("details_move_down_$key"),
                                ) {
                                    Icon(
                                        Icons.Default.ArrowDownward,
                                        contentDescription = "Move $displayName down",
                                        tint = if (index < ordered.lastIndex) palette.accentBright else palette.textMuted.copy(alpha = 0.4f),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Text(
                                    text = displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.textPrimary,
                                    modifier = Modifier.padding(start = 4.dp),
                                )
                            }
                            Switch(
                                checked = visible,
                                onCheckedChange = { onToggleSection(key, it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = palette.onAccent,
                                    checkedTrackColor = palette.accent,
                                ),
                                modifier = Modifier.testTag("details_toggle_$key"),
                            )
                        }
                    }
                }
            }
        }
    }
}
