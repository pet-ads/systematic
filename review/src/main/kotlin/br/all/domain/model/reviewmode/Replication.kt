package br.all.domain.model.reviewmode

import br.all.domain.shared.user.ResearcherId
import kotlin.math.roundToInt

class Replication(
    val mainReviewer: ResearcherId,
    val secondaryReviewers: Map<ResearcherId, Double> = emptyMap(),
    val noStudySharedBySecondaries: Boolean = true,
    override val acceptMajority: Boolean = false,
) : ReviewMode {
    val reviewers: Set<ResearcherId> = setOf(mainReviewer) + secondaryReviewers.keys

    override fun assign(
        availableStudies: List<Long>,
        reviewerStudies: Map<ResearcherId, Set<Long>>
    ): Map<ResearcherId, Set<Long>> {
        require(availableStudies.isNotEmpty()) { "There must be at least one available study to split" }
        val result = mutableMapOf(mainReviewer to availableStudies.toSet())

        var cursor = 0
        secondaryReviewers.forEach { (reviewer, percentage) ->
            val quota = (availableStudies.size * percentage / 100).roundToInt()
            val picked = if (noStudySharedBySecondaries) {
                availableStudies.drop(cursor).take(quota).also { cursor += it.size }
            } else {
                availableStudies.take(quota)
            }
            result[reviewer] = picked.toSet()
        }

        return result
    }

    override fun assignExtraction(
        availableStudies: List<Long>,
        reviewerQuantStudies: Map<ResearcherId, Int>,
        reviewerSelectionStudies: Map<ResearcherId, Set<Long>>
    ): Map<ResearcherId, Set<Long>> {
        require(availableStudies.isNotEmpty()) { "There must be at least one available study to assign" }
        require(reviewerQuantStudies.keys.all { it in reviewers }) {
            "Reviewer quantity studies can only contain researchers configured in the replication"
        }
        require(reviewerSelectionStudies.keys.all { it in reviewers }) {
            "Reviewer selection studies can only contain researchers configured in the replication"
        }
        require(reviewerQuantStudies.values.all { it >= 0 }) {
            "Reviewer quantity studies cannot be negative"
        }

        val totalStudies = availableStudies.size.toDouble() +
            (reviewerQuantStudies[mainReviewer] ?: 0)
        val remainingStudies = availableStudies.toMutableList()
        val result = mutableMapOf(mainReviewer to availableStudies.toSet())
        val quotas = secondaryReviewers.mapValues { (reviewer, percentage) ->
            ((totalStudies * percentage / 100).roundToInt() -
                (reviewerQuantStudies[reviewer] ?: 0)).coerceAtLeast(0)
        }

        val reviewersBySelectionScarcity = secondaryReviewers.keys.sortedBy { reviewer ->
            reviewerSelectionStudies[reviewer].orEmpty().count { it in availableStudies }
        }
        reviewersBySelectionScarcity.forEach { reviewer ->
            val quantityToAssign = quotas.getValue(reviewer)
            val selected = reviewerSelectionStudies[reviewer].orEmpty()
            val picked = (remainingStudies.filter { it in selected } +
                remainingStudies.filterNot { it in selected })
                .take(quantityToAssign)

            result[reviewer] = picked.toSet()
            remainingStudies.removeAll(picked.toSet())
        }

        if (!noStudySharedBySecondaries) {
            reviewersBySelectionScarcity.forEach { reviewer ->
                val remainingQuota = quotas.getValue(reviewer) - result.getValue(reviewer).size
                if (remainingQuota > 0) {
                    val selected = reviewerSelectionStudies[reviewer].orEmpty()
                    val picked = (availableStudies.filter { it in selected } +
                        availableStudies.filterNot { it in selected })
                        .take(remainingQuota)
                    result[reviewer] = result.getValue(reviewer) + picked
                }
            }
        }

        return result
    }

    init {
        require(mainReviewer !in secondaryReviewers) {
            "The main reviewer cannot also be a secondary reviewer"
        }

        require(secondaryReviewers.values.all { it in 0.0..100.0 }) {
            "Each secondary percentage must be between 0 and 100"
        }

        if (noStudySharedBySecondaries) {
            require(secondaryReviewers.values.sum() <= 100.0) {
                "Secondary percentages cannot exceed 100 when studies are not shared"
            }
        }
    }
}
