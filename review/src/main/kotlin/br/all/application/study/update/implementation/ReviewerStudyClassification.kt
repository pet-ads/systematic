package br.all.application.study.update.implementation

import br.all.domain.model.protocol.Criterion
import br.all.domain.model.reviewmode.ReviewerStudy

internal fun ReviewerStudy.classify(status: String, criteria: Collection<String>) {
    val newStatus = status.uppercase()
    when (newStatus) {
        "UNCLASSIFIED" -> declassify()
        "INCLUDED" -> include()
        "EXCLUDED" -> exclude()
        else -> throw IllegalArgumentException("Unknown study review status: $status.")
    }

    criteria.forEach { criterionString ->
        val trimmed = criterionString.trim()
        if (trimmed.isBlank()) {
            throw IllegalArgumentException("Criterion string cannot be blank")
        }
        val criterion = if (newStatus == "EXCLUDED") Criterion.toExclude(trimmed) else Criterion.toInclude(trimmed)
        addCriterion(criterion)
    }
}