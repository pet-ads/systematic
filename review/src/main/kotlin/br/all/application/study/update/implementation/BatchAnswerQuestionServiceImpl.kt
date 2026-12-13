package br.all.application.study.update.implementation

import br.all.application.question.repository.QuestionRepository
import br.all.application.question.repository.fromDto
import br.all.application.review.repository.SystematicStudyRepository
import br.all.application.review.repository.fromDto
import br.all.application.reviewmode.repository.ReviewerStudyRepository
import br.all.domain.shared.exception.EntityNotFoundException
import br.all.application.shared.presenter.prepareIfFailsPreconditions
import br.all.application.study.access.StudyReviewAccess
import br.all.application.study.find.service.StudyReviewScope
import br.all.application.study.repository.StudyReviewRepository
import br.all.application.study.repository.fromDto
import br.all.application.study.repository.toDto
import br.all.application.study.update.interfaces.BatchAnswerQuestionPresenter
import br.all.application.study.update.interfaces.BatchAnswerQuestionService
import br.all.application.study.update.interfaces.BatchAnswerQuestionService.RequestModel
import br.all.application.study.update.interfaces.BatchAnswerQuestionService.RequestModel.AnswerDetail
import br.all.application.study.update.interfaces.BatchAnswerQuestionService.ResponseModel
import br.all.application.study.update.interfaces.BatchAnswerQuestionService.FailedAnswer
import br.all.application.study.update.interfaces.BatchAnswerQuestionService.LabelDto
import br.all.application.user.CredentialsService
import br.all.domain.model.question.Label
import br.all.domain.model.question.LabeledScale
import br.all.domain.model.question.NumberScale
import br.all.domain.model.question.PickList
import br.all.domain.model.question.PickMany
import br.all.domain.model.question.Question
import br.all.domain.model.question.QuestionContextEnum
import br.all.domain.model.question.Textual
import br.all.domain.model.review.SystematicStudy
import br.all.domain.model.study.Answer
import br.all.domain.model.study.StudyReview
import br.all.domain.model.study.StudyReviewStage
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class BatchAnswerQuestionServiceImpl(
    private val studyReviewRepository: StudyReviewRepository,
    private val questionRepository: QuestionRepository,
    private val systematicStudyRepository: SystematicStudyRepository,
    private val credentialsService: CredentialsService,
    reviewerStudyRepository: ReviewerStudyRepository? = null,
): BatchAnswerQuestionService {

    private val studyReviewAccess = StudyReviewAccess(studyReviewRepository, reviewerStudyRepository)

    @Transactional
    override fun batchAnswerQuestion(
        presenter: BatchAnswerQuestionPresenter,
        request: RequestModel
    ) {
        val user = credentialsService.loadCredentials(request.userId)?.toUser()

        val systematicStudyDto = systematicStudyRepository.findById(request.systematicStudyId)
        val systematicStudy = systematicStudyDto?.let { SystematicStudy.fromDto(it) }

        presenter.prepareIfFailsPreconditions(user, systematicStudy)
        if (presenter.isDone()) return

        val reviewerId = if (systematicStudy!!.collaborators.size == 1 || request.scope == StudyReviewScope.AGREEMENT) null else request.reviewerId

        val stage = StudyReviewStage.EXTRACTION
        studyReviewAccess.validate(request.userId, reviewerId, stage)?.let {
            presenter.prepareFailView(it)
            return
        }

        val target = studyReviewAccess.open(request.systematicStudyId, request.studyReviewId, reviewerId, stage)
        if (target == null) {
            val message = "Review with id ${request.studyReviewId} in systematic study ${request.systematicStudyId} does not exist!"
            presenter.prepareFailView(EntityNotFoundException(message))
            return
        }
        val review = StudyReview.fromDto(target.dto)

        val successfulQuestionIds = mutableListOf<UUID>()
        val failedAnswers = mutableListOf<FailedAnswer>()

        for (answerDetail in request.answers) {
            try {
                val questionDto = questionRepository.findById(request.systematicStudyId, answerDetail.questionId)

                if (questionDto == null) throw EntityNotFoundException("Question with id ${answerDetail.questionId} in systematic study ${request.systematicStudyId} was not found!")

                val question = Question.fromDto(questionDto)
                val answer = convertAnswer(question, answerDetail, questionDto.questionType)

                if (questionDto.context == QuestionContextEnum.ROB) {
                    review.answerQualityQuestionOf(answer)
                } else {
                    review.answerFormQuestionOf(answer)
                }

                successfulQuestionIds.add(answerDetail.questionId)
            } catch (e: Exception) {
                failedAnswers.add(
                    FailedAnswer(
                        questionId = answerDetail.questionId,
                        reason = e.message ?: "An unknown error occurred!"
                    )
                )
            }
        }

        target.save(review.toDto())

        presenter.prepareSuccessView(
            ResponseModel(
                userId = request.userId,
                systematicStudyId = request.systematicStudyId,
                studyReviewId = request.studyReviewId,
                succeededAnswers = successfulQuestionIds,
                failedAnswers = failedAnswers,
                totalAnswered = successfulQuestionIds.size
            )
        )
    }

    private fun convertAnswer(
        question: Question<*>,
        detail: AnswerDetail,
        questionType: String
    ): Answer<*> {
        if (detail.type != questionType) {
            throw IllegalArgumentException("Type mismatch: Request payload type is '${detail.type}', but question ${question.id} is of type '${questionType}'")
        }
        return when {
            questionType == "TEXTUAL" && detail.answer is String -> (question as Textual).answer(detail.answer)
            questionType == "PICK_LIST" && detail.answer is String -> (question as PickList).answer(detail.answer)
            questionType == "PICK_MANY" && detail.answer is List<*> -> {
                val stringList = detail.answer.map {
                    it as? String ?: throw IllegalArgumentException("All items in the answer list for PICK_MANY must be strings.")
                }
                (question as PickMany).answer(stringList)
            }
            questionType == "NUMBERED_SCALE" && detail.answer is Int -> (question as NumberScale).answer(detail.answer)
            questionType == "LABELED_SCALE" -> {
                when (val answer = detail.answer) {
                    is LinkedHashMap<*, *> -> {
                        (answer["name"] as? String)?.let { name ->
                            (answer["value"] as? Int)?.let { value ->
                                (question as LabeledScale).answer(Label(name, value))
                            }
                        } ?: throw IllegalArgumentException("Invalid labeled scale answer: missing 'name' or 'value'")
                    }
                    is LabelDto -> {
                        (question as LabeledScale).answer(Label(answer.name, answer.value))
                    }
                    else -> {
                        throw IllegalArgumentException("Unsupported answer type for 'LABELED_SCALE'")
                    }
                }
            }
            else -> throw IllegalArgumentException("Answer type of '${detail.answer.javaClass}' is not compatible with question type '${questionType}'")
        }
    }
}