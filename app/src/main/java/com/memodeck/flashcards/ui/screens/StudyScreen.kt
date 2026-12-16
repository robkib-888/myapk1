package com.memodeck.flashcards.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.memodeck.flashcards.model.DeckUiModel
import com.memodeck.flashcards.model.ReviewRating
import com.memodeck.flashcards.model.StudyMode
import com.memodeck.flashcards.model.UserPreferencesState
import com.memodeck.flashcards.ui.StudySessionUiState
import com.memodeck.flashcards.util.AudioPlayerController
import com.memodeck.flashcards.util.CardContentFormatter
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudyScreen(
    session: StudySessionUiState,
    decks: List<DeckUiModel>,
    preferences: UserPreferencesState,
    onStartDeckSession: (Long?, String, StudyMode, Boolean) -> Unit,
    onRevealAnswer: () -> Unit,
    onNavigateCard: (Int) -> Unit,
    onRateSr: (ReviewRating) -> Unit,
    onMarkNormal: (Boolean) -> Unit,
    onSwitchMode: (StudyMode) -> Unit,
    onRestartSession: () -> Unit
) {
    val context = LocalContext.current
    val mediaDir = remember { File(context.filesDir, "apkg_media") }
    val audioController = remember { AudioPlayerController() }

    DisposableEffect(Unit) {
        onDispose { audioController.stop() }
    }

    val currentCard = session.queue.getOrNull(session.currentIndex)
    val totalInQueue = session.queue.size
    val progressFraction = if (totalInQueue == 0) 0f else {
        ((session.currentIndex + if (session.isAnswerRevealed) 1 else 0).toFloat() / totalInQueue.toFloat()).coerceIn(0f, 1f)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            session.activeDeckName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            if (totalInQueue > 0 && !session.isFinished) {
                                "Card ${(session.currentIndex + 1).coerceAtMost(totalInQueue)} of $totalInQueue • ${session.mode.label}"
                            } else {
                                session.mode.label
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onRestartSession) {
                        Icon(Icons.Default.Refresh, contentDescription = "Restart Session")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = session.mode == StudyMode.SPACED_REPETITION,
                    enabled = preferences.spacedRepetitionEnabled,
                    onClick = { onSwitchMode(StudyMode.SPACED_REPETITION) },
                    label = { Text("Spaced Repetition") }
                )
                FilterChip(
                    selected = session.mode == StudyMode.NORMAL,
                    onClick = { onSwitchMode(StudyMode.NORMAL) },
                    label = { Text("Normal Study") }
                )
            }

            if (totalInQueue > 0) {
                LinearProgressIndicator(
                    progress = { progressFraction },
                    modifier = Modifier.fillMaxWidth().height(6.dp)
                )
            }

            if (currentCard == null || session.isFinished) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            if (session.sessionReviewedCount > 0) "Session Complete!" else "No Due Cards in This Queue",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Reviewed this session: ${session.sessionReviewedCount}" +
                                if (session.mode == StudyMode.NORMAL) " (Known: ${session.knownCount}, Unknown: ${session.unknownCount})" else "",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = onRestartSession) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Study Again")
                            }
                            OutlinedButton(
                                onClick = {
                                    onStartDeckSession(
                                        session.activeDeckId,
                                        session.activeDeckName,
                                        StudyMode.NORMAL,
                                        true
                                    )
                                }
                            ) {
                                Icon(Icons.Default.Shuffle, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Shuffle Normal")
                            }
                        }

                        if (decks.isNotEmpty()) {
                            HorizontalDivider()
                            Text("Or select a deck:", style = MaterialTheme.typography.labelLarge)
                            decks.take(5).forEach { d ->
                                OutlinedButton(
                                    onClick = {
                                        val mode = if (preferences.spacedRepetitionEnabled) {
                                            d.studyModeOverride ?: preferences.defaultStudyMode
                                        } else StudyMode.NORMAL
                                        onStartDeckSession(d.id, d.fullPath, mode, d.shuffleCards)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("${d.name} (${d.totalCards} cards)")
                                }
                            }
                        }
                    }
                }
            } else {
                val scale = preferences.cardTextScale
                val frontAnnotated = CardContentFormatter.toDisplayAnnotatedString(
                    rawHtml = currentCard.frontHtml,
                    isFront = true,
                    revealCloze = session.isAnswerRevealed
                )
                val backAnnotated = CardContentFormatter.toDisplayAnnotatedString(
                    rawHtml = currentCard.backHtml,
                    isFront = false,
                    revealCloze = true
                )
                val images = CardContentFormatter.extractImageFiles(
                    mediaDir,
                    currentCard.frontHtml + " " + currentCard.backHtml,
                    currentCard.mediaFiles
                )
                val audios = CardContentFormatter.extractAudioFiles(
                    mediaDir,
                    currentCard.frontHtml + " " + currentCard.backHtml,
                    currentCard.mediaFiles
                )

                val cardModifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clickable { if (!session.isAnswerRevealed) onRevealAnswer() }
                    .let { base ->
                        if (preferences.animationsEnabled) {
                            base.animateContentSize(animationSpec = tween(durationMillis = 220))
                        } else base
                    }

                Card(
                    modifier = cardModifier,
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                currentCard.deckName,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                currentCard.queueState.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Text(
                            text = frontAnnotated,
                            fontSize = (20f * scale).sp,
                            lineHeight = (28f * scale).sp,
                            fontWeight = FontWeight.SemiBold
                        )

                        if (images.isNotEmpty()) {
                            images.forEach { imgFile ->
                                AsyncImage(
                                    model = imgFile,
                                    contentDescription = "Flashcard image",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 220.dp)
                                )
                            }
                        }

                        if (audios.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                audios.forEachIndexed { idx, audioFile ->
                                    OutlinedButton(
                                        onClick = { audioController.play(audioFile) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Icon(Icons.Default.VolumeUp, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Audio ${idx + 1}")
                                    }
                                }
                            }
                        }

                        if (session.isAnswerRevealed) {
                            HorizontalDivider()
                            Text(
                                "Answer",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = backAnnotated,
                                fontSize = (18f * scale).sp,
                                lineHeight = (26f * scale).sp
                            )
                        } else {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "Tap card to reveal answer",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            audioController.stop()
                            onNavigateCard(-1)
                        },
                        enabled = session.currentIndex > 0
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Previous")
                    }

                    if (!session.isAnswerRevealed) {
                        Button(
                            onClick = onRevealAnswer,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Show Answer")
                        }
                    } else {
                        Spacer(Modifier.weight(1f))
                    }

                    OutlinedButton(
                        onClick = {
                            audioController.stop()
                            onNavigateCard(1)
                        },
                        enabled = session.currentIndex < session.queue.lastIndex
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Next")
                    }
                }

                if (session.mode == StudyMode.SPACED_REPETITION && session.isAnswerRevealed) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        RatingButton("Again", Modifier.weight(1f), true) { onRateSr(ReviewRating.AGAIN) }
                        RatingButton("Hard", Modifier.weight(1f), false) { onRateSr(ReviewRating.HARD) }
                        RatingButton("Good", Modifier.weight(1f), false) { onRateSr(ReviewRating.GOOD) }
                        RatingButton("Easy", Modifier.weight(1f), false) { onRateSr(ReviewRating.EASY) }
                    }
                } else if (session.mode == StudyMode.NORMAL) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                audioController.stop()
                                onMarkNormal(false)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Unknown")
                        }
                        Button(
                            onClick = {
                                audioController.stop()
                                onMarkNormal(true)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Known")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RatingButton(
    label: String,
    modifier: Modifier,
    isDestructiveHint: Boolean,
    onClick: () -> Unit
) {
    if (isDestructiveHint) {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp)
        ) {
            Text(label, maxLines = 1)
        }
    } else {
        Button(
            onClick = onClick,
            modifier = modifier,
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp)
        ) {
            Text(label, maxLines = 1)
        }
    }
}
