package br.all.application.study.update.implementation

import br.all.application.review.repository.SystematicStudyRepository
import br.all.application.review.repository.fromDto
import br.all.application.reviewmode.repository.ReviewerStudyRepository
import br.all.application.reviewmode.repository.ReviewModeRepository
import br.all.application.reviewmode.assign.AssignStudiesPresenter
import br.all.application.reviewmode.assign.AssignStudiesService
import br.all.domain.shared.exception.EntityNotFoundException
import br.all.domain.shared.exception.UnauthorizedUserException
import br.all.application.shared.presenter.prepareIfFailsPreconditions
import br.all.application.study.majority.MajorityDecisionApplier
import br.all.application.study.repository.StudyReviewRepository
import br.all.application.study.repository.fromDto
import br.all.application.study.repository.toDto
import br.all.domain.model.study.SelectionStatus
import br.all.application.study.update.interfaces.UpdateStudyReviewStatusService.RequestModel
import br.all.application.study.update.interfaces.UpdateStudyReviewStatusPresenter
import br.all.application.study.update.interfaces.UpdateStudyReviewStatusService
import br.all.application.study.update.interfaces.UpdateStudyReviewStatusService.ResponseModel
import br.all.application.user.CredentialsService
import br.all.domain.model.protocol.Criterion
import br.all.domain.model.review.SystematicStudy
import br.all.domain.model.study.StudyReview
import br.all.domain.model.study.StudyReviewStage

class UpdateStudyReviewSelectionService(
    private val systematicStudyRepository: SystematicStudyRepository,
    private val studyReviewRepository: StudyReviewRepository,
    private val credentialsService: CredentialsService,
    private val reviewerStudyRepository: ReviewerStudyRepository? = null,
    private val majorityApplier: MajorityDecisionApplier? = null,
    private val reviewModeRepository: ReviewModeRepository,
    private val assignStudiesService: AssignStudiesService,
) : UpdateStudyReviewStatusService {

    override fun changeStatus(presenter: UpdateStudyReviewStatusPresenter, request: RequestModel){
        val user = credentialsService.loadCredentials(request.userId)?.toUser()

        val systematicStudyDto = systematicStudyRepository.findById(request.systematicStudyId)
        val systematicStudy = systematicStudyDto?.let { SystematicStudy.fromDto(it) }
        presenter.prepareIfFailsPreconditions(user, systematicStudy)

        if(presenter.isDone()) return

        val reviewerId = request.reviewerId
        if (reviewerId != null && reviewerId != request.userId) {
            presenter.prepareFailView(
                UnauthorizedUserException("A reviewer can only classify the studies assigned to himself.")
            )
            return
        }

        for (studyId in request.studyReviewId) {
            val reviewerStudyDto = reviewerId?.let {
                requireNotNull(reviewerStudyRepository) { "ReviewerStudyRepository is required to classify as a reviewer." }
                    .findById(request.systematicStudyId, it, studyId, StudyReviewStage.SELECTION)
            }
            val studyReviewDto =
                if (reviewerId == null) studyReviewRepository.findById(request.systematicStudyId, studyId)
                else reviewerStudyDto?.studyReview
            if(studyReviewDto == null) {
                presenter.prepareFailView(EntityNotFoundException("Study review of id ${request.systematicStudyId} not found."))
                return
            }

            val newStatus = request.status.uppercase()
            if(newStatus == "DUPLICATED" ) {
                val message = "Duplication request must indicate the duplicate study. Please use the proper feature."
                presenter.prepareFailView(IllegalArgumentException(message))
                return
            }

            val studyReview = StudyReview.fromDto(studyReviewDto)
            when(newStatus){
                "UNCLASSIFIED" -> studyReview.declassifyInSelection()
                "INCLUDED" -> studyReview.includeInSelection()
                "EXCLUDED" -> studyReview.excludeInSelection()
                else -> throw IllegalArgumentException("Unknown study review status: ${request.status}.")
            }

            request.criteria.forEach { criterionString ->
                val trimmed = criterionString.trim()
                if (trimmed.isBlank()) {
                    throw IllegalArgumentException("Criterion string cannot be blank")
                }
                val criterion = if (newStatus == "EXCLUDED") {
                    Criterion.toExclude(trimmed)
                } else {
                    Criterion.toInclude(trimmed)
                }
                studyReview.addSelectionCriterion(criterion)
            }

            if (reviewerStudyDto != null) {
                requireNotNull(reviewerStudyRepository)
                    .saveOrUpdate(reviewerStudyDto.copy(studyReview = studyReview.toDto()))
                majorityApplier?.apply(request.systematicStudyId, studyId, StudyReviewStage.SELECTION)
            } else {
                studyReviewRepository.saveOrUpdate(studyReview.toDto())
            }
        }

        val isLastStudyInSelection = request.status.uppercase() != SelectionStatus.UNCLASSIFIED.name &&
            !studyReviewRepository
                .existsBySystematicStudyIdAndSelectionStatusUnclassified(request.systematicStudyId)

        var redistributionErrorMessage: String? = null

        if (isLastStudyInSelection) {
            val reviewMode = reviewModeRepository.findById(request.systematicStudyId)
            if (reviewMode?.extraction != null) {
                var assignmentError: Throwable? = null
                val assignmentPresenter = object : AssignStudiesPresenter {
                    override fun prepareSuccessView(response: AssignStudiesService.ResponseModel) = Unit
                    override fun prepareFailView(throwable: Throwable) {
                        assignmentError = throwable
                    }
                    override fun isDone() = assignmentError != null
                }
                assignStudiesService.assign(
                    assignmentPresenter,
                    AssignStudiesService.RequestModel(
                        request.userId,
                        request.systematicStudyId,
                        StudyReviewStage.EXTRACTION
                    )
                )
                redistributionErrorMessage = assignmentError?.message
            } else if (reviewMode?.selection != null) {
                redistributionErrorMessage = "Extraction review mode is not configured; studies were not redistributed."
            }
        }

        presenter.prepareSuccessView(
            ResponseModel(
                request.userId,
                request.systematicStudyId,
                request.studyReviewId,
                redistributionError = redistributionErrorMessage != null,
                redistributionErrorMessage = redistributionErrorMessage,
            )
        )
    }
}
