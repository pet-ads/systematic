package br.all.domain.model.reviewmode

import br.all.domain.shared.user.ResearcherId

class Split(
    val reviewers: List<ResearcherId> = emptyList(),
    val reviewPerStudy: Int,
    override val acceptMajority: Boolean = false,
) : ReviewMode {
    init {
        require(reviewers.isNotEmpty()) { "Split needs at least one reviewer" }
        require(reviewers.distinct().size == reviewers.size) { "Split reviewers must be unique" }
        require(reviewPerStudy in 1..reviewers.size) {
            "Review per study must be between 1 and the number of reviewers"
        }
    }

    override fun assign(
        availableStudies: List<Long>,
        reviewerStudies: Map<ResearcherId, Set<Long>>,
    ): Map<ResearcherId, Set<Long>> {
        require(availableStudies.isNotEmpty()) { "There must be at least one available study to split" }
        require(reviewerStudies.keys.all { it in reviewers }) {
            "Reviewer studies can only contain researchers configured in the split"
        }
        require(availableStudies.none { study -> reviewerStudies.values.count { study in it } >= reviewPerStudy }) {
            "Available studies cannot already be assigned to the maximum number of reviewers"
        }

        val load = reviewers.associateWith { reviewerStudies[it]?.size ?: 0 }.toMutableMap()
        val result = reviewers.associateWith { mutableSetOf<Long>() }

        availableStudies.forEach { study ->
            val holders = reviewers.count { study in (reviewerStudies[it] ?: emptySet()) }
            val missing = reviewPerStudy - holders

            reviewers
                .filter { study !in (reviewerStudies[it] ?: emptySet()) }
                .sortedBy { load.getValue(it) }
                .take(missing)
                .forEach { reviewer ->
                    result.getValue(reviewer).add(study)
                    load[reviewer] = load.getValue(reviewer) + 1
                }
        }

        return result
    }

    override fun assignExtraction(
        availableStudies: List<Long>,
        reviewerQuantStudies: Map<ResearcherId, Int>,
        reviewerSelectionStudies: Map<ResearcherId, Set<Long>>
    ): Map<ResearcherId, Set<Long>> {
        require(availableStudies.isNotEmpty()) { "There must be at least one available study to split" }
        require(reviewerSelectionStudies.keys.all { it in reviewers }) {
            "Reviewer studies can only contain researchers configured in the split"
        }
        require(reviewerQuantStudies.keys.all { it in reviewers }) {
            "Reviewer quantity studies can only contain researchers configured in the split"
        }
        require(reviewerQuantStudies.values.all { it >= 0 }) {
            "Reviewer quantity studies cannot be negative"
        }


        val load = reviewers.associateWith { reviewerQuantStudies[it] ?: 0 }.toMutableMap()
        val result = reviewers.associateWith { mutableSetOf<Long>() }

        availableStudies.forEach { study ->
            reviewers
                .sortedWith(
                    compareBy<ResearcherId> { load.getValue(it) }
                        .thenByDescending { study in (reviewerSelectionStudies[it] ?: emptySet()) }
                )
                .take(reviewPerStudy)
                .forEach { reviewer ->
                    result.getValue(reviewer).add(study)
                    load[reviewer] = load.getValue(reviewer) + 1
                }
        }

        return result
    }
}
