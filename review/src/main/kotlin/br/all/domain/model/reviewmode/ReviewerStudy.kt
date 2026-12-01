package br.all.domain.model.reviewmode

import br.all.domain.model.protocol.Criterion
import br.all.domain.model.review.SystematicStudyId
import br.all.domain.model.study.ExtractionStatus
import br.all.domain.model.study.SelectionStatus
import br.all.domain.model.study.StudyReview
import br.all.domain.model.study.StudyReviewStage
import br.all.domain.shared.user.ResearcherId

class ReviewerStudy(
    val studyId: Long,
    val systematicStudyId: SystematicStudyId,
    val researcherId: ResearcherId,
    val stage: StudyReviewStage,
    val studyReview: StudyReview,
) {
    val criteria: Set<Criterion>
        get() = when (stage) {
            StudyReviewStage.SELECTION -> studyReview.selectionCriteria
            StudyReviewStage.EXTRACTION -> studyReview.extractionCriteria
        }

    fun include() = changeStatus(SelectionStatus.INCLUDED, ExtractionStatus.INCLUDED)

    fun exclude() = changeStatus(SelectionStatus.EXCLUDED, ExtractionStatus.EXCLUDED)

    fun declassify() = changeStatus(SelectionStatus.UNCLASSIFIED, ExtractionStatus.UNCLASSIFIED)

    fun markAsDuplicated() = changeStatus(SelectionStatus.DUPLICATED, ExtractionStatus.DUPLICATED)

    fun addCriterion(criterion: Criterion) {
        when (stage) {
            StudyReviewStage.SELECTION -> studyReview.addSelectionCriterion(criterion)
            StudyReviewStage.EXTRACTION -> studyReview.addExtractionCriterion(criterion)
        }
    }

    fun removeCriterion(criterion: Criterion) {
        when (stage) {
            StudyReviewStage.SELECTION -> {
                val removed = studyReview.removeSelectionCriterionOnly(criterion)
                if (removed && studyReview.selectionCriteria.isEmpty()) declassify()
            }
            StudyReviewStage.EXTRACTION -> studyReview.removeExtractionCriterion(criterion)
        }
    }

    fun markAsReferenceOf(duplicates: List<ReviewerStudy>) {
        require(duplicates.none { it.studyId == studyId }) { "A study can not be marked as duplicate of itself." }
        require(duplicates.all {
            it.researcherId.value == researcherId.value &&
                    it.systematicStudyId.value() == systematicStudyId.value() &&
                    it.stage == stage
        }) { "The duplicates must belong to the same reviewer, systematic study and stage as the reference." }

        studyReview.mergeSearchSourcesFrom(duplicates.map { it.studyReview })
        duplicates.forEach { it.markAsDuplicated() }
    }

    private fun changeStatus(selection: SelectionStatus, extraction: ExtractionStatus) {
        when (stage) {
            StudyReviewStage.SELECTION -> studyReview.changeSelectionStatusOnly(selection)
            StudyReviewStage.EXTRACTION -> studyReview.changeExtractionStatusOnly(extraction)
        }
    }
}