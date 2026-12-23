package com.example.ui.search

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinetra.shared.theme.CinetraColorMath
import com.cinetra.shared.theme.CinetraTheme
import com.example.search.PopularSearchChip
import com.example.search.SearchQuickTag
import com.example.search.SearchQuickTagsPolicy
import com.example.search.VoiceSearchPolicy

/**
 * D-style "Big Rounded + Tags" search card:
 * - Large rounded (20.dp) dark glass card with subtle gold border
 * - Gold search icon, "Ki dekhba ajke?" placeholder, clear button, and opt-in gold Mic button
 * - Scrollable trending/quick tag chips inside the card directly below the input
 */
@Composable
fun DStyleSearchBarCard(
    query: String,
    activeChip: PopularSearchChip?,
    isListening: Boolean,
    activeVoiceLocale: String,
    tags: List<SearchQuickTag> = SearchQuickTagsPolicy.DEFAULT_TAGS,
    placeholder: String = SearchQuickTagsPolicy.SEARCH_PLACEHOLDER,
    focusRequester: FocusRequester? = null,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onClear: () -> Unit,
    onVoiceClick: () -> Unit,
    onTagClick: (SearchQuickTag) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = CinetraTheme.palette
    val cardShape = RoundedCornerShape(20.dp)
    val borderColor by animateColorAsState(
        targetValue = if (isListening) palette.accentBright else palette.glassBorderAccent.copy(alpha = 0.72f),
        label = "d_search_border",
    )
    val containerBrush = Brush.verticalGradient(
        colors = if (palette.isDark) {
            listOf(
                Color(0xF018181D),
                Color(0xF50F0F13),
            )
        } else {
            listOf(
                Color.White.copy(alpha = 0.96f),
                Color(0xFFF2F2F7).copy(alpha = 0.94f),
            )
        },
    )

    val pulseScale = if (isListening) {
        val transition = rememberInfiniteTransition(label = "mic_pulse")
        val animated by transition.animateFloat(
            initialValue = 1.0f,
            targetValue = 1.14f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 550, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "mic_pulse_scale",
        )
        animated
    } else {
        1.0f
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(containerBrush)
            .border(width = if (isListening) 1.5.dp else 1.2.dp, color = borderColor, shape = cardShape)
            .padding(top = 8.dp, bottom = 10.dp)
            .testTag("d_style_search_card"),
    ) {
        // Primary input row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(start = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = "Search",
                tint = palette.accentBright,
                modifier = Modifier.size(24.dp),
            )

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = if (isListening) {
                            if (activeVoiceLocale == VoiceSearchPolicy.LOCALE_BANGLA) {
                                VoiceSearchPolicy.MESSAGE_LISTENING_BN
                            } else {
                                VoiceSearchPolicy.MESSAGE_LISTENING_EN
                            }
                        } else {
                            placeholder
                        },
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                        color = if (isListening) palette.accentBright else palette.textSecondary.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = palette.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    cursorBrush = SolidColor(palette.accentBright),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                        .testTag("search_input"),
                )
            }

            if (query.isNotEmpty()) {
                IconButton(
                    onClick = onClear,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("search_clear_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Clear search",
                        tint = palette.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            IconButton(
                onClick = onVoiceClick,
                modifier = Modifier
                    .size(48.dp)
                    .scale(pulseScale)
                    .clip(CircleShape)
                    .background(
                        if (isListening) {
                            palette.accentBright.copy(alpha = 0.24f)
                        } else {
                            palette.accent.copy(alpha = 0.14f)
                        }
                    )
                    .border(
                        width = 1.dp,
                        color = if (isListening) palette.accentBright else palette.accent.copy(alpha = 0.45f),
                        shape = CircleShape,
                    )
                    .testTag("search_voice_button"),
            ) {
                Icon(
                    imageVector = Icons.Default.Mic,
                    contentDescription = if (isListening) "Stop voice search" else "Voice search",
                    tint = palette.accentBright,
                    modifier = Modifier.size(21.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 14.dp),
            thickness = 0.6.dp,
            color = palette.glassBorder.copy(alpha = 0.55f),
        )
        Spacer(modifier = Modifier.height(8.dp))

        // Trending & quick category tags inside the bar card
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.testTag("search_d_tags_row"),
        ) {
            items(tags, key = { it.id }) { tag ->
                val isSelected = activeChip?.id == tag.chip.id
                val chipShape = RoundedCornerShape(999.dp)
                val chipBg = if (isSelected) {
                    CinetraColorMath.solidAccentContainer(palette)
                } else if (palette.isDark) {
                    Color.White.copy(alpha = 0.08f)
                } else {
                    Color.Black.copy(alpha = 0.06f)
                }
                val chipTextColor = if (isSelected) CinetraColorMath.solidAccentContent(palette) else palette.textPrimary
                val chipBorder = if (isSelected) {
                    palette.accentBright
                } else {
                    palette.glassBorderAccent.copy(alpha = 0.4f)
                }
                Surface(
                    shape = chipShape,
                    color = chipBg,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 34.dp)
                        .clip(chipShape)
                        .border(width = 1.dp, color = chipBorder, shape = chipShape)
                        .clickable { onTagClick(tag) }
                        .testTag(tag.testTag),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (tag.chip.id == SearchQuickTagsPolicy.TRENDING_CHIP_ID) {
                            Icon(
                                imageVector = Icons.Default.TrendingUp,
                                contentDescription = null,
                                tint = chipTextColor,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        Text(
                            text = tag.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                fontSize = 12.sp,
                            ),
                            color = chipTextColor,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
