package br.all.study.requests

import br.all.application.study.update.interfaces.MarkAsDuplicatedService
import br.all.application.study.update.interfaces.MarkReviewerStudyAsDuplicatedService
import br.all.application.study.find.service.StudyReviewScope
import br.all.domain.model.study.StudyReviewStage
import java.util.*

data class PatchDuplicatedStudiesRequest (
    val duplicatedStudyIds: List<Long>,
    val stage: StudyReviewStage,
    val scope: StudyReviewScope = StudyReviewScope.AUTO,
){
    fun toRequestModel(userId: UUID, systematicStudyId: UUID, studyReviewId: Long)
            = MarkAsDuplicatedService.RequestModel(
        userId,
        systematicStudyId,
        studyReviewId,
        duplicatedStudyIds,
        stage,
        scope
    )

    fun toReviewerRequestModel(userId: UUID, systematicStudyId: UUID, reviewerId: UUID, referenceStudyId: Long)
            = MarkReviewerStudyAsDuplicatedService.RequestModel(
        userId,
        systematicStudyId,
        reviewerId,
        referenceStudyId,
        duplicatedStudyIds,
        stage
    )
}