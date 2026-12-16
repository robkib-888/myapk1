package com.memodeck.flashcards.domain

import com.memodeck.flashcards.data.db.CardEntity
import com.memodeck.flashcards.model.CardQueueState
import com.memodeck.flashcards.model.ReviewRating
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt

object SpacedRepetitionScheduler {

    private const val DAY_MS = 86_400_000L
    private const val MIN_EASE = 1.3f

    data class SchedulingOutcome(
        val updatedCard: CardEntity,
        val previousIntervalDays: Int,
        val newIntervalDays: Int,
        val easeFactorAfter: Float
    )

    fun schedule(
        card: CardEntity,
        rating: ReviewRating,
        nowMillis: Long = System.currentTimeMillis()
    ): SchedulingOutcome {
        val prevInterval = card.intervalDays
        val state = CardQueueState.fromCode(card.queueState)
        var ease = max(MIN_EASE, card.easeFactor)
        var reps = card.reps
        var lapses = card.lapses

        val nextIntervalDays: Int
        val nextQueueState: CardQueueState
        val nextDueMillis: Long

        when (state) {
            CardQueueState.NEW, CardQueueState.LEARNING -> {
                when (rating) {
                    ReviewRating.AGAIN -> {
                        reps = 0
                        nextIntervalDays = 0
                        nextQueueState = CardQueueState.LEARNING
                        nextDueMillis = nowMillis + TimeUnit.MINUTES.toMillis(1)
                    }
                    ReviewRating.HARD -> {
                        reps = max(1, reps)
                        nextIntervalDays = 0
                        nextQueueState = CardQueueState.LEARNING
                        nextDueMillis = nowMillis + TimeUnit.MINUTES.toMillis(6)
                    }
                    ReviewRating.GOOD -> {
                        reps += 1
                        if (reps == 1) {
                            nextIntervalDays = 0
                            nextQueueState = CardQueueState.LEARNING
                            nextDueMillis = nowMillis + TimeUnit.MINUTES.toMillis(10)
                        } else {
                            nextIntervalDays = 1
                            nextQueueState = CardQueueState.REVIEW
                            nextDueMillis = nowMillis + DAY_MS
                        }
                    }
                    ReviewRating.EASY -> {
                        reps += 1
                        ease += 0.15f
                        nextIntervalDays = 4
                        nextQueueState = CardQueueState.REVIEW
                        nextDueMillis = nowMillis + (4L * DAY_MS)
                    }
                }
            }

            CardQueueState.REVIEW, CardQueueState.RELEARNING -> {
                when (rating) {
                    ReviewRating.AGAIN -> {
                        lapses += 1
                        reps = 0
                        ease = max(MIN_EASE, ease - 0.20f)
                        nextIntervalDays = 1
                        nextQueueState = CardQueueState.RELEARNING
                        nextDueMillis = nowMillis + TimeUnit.MINUTES.toMillis(10)
                    }
                    ReviewRating.HARD -> {
                        ease = max(MIN_EASE, ease - 0.15f)
                        val hardInterval = if (prevInterval <= 0) 1 else max(1, (prevInterval * 1.2f).roundToInt())
                        nextIntervalDays = hardInterval
                        nextQueueState = CardQueueState.REVIEW
                        nextDueMillis = nowMillis + (hardInterval.toLong() * DAY_MS)
                    }
                    ReviewRating.GOOD -> {
                        val goodInterval = when {
                            prevInterval <= 0 -> 1
                            prevInterval == 1 -> 6
                            else -> max(prevInterval + 1, (prevInterval * ease).roundToInt())
                        }
                        nextIntervalDays = goodInterval
                        nextQueueState = CardQueueState.REVIEW
                        nextDueMillis = nowMillis + (goodInterval.toLong() * DAY_MS)
                    }
                    ReviewRating.EASY -> {
                        ease += 0.15f
                        val base = when {
                            prevInterval <= 0 -> 4
                            prevInterval == 1 -> 6
                            else -> (prevInterval * ease * 1.3f).roundToInt()
                        }
                        val easyInterval = max(base, prevInterval + 2)
                        nextIntervalDays = easyInterval
                        nextQueueState = CardQueueState.REVIEW
                        nextDueMillis = nowMillis + (easyInterval.toLong() * DAY_MS)
                    }
                }
            }
        }

        val updated = card.copy(
            queueState = nextQueueState.code,
            intervalDays = nextIntervalDays,
            easeFactor = ease,
            reps = reps,
            lapses = lapses,
            dueTimestamp = nextDueMillis,
            lastReviewedAt = nowMillis
        )

        return SchedulingOutcome(
            updatedCard = updated,
            previousIntervalDays = prevInterval,
            newIntervalDays = nextIntervalDays,
            easeFactorAfter = ease
        )
    }
}
