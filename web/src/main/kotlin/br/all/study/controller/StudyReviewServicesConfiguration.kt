package br.all.study.controller

import br.all.application.agreement.visibility.AgreementVisibilityPolicy
import br.all.application.question.repository.QuestionRepository
import br.all.application.review.repository.SystematicStudyRepository
import br.all.application.reviewmode.repository.ReviewModeRepository
import br.all.application.reviewmode.repository.ReviewerStudyRepository
import br.all.application.reviewmode.repository.ReviewerStudySearchRepository
import br.all.application.reviewmode.assign.AssignStudiesService
import br.all.application.shared.service.AuthorizationService
import br.all.application.shared.service.ReviewCollaborationChecker
import br.all.application.study.create.CreateStudyReviewServiceImpl
import br.all.application.study.find.presenter.FindAllStudyReviewsBySourcePresenter
import br.all.application.study.find.presenter.FindAllStudyReviewsPresenter
import br.all.application.study.find.presenter.FindStudyReviewPresenter
import br.all.application.study.find.service.*
import br.all.application.study.majority.MajorityDecisionApplier
import br.all.application.study.repository.StudyReviewRepository
import br.all.application.study.update.implementation.*
import br.all.application.study.update.interfaces.UpdateStudyReviewStatusPresenter
import br.all.application.user.CredentialsService
import br.all.domain.services.IdGeneratorService
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class StudyReviewServicesConfiguration {

    @Bean
    fun createStudyReviewService(
        systematicStudyRepository: SystematicStudyRepository,
        studyReviewRepository: StudyReviewRepository,
        credentialsService: CredentialsService,
        idGenerator: IdGeneratorService
    ) = CreateStudyReviewServiceImpl(
        systematicStudyRepository, studyReviewRepository, credentialsService, idGenerator
    )

    @Bean
    fun updateStudyReviewService(
        systematicStudyRepository: SystematicStudyRepository,
        studyReviewRepository: StudyReviewRepository,
        credentialsService: CredentialsService,
    ) = UpdateStudyReviewServiceImpl(
        systematicStudyRepository, studyReviewRepository, credentialsService,
    )

    @Bean
    fun findAllReviewService(
        systematicStudyRepository: SystematicStudyRepository,
        studyReviewRepository: StudyReviewRepository,
        findAllStudyReviewsPresenter: FindAllStudyReviewsPresenter,
        credentialsService: CredentialsService
    ) = FindAllStudyReviewsServiceImpl(
        systematicStudyRepository, studyReviewRepository, credentialsService
    )

    @Bean
    fun findAllReviewBySourceService(
        systematicStudyRepository: SystematicStudyRepository,
        studyReviewRepository: StudyReviewRepository,
        //protocolRepository: ProtocolRepository,
        findAllStudyReviewsBySourcePresenter: FindAllStudyReviewsBySourcePresenter,
        credentialsService: CredentialsService
    ) = FindAllStudyReviewsBySourceServiceImpl(
        systematicStudyRepository, studyReviewRepository, credentialsService
    )

    @Bean
    fun findAllReviewBySessionService(
        systematicStudyRepository: SystematicStudyRepository,
        studyReviewRepository: StudyReviewRepository,
        credentialsService: CredentialsService
    ) = FindAllStudyReviewsBySessionServiceImpl(
        systematicStudyRepository, studyReviewRepository, credentialsService
    )

    @Bean
    fun findAllIncludedStudyReviewsService(
        systematicStudyRepository: SystematicStudyRepository,
        studyReviewRepository: StudyReviewRepository,
        credentialsService: CredentialsService,
    ) = FindAllIncludedStudyReviewsServiceImpl(
        systematicStudyRepository, studyReviewRepository, credentialsService
    )

    @Bean
    fun findReviewService(
        systematicStudyRepository: SystematicStudyRepository,
        studyReviewRepository: StudyReviewRepository,
        findStudyReviewPresenter: FindStudyReviewPresenter,
        credentialsService: CredentialsService
    ) = FindStudyReviewServiceImpl(
        systematicStudyRepository, studyReviewRepository, credentialsService
    )

    @Bean
    fun findAllByAuthorService(
        systematicStudyRepository: SystematicStudyRepository,
        studyReviewRepository: StudyReviewRepository,
        credentialsService: CredentialsService
    ) = FindAllStudyReviewsByAuthorServiceImpl(
        systematicStudyRepository, studyReviewRepository, credentialsService
    )

    @Bean
    fun findAllByReviewerService(
        authorizationService: AuthorizationService,
        reviewerStudyRepository: ReviewerStudyRepository,
        agreementVisibilityPolicy: AgreementVisibilityPolicy,
    ) = FindAllStudyReviewsByReviewerServiceImpl(
        authorizationService, reviewerStudyRepository, agreementVisibilityPolicy
    )

    @Bean
    fun updateReviewSelectionService(
        systematicStudyRepository: SystematicStudyRepository,
        studyReviewRepository: StudyReviewRepository,
        updateStudyReviewStatusPresenter: UpdateStudyReviewStatusPresenter,
        credentialsService: CredentialsService,
        reviewerStudyRepository: ReviewerStudyRepository,
        majorityApplier: MajorityDecisionApplier,
        reviewModeRepository: ReviewModeRepository,
        assignStudiesService: AssignStudiesService,
    ) = UpdateStudyReviewSelectionService(
        systematicStudyRepository, studyReviewRepository, credentialsService, reviewerStudyRepository, majorityApplier,
        reviewModeRepository, assignStudiesService
    )

    @Bean
    fun updateReviewExtractionService(
        systematicStudyRepository: SystematicStudyRepository,
        studyReviewRepository: StudyReviewRepository,
        updateStudyReviewStatusPresenter: UpdateStudyReviewStatusPresenter,
        credentialsService: CredentialsService,
        reviewerStudyRepository: ReviewerStudyRepository,
        majorityApplier: MajorityDecisionApplier,
    ) = UpdateStudyReviewExtractionService(
        systematicStudyRepository, studyReviewRepository, credentialsService, reviewerStudyRepository, majorityApplier
    )

    @Bean
    fun updateReviewPriorityService(
        systematicStudyRepository: SystematicStudyRepository,
        studyReviewRepository: StudyReviewRepository,
        updateStudyReviewStatusPresenter: UpdateStudyReviewStatusPresenter,
        credentialsService: CredentialsService,
        reviewerStudyRepository: ReviewerStudyRepository,
    ) = UpdateStudyReviewPriorityService(
        systematicStudyRepository,
        studyReviewRepository,
        credentialsService,
        reviewerStudyRepository
    )

    @Bean
    fun markAsDuplicatedService(
        systematicStudyRepository: SystematicStudyRepository,
        studyReviewRepository: StudyReviewRepository,
        updateStudyReviewStatusPresenter: UpdateStudyReviewStatusPresenter,
        credentialsService: CredentialsService,
        reviewerStudyRepository: ReviewerStudyRepository,
        reviewCollaborationChecker: ReviewCollaborationChecker,
        authorizationService: AuthorizationService,
    ) = MarkAsDuplicatedServiceImpl(
        systematicStudyRepository,
        studyReviewRepository,
        credentialsService,
        reviewerStudyRepository,
        reviewCollaborationChecker,
        authorizationService,
    )

    @Bean
    fun markReviewerStudyAsDuplicatedService(
        systematicStudyRepository: SystematicStudyRepository,
        reviewerStudyRepository: ReviewerStudyRepository,
        credentialsService: CredentialsService
    ) = MarkReviewerStudyAsDuplicatedServiceImpl(
        systematicStudyRepository, reviewerStudyRepository, credentialsService
    )

    @Bean
    fun batchAnswerQuestionService(
        studyReviewRepository: StudyReviewRepository,
        questionRepository: QuestionRepository,
        systematicStudyRepository: SystematicStudyRepository,
        credentialsService: CredentialsService,
        reviewerStudyRepository: ReviewerStudyRepository,
    ) = BatchAnswerQuestionServiceImpl(
        studyReviewRepository,
        questionRepository,
        systematicStudyRepository,
        credentialsService,
        reviewerStudyRepository
    )

    @Bean
    fun removeCriteriaService(
        studyReviewRepository: StudyReviewRepository,
        systematicStudyRepository: SystematicStudyRepository,
        credentialsService: CredentialsService,
        reviewerStudyRepository: ReviewerStudyRepository,
    ) = RemoveCriteriaServiceImpl(
        studyReviewRepository,
        systematicStudyRepository,
        credentialsService,
        reviewerStudyRepository
    )

    @Bean
    fun findAllStudyReviewsByAdvancedSearchService(
        systematicStudyRepository: SystematicStudyRepository,
        studyReviewRepository: StudyReviewRepository,
        reviewerStudyRepository: ReviewerStudySearchRepository,
        credentialsService: CredentialsService
    ) = FindAllStudyReviewsByAdvancedSearchServiceImpl(
        systematicStudyRepository,
        studyReviewRepository,
        reviewerStudyRepository,
        credentialsService
    )

    @Bean
    fun majorityDecisionApplier(
        reviewModeRepository: ReviewModeRepository,
        reviewerStudyRepository: ReviewerStudyRepository,
        studyReviewRepository: StudyReviewRepository,
    ) = MajorityDecisionApplier(reviewModeRepository, reviewerStudyRepository, studyReviewRepository)

    @Bean
    fun findReviewerStudyService(
        systematicStudyRepository: SystematicStudyRepository,
        reviewerStudyRepository: ReviewerStudyRepository,
        credentialsService: CredentialsService
    ) = FindReviewerStudyServiceImpl(systematicStudyRepository, reviewerStudyRepository, credentialsService)

    @Bean
    fun findAllReviewerStudiesBySearchService(
        systematicStudyRepository: SystematicStudyRepository,
        reviewerStudySearchRepository: ReviewerStudySearchRepository,
        credentialsService: CredentialsService
    ) = FindAllReviewerStudiesBySearchServiceImpl(
        systematicStudyRepository, reviewerStudySearchRepository, credentialsService
    )
}
