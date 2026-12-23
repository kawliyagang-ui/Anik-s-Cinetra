package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.RateReview
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cinetra.shared.theme.CinetraColorMath
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.GlassCard
import com.cinetra.shared.ui.StatusPill
import com.example.data.ReviewValidator
import com.example.viewmodel.MainViewModel
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun MediaReviewsSection(
    tmdbIdKey: String,
    mediaType: String,
    viewModel: MainViewModel,
) {
    val palette = CinetraTheme.palette
    val scope = rememberCoroutineScope()
    val reviews by viewModel.observeReviews(tmdbIdKey).collectAsStateWithLifecycle(emptyList())
    val fanProfile by viewModel.fanProfileState.collectAsStateWithLifecycle()
    val myAuthorKey = viewModel.currentReviewAuthorKey()
    val existingMine = remember(reviews, myAuthorKey) {
        reviews.firstOrNull { it.authorKey == myAuthorKey }
    }

    val (averageRating, totalCount) = remember(reviews) {
        ReviewValidator.computeAverageAndCount(reviews)
    }

    var selectedStars by remember(tmdbIdKey) { mutableIntStateOf(5) }
    var displayName by remember(tmdbIdKey) {
        mutableStateOf(
            fanProfile.googleDisplayName?.takeIf { it.isNotBlank() }
                ?: fanProfile.displayName.ifBlank { "Cinetra Fan" }
        )
    }
    var reviewText by remember(tmdbIdKey) { mutableStateOf("") }
    var validationError by remember(tmdbIdKey) { mutableStateOf<String?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }

    LaunchedEffect(existingMine) {
        if (existingMine != null && reviewText.isBlank()) {
            selectedStars = existingMine.rating.coerceIn(1, 5)
            displayName = existingMine.displayName.ifBlank { displayName }
            reviewText = existingMine.text
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("media_reviews_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Default.RateReview, contentDescription = null, tint = palette.accentBright)
                Text(
                    text = "Ratings & Reviews",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )
            }
            if (totalCount > 0) {
                StatusPill(
                    label = String.format(Locale.US, "★ %.1f (%d)", averageRating, totalCount),
                    color = palette.goldStar,
                )
            } else {
                StatusPill(label = "No Reviews Yet", color = palette.textSecondary)
            }
        }

        // Write / Edit Review Card
        GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = existingMine != null) {
            Text(
                text = if (existingMine != null) "Edit Your Review" else "Write a Review",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                for (star in 1..5) {
                    IconButton(
                        onClick = {
                            selectedStars = star
                            validationError = null
                        },
                        modifier = Modifier.size(48.dp).testTag("review_star_$star"),
                    ) {
                        Icon(
                            imageVector = if (star <= selectedStars) Icons.Default.Star else Icons.Outlined.StarBorder,
                            contentDescription = "$star Star",
                            tint = if (star <= selectedStars) palette.goldStar else palette.textSecondary,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "$selectedStars / 5",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = palette.goldStar,
                )
            }

            OutlinedTextField(
                value = displayName,
                onValueChange = {
                    displayName = it.take(40)
                    validationError = null
                },
                label = { Text("Display Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("review_author_input"),
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = reviewText,
                onValueChange = {
                    reviewText = it.take(500)
                    validationError = null
                },
                label = { Text("Short Review (no links or external site names)") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth().testTag("review_body_input"),
            )

            if (!validationError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = validationError!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.roseError,
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = {
                        if (!isSubmitting) {
                            isSubmitting = true
                            scope.launch {
                                val res = viewModel.submitReview(
                                    tmdbIdKey = tmdbIdKey,
                                    mediaType = mediaType,
                                    displayName = displayName,
                                    rating = selectedStars,
                                    text = reviewText,
                                )
                                isSubmitting = false
                                res.onSuccess {
                                    validationError = null
                                    viewModel.showMessage(if (existingMine != null) "Review updated" else "Review posted")
                                }.onFailure { err ->
                                    validationError = err.message ?: "Unable to post review."
                                }
                            }
                        }
                    },
                    enabled = !isSubmitting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CinetraColorMath.solidAccentContainer(palette),
                        contentColor = CinetraColorMath.solidAccentContent(palette),
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("review_submit_button"),
                ) {
                    Text(
                        text = if (existingMine != null) "Update Review" else "Post Review",
                        fontWeight = FontWeight.Bold,
                    )
                }

                if (existingMine != null) {
                    IconButton(
                        onClick = {
                            scope.launch {
                                viewModel.deleteOwnReview(tmdbIdKey).onSuccess {
                                    reviewText = ""
                                    viewModel.showMessage("Review deleted")
                                }.onFailure { err ->
                                    validationError = err.message ?: "Failed to delete review."
                                }
                            }
                        },
                        modifier = Modifier.size(48.dp).testTag("review_delete_button"),
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete Review", tint = palette.roseError)
                    }
                }
            }
        }

        // Reviews List
        reviews.forEach { review ->
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                accentBorder = review.authorKey == myAuthorKey,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val isMine = review.authorKey == myAuthorKey
                        FanAvatarBadge(
                            avatarId = if (isMine) fanProfile.avatarId else "minimal_c",
                            localPhotoPath = if (isMine) fanProfile.localAvatarPhotoPath else null,
                            fallbackInitial = review.displayName.ifBlank { "C" },
                            size = 38.dp,
                            accentBorder = isMine,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = review.displayName.ifBlank { "Cinetra Fan" },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                repeat(review.rating.coerceIn(1, 5)) {
                                    Icon(
                                        imageVector = Icons.Default.Star,
                                        contentDescription = null,
                                        tint = palette.goldStar,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }
                    if (review.authorKey == myAuthorKey) {
                        StatusPill(label = "YOU", color = palette.accent)
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = review.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
            }
        }
    }
}
