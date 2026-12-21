package br.all.application.reviewmode.collaboration

import java.util.UUID

interface CheckReviewCollaborationService {
    fun check(presenter: CheckReviewCollaborationPresenter, request: RequestModel)

    data class RequestModel(
        val userId: UUID,
        val systematicStudyId: UUID,
    )

    data class ResponseModel(
        val isCollaborative: Boolean,
    )
}
