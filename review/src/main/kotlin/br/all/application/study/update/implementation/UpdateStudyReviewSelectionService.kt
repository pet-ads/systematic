package br.all.application.study.update.implementation

import br.all.application.review.repository.SystematicStudyRepository
import br.all.application.review.repository.fromDto
import br.all.application.reviewmode.assign.AssignStudiesPresenter
import br.all.application.reviewmode.repository.ReviewerStudyRepository
import br.all.application.reviewmode.repository.ReviewModeRepository
import br.all.application.reviewmode.assign.AssignStudiesService
import br.all.application.reviewmode.repository.toDomain
import br.all.application.reviewmode.repository.toDto
import br.all.application.shared.presenter.prepareIfFailsPreconditions
import br.all.application.study.find.service.StudyReviewScope
import br.all.application.study.majority.MajorityDecisionApplier
import br.all.application.study.repository.StudyReviewRepository
import br.all.application.study.repository.fromDto
import br.all.application.study.repository.toDto
import br.all.application.study.update.interfaces.UpdateStudyReviewStatusService.RequestModel
import br.all.application.study.update.interfaces.UpdateStudyReviewStatusPresenter
import br.all.application.study.update.interfaces.UpdateStudyReviewStatusService
import br.all.application.study.update.interfaces.UpdateStudyReviewStatusService.ResponseModel
import br.all.application.user.CredentialsService
import br.all.domain.model.protocol.Criterion
import br.all.domain.model.review.SystematicStudy
import br.all.domain.model.study.SelectionStatus
import br.all.domain.model.study.StudyReview
import br.all.domain.model.study.StudyReviewStage
import br.all.domain.shared.exception.EntityNotFoundException
import java.util.UUID
import org.springframework.transaction.annotation.Transactional

@Transactional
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

        if (systematicStudy!!.collaborators.size == 1 || request.scope == StudyReviewScope.AGREEMENT) changeReviewStudies(presenter, request)
        else changeReviewerStudies(presenter, request, request.userId)
    }

    private fun changeReviewerStudies(
        presenter: UpdateStudyReviewStatusPresenter,
        request: RequestModel,
        reviewerId: UUID,
    ) {
        val repository = requireNotNull(reviewerStudyRepository) {
            "ReviewerStudyRepository is required to classify as a reviewer."
        }

        for (studyId in request.studyReviewId) {
            val reviewerStudyDto = repository.findById(request.systematicStudyId, reviewerId, studyId, STAGE)
            if (reviewerStudyDto == null) {
                presenter.prepareFailView(
                    EntityNotFoundException("Study $studyId is not assigned to reviewer $reviewerId in stage $STAGE.")
                )
                return
            }

            if (request.status.uppercase() == "DUPLICATED") {
                val message = "Duplication request must indicate the duplicate study. Please use the proper feature."
                presenter.prepareFailView(IllegalArgumentException(message))
                return
            }

            val reviewerStudy = reviewerStudyDto.toDomain()
            reviewerStudy.classify(request.status, request.criteria)

            repository.saveOrUpdate(reviewerStudy.toDto())
            majorityApplier?.apply(request.systematicStudyId, studyId, STAGE)
        }

        prepareSuccessAfterSelection(presenter, request)
    }

    private fun changeReviewStudies(presenter: UpdateStudyReviewStatusPresenter, request: RequestModel) {
        for (studyId in request.studyReviewId) {
            val studyReviewDto = studyReviewRepository.findById(request.systematicStudyId, studyId)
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
                "UNCLASSIFIED" -> {
                    removeDuplicateRelationship(studyReview)
                    studyReview.declassifyInSelection()
                }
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

            studyReviewRepository.saveOrUpdate(studyReview.toDto())
        }

        prepareSuccessAfterSelection(presenter, request)
    }

    private fun prepareSuccessAfterSelection(
        presenter: UpdateStudyReviewStatusPresenter,
        request: RequestModel,
    ) {
        if(presenter.isDone()) return
        var redistributionErrorMessage: String? = null
        val isLastStudyInSelection = request.status.uppercase() != SelectionStatus.UNCLASSIFIED.name &&
            !studyReviewRepository
                .existsBySystematicStudyIdAndSelectionStatusUnclassified(request.systematicStudyId)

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

    private companion object {
        val STAGE = StudyReviewStage.SELECTION
    }

    private fun removeDuplicateRelationship(
        studyReview: StudyReview
    ) {
        val originalStudyId = studyReview.originalStudyId ?: return

        if(studyReview.selectionStatus != SelectionStatus.DUPLICATED) return

        val originalStudyDto = studyReviewRepository.findById(
            studyReview.systematicStudyId.value(),
            originalStudyId.value()
        ) ?: throw EntityNotFoundException(
            "Original study review of id ${originalStudyId.value()} not found."
        )

        val originalStudy = StudyReview.fromDto(originalStudyDto)

        originalStudy.removeDuplicate(studyReview)

        studyReviewRepository.saveOrUpdate(originalStudy.toDto())
    }
}
