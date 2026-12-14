package br.all.application.study.update.implementation

import br.all.application.review.repository.SystematicStudyRepository
import br.all.application.review.repository.fromDto
import br.all.application.reviewmode.repository.ReviewerStudyRepository
import br.all.application.reviewmode.repository.toDomain
import br.all.application.reviewmode.repository.toDto
import br.all.application.shared.presenter.prepareIfFailsPreconditions
import br.all.application.study.find.service.StudyReviewScope
import br.all.application.study.repository.StudyReviewRepository
import br.all.application.study.repository.fromDto
import br.all.application.study.repository.toDto
import br.all.application.study.update.interfaces.RemoveCriteriaPresenter
import br.all.application.study.update.interfaces.RemoveCriteriaService
import br.all.application.user.CredentialsService
import br.all.domain.model.protocol.Criterion
import br.all.domain.model.review.SystematicStudy
import br.all.domain.model.study.StudyReview
import br.all.domain.model.study.StudyReviewStage
import br.all.domain.shared.exception.EntityNotFoundException
import br.all.domain.shared.exception.UnauthorizedUserException
import java.util.UUID

class RemoveCriteriaServiceImpl(
    private val studyReviewRepository: StudyReviewRepository,
    private val systematicStudyRepository: SystematicStudyRepository,
    private val credentialsService: CredentialsService,
    private val reviewerStudyRepository: ReviewerStudyRepository? = null,
): RemoveCriteriaService {

    override fun removeCriteria(presenter: RemoveCriteriaPresenter, request: RemoveCriteriaService.RequestModel) {
        val user = credentialsService.loadCredentials(request.userId)?.toUser()

        val systematicStudyDto = systematicStudyRepository.findById(request.systematicStudyId)
        val systematicStudy = systematicStudyDto?.let { SystematicStudy.fromDto(it) }

        presenter.prepareIfFailsPreconditions(user, systematicStudy)
        if (presenter.isDone()) return

        val reviewerId = if (systematicStudy!!.collaborators.size == 1 || request.scope == StudyReviewScope.AGREEMENT) null else request.reviewerId

        if (reviewerId != null && reviewerId != request.userId) {
            presenter.prepareFailView(
                UnauthorizedUserException("A reviewer can only access the studies assigned to himself.")
            )
            return
        }

        if (reviewerId != null) removeFromReviewerStudy(presenter, request, reviewerId)
        else removeFromReviewStudy(presenter, request)
    }

    private fun removeFromReviewerStudy(
        presenter: RemoveCriteriaPresenter,
        request: RemoveCriteriaService.RequestModel,
        reviewerId: UUID,
    ) {
        val repository = requireNotNull(reviewerStudyRepository) {
            "ReviewerStudyRepository is required to work with a reviewer's copy."
        }
        val reviewerStudyDto = repository.findById(request.systematicStudyId, reviewerId, request.studyId, request.stage)
        if (reviewerStudyDto == null) {
            presenter.prepareFailView(
                EntityNotFoundException("Study review of id ${request.systematicStudyId} not found.")
            )
            return
        }

        val reviewerStudy = reviewerStudyDto.toDomain()
        val criteria = reviewerStudy.criteria

        request.criteria
            .filter { it.isNotBlank() }
            .forEach { criterionString ->
                reviewerStudy.criteria
                    .filter { it.description == criterionString }
                    .forEach(reviewerStudy::removeCriterion)
            }

        repository.saveOrUpdate(reviewerStudy.toDto())
        presenter.prepareSuccessView(response(request, criteria))
    }

    private fun removeFromReviewStudy(presenter: RemoveCriteriaPresenter, request: RemoveCriteriaService.RequestModel) {
        val studyReviewDto = studyReviewRepository.findById(request.systematicStudyId, request.studyId)
        if (studyReviewDto == null) {
            presenter.prepareFailView(
                EntityNotFoundException("Study review of id ${request.systematicStudyId} not found.")
            )
            return
        }

        val studyReview = StudyReview.fromDto(studyReviewDto)

        val criteria = when (request.stage) {
            StudyReviewStage.SELECTION -> studyReview.selectionCriteria
            StudyReviewStage.EXTRACTION -> studyReview.extractionCriteria
        }

        request.criteria
            .filter { it.isNotBlank() }
            .forEach { criterionString ->
                when (request.stage) {
                    StudyReviewStage.SELECTION -> {
                        studyReview.selectionCriteria
                            .filter { it.description == criterionString }
                            .forEach(studyReview::removeSelectionCriterion)
                    }

                    StudyReviewStage.EXTRACTION -> {
                        studyReview.extractionCriteria
                            .filter { it.description == criterionString }
                            .forEach(studyReview::removeExtractionCriterion)
                    }
                }
            }

        studyReviewRepository.saveOrUpdate(studyReview.toDto())
        presenter.prepareSuccessView(response(request, criteria))
    }

    private fun response(request: RemoveCriteriaService.RequestModel, criteria: Set<Criterion>) =
        RemoveCriteriaService.ResponseModel(
            request.systematicStudyId,
            request.studyId,
            request.stage,
            criteria.filter { it.type == Criterion.CriterionType.INCLUSION }.map { it.description },
            criteria.filter { it.type == Criterion.CriterionType.EXCLUSION }.map { it.description },
        )
}
