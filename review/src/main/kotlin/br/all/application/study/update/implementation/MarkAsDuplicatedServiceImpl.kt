package br.all.application.study.update.implementation

import br.all.application.review.repository.SystematicStudyRepository
import br.all.application.review.repository.fromDto
import br.all.application.reviewmode.repository.ReviewerStudyRepository
import br.all.application.reviewmode.repository.toDomain
import br.all.application.reviewmode.repository.toDto
import br.all.domain.shared.exception.EntityNotFoundException
import br.all.application.shared.presenter.prepareIfFailsPreconditions
import br.all.application.shared.service.AuthorizationService
import br.all.application.shared.service.ReviewCollaborationChecker
import br.all.application.study.find.service.StudyReviewScope
import br.all.application.study.repository.StudyReviewRepository
import br.all.application.study.repository.fromDto
import br.all.application.study.repository.toDto
import br.all.application.study.update.interfaces.MarkAsDuplicatedPresenter
import br.all.application.study.update.interfaces.MarkAsDuplicatedService
import br.all.application.user.CredentialsService
import br.all.domain.model.review.SystematicStudy
import br.all.domain.model.reviewmode.ReviewerStudy
import br.all.domain.model.study.StudyReview
import br.all.domain.model.study.StudyReviewStage
import br.all.domain.shared.user.Role

class MarkAsDuplicatedServiceImpl(
    private val systematicStudyRepository: SystematicStudyRepository,
    private val studyReviewRepository: StudyReviewRepository,
    private val credentialsService: CredentialsService,
    private val reviewerStudyRepository: ReviewerStudyRepository,
    private val reviewCollaborationChecker: ReviewCollaborationChecker,
    private val authorizationService: AuthorizationService,
) : MarkAsDuplicatedService {

    override fun markAsDuplicated(
        presenter: MarkAsDuplicatedPresenter,
        request: MarkAsDuplicatedService.RequestModel
    ) {
        if (request.scope == StudyReviewScope.AGREEMENT) {
            if (
                authorizationService.authorize(
                    presenter,
                    request.userId,
                    request.systematicStudyId,
                    setOf(Role.OWNER),
                ) == null
            ) return
        } else {
            val user = credentialsService.loadCredentials(request.userId)?.toUser()
            val systematicStudyDto = systematicStudyRepository.findById(request.systematicStudyId)
            val systematicStudy = systematicStudyDto?.let { SystematicStudy.fromDto(it) }

            presenter.prepareIfFailsPreconditions(user, systematicStudy)
            if (presenter.isDone()) return
        }

        val isCollaborative = reviewCollaborationChecker.isCollaborative(request.systematicStudyId)
        if (isCollaborative && request.scope == StudyReviewScope.AUTO) {
            markReviewerCopiesAsDuplicated(presenter, request)
            return
        }

        markStudyReviewsAsDuplicated(presenter, request)
    }

    private fun markStudyReviewsAsDuplicated(
        presenter: MarkAsDuplicatedPresenter,
        request: MarkAsDuplicatedService.RequestModel,
    ) {
        val referenceStudyDto = studyReviewRepository.findById(request.systematicStudyId, request.referenceStudyId)
        if (referenceStudyDto == null) {
            presenter.prepareFailView(EntityNotFoundException("Reference study review with id ${request.referenceStudyId} not found."))
            return
        }
        val referenceStudyReview = StudyReview.fromDto(referenceStudyDto)

        val duplicates = request.duplicatedStudyIds.map { duplicateId ->
            val dupDto = studyReviewRepository.findById(request.systematicStudyId, duplicateId)
            if (dupDto == null) {
                presenter.prepareFailView(EntityNotFoundException("Study review to be marked as duplicated with id $duplicateId not found."))
                return
            }
            StudyReview.fromDto(dupDto)
        }

        when (request.stage) {
            StudyReviewStage.SELECTION ->
                referenceStudyReview.markAsDuplicatedInSelection(duplicates)

            StudyReviewStage.EXTRACTION ->
                referenceStudyReview.markAsDuplicatedInExtraction(duplicates)
        }

        duplicates.forEach { duplicate ->
            studyReviewRepository.saveOrUpdate(duplicate.toDto())
        }
        studyReviewRepository.saveOrUpdate(referenceStudyReview.toDto())

        val response = MarkAsDuplicatedService.ResponseModel(
            userId = request.userId,
            systematicStudyId = request.systematicStudyId,
            duplicatedStudies = request.duplicatedStudyIds,
            referenceStudyId = request.referenceStudyId,
        )
        presenter.prepareSuccessView(response)
    }

    private fun markReviewerCopiesAsDuplicated(
        presenter: MarkAsDuplicatedPresenter,
        request: MarkAsDuplicatedService.RequestModel,
    ) {
        val duplicatedIds = request.duplicatedStudyIds.distinct()
        if (request.referenceStudyId in duplicatedIds) {
            presenter.prepareFailView(IllegalArgumentException("A study can not be marked as duplicate of itself."))
            return
        }

        val referenceDto = reviewerStudyRepository.findById(
            request.systematicStudyId,
            request.userId,
            request.referenceStudyId,
            request.stage,
        )
        if (referenceDto == null) {
            presenter.prepareFailView(
                EntityNotFoundException(
                    "Reference study review with id ${request.referenceStudyId} is not assigned to reviewer ${request.userId} in stage ${request.stage}."
                )
            )
            return
        }
        val reference = referenceDto.toDomain()

        val duplicates = mutableListOf<ReviewerStudy>()
        for (duplicateId in duplicatedIds) {
            val duplicateDto = reviewerStudyRepository.findById(
                request.systematicStudyId,
                request.userId,
                duplicateId,
                request.stage,
            )
            if (duplicateDto == null) {
                presenter.prepareFailView(
                    EntityNotFoundException(
                        "Study review to be marked as duplicated with id $duplicateId is not assigned to reviewer ${request.userId} in stage ${request.stage}."
                    )
                )
                return
            }
            duplicates += duplicateDto.toDomain()
        }

        reference.markAsReferenceOf(duplicates)
        duplicates.forEach { reviewerStudyRepository.saveOrUpdate(it.toDto()) }
        reviewerStudyRepository.saveOrUpdate(reference.toDto())

        presenter.prepareSuccessView(
            MarkAsDuplicatedService.ResponseModel(
                userId = request.userId,
                systematicStudyId = request.systematicStudyId,
                duplicatedStudies = request.duplicatedStudyIds,
                referenceStudyId = request.referenceStudyId,
            )
        )
    }
}

