package br.all.application.study.update.implementation

import br.all.application.review.repository.SystematicStudyRepository
import br.all.application.review.repository.fromDto
import br.all.application.reviewmode.repository.ReviewerStudyRepository
import br.all.application.reviewmode.repository.toDomain
import br.all.application.reviewmode.repository.toDto
import br.all.application.shared.presenter.prepareIfFailsPreconditions
import br.all.application.study.update.interfaces.MarkAsDuplicatedPresenter
import br.all.application.study.update.interfaces.MarkAsDuplicatedService
import br.all.application.study.update.interfaces.MarkReviewerStudyAsDuplicatedService
import br.all.application.study.update.interfaces.MarkReviewerStudyAsDuplicatedService.RequestModel
import br.all.application.user.CredentialsService
import br.all.domain.model.review.SystematicStudy
import br.all.domain.model.reviewmode.ReviewerStudy
import br.all.domain.shared.exception.EntityNotFoundException
import br.all.domain.shared.exception.UnauthorizedUserException

class MarkReviewerStudyAsDuplicatedServiceImpl(
    private val systematicStudyRepository: SystematicStudyRepository,
    private val reviewerStudyRepository: ReviewerStudyRepository,
    private val credentialsService: CredentialsService,
) : MarkReviewerStudyAsDuplicatedService {

    override fun markAsDuplicated(presenter: MarkAsDuplicatedPresenter, request: RequestModel) {
        val user = credentialsService.loadCredentials(request.userId)?.toUser()

        val systematicStudyDto = systematicStudyRepository.findById(request.systematicStudyId)
        val systematicStudy = systematicStudyDto?.let { SystematicStudy.fromDto(it) }

        presenter.prepareIfFailsPreconditions(user, systematicStudy)
        if (presenter.isDone()) return

        if (request.reviewerId != request.userId) {
            presenter.prepareFailView(
                UnauthorizedUserException("A reviewer can only access the studies assigned to himself.")
            )
            return
        }

        val duplicatedIds = request.duplicatedStudyIds.distinct()
        if (request.referenceStudyId in duplicatedIds) {
            presenter.prepareFailView(IllegalArgumentException("A study can not be marked as duplicate of itself."))
            return
        }

        val reference = find(request, request.referenceStudyId)
        if (reference == null) {
            presenter.prepareFailView(notAssigned("Reference study review", request.referenceStudyId, request))
            return
        }

        val duplicates = mutableListOf<ReviewerStudy>()
        for (duplicateId in duplicatedIds) {
            val duplicate = find(request, duplicateId)
            if (duplicate == null) {
                presenter.prepareFailView(notAssigned("Study review to be marked as duplicated", duplicateId, request))
                return
            }
            duplicates += duplicate
        }

        reference.markAsReferenceOf(duplicates)

        duplicates.forEach { reviewerStudyRepository.saveOrUpdate(it.toDto()) }
        reviewerStudyRepository.saveOrUpdate(reference.toDto())

        presenter.prepareSuccessView(
            MarkAsDuplicatedService.ResponseModel(
                userId = request.userId,
                systematicStudyId = request.systematicStudyId,
                referenceStudyId = request.referenceStudyId,
                duplicatedStudies = request.duplicatedStudyIds,
            )
        )
    }

    private fun find(request: RequestModel, studyId: Long): ReviewerStudy? =
        reviewerStudyRepository.findById(request.systematicStudyId, request.reviewerId, studyId, request.stage)
            ?.toDomain()

    private fun notAssigned(description: String, studyId: Long, request: RequestModel) =
        EntityNotFoundException(
            "$description with id $studyId is not assigned to reviewer ${request.reviewerId} in stage ${request.stage}."
        )
}