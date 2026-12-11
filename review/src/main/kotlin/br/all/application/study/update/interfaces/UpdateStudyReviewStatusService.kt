package br.all.application.study.update.interfaces

import br.all.application.study.find.service.StudyReviewScope
import br.all.domain.model.study.StudyReviewStage
import java.util.*

interface UpdateStudyReviewStatusService {
    fun changeStatus(presenter: UpdateStudyReviewStatusPresenter, request: RequestModel)

    data class RequestModel(
        val userId: UUID,
        val systematicStudyId: UUID,
        val studyReviewId: List<Long>,
        val status: String,
        val criteria: Set<String>,
        val reviewerId: UUID? = null,
        val stage: StudyReviewStage? = null,
        val scope: StudyReviewScope? = StudyReviewScope.AUTO,
    )

    class ResponseModel(
        val userId: UUID,
        val systematicStudyId: UUID,
        val studyReviewId: List<Long>,
        val redistributionError: Boolean = false,
        val redistributionErrorMessage: String? = null,
    )

}
