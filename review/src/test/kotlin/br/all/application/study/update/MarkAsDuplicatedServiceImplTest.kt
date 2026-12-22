package br.all.application.study.update

import br.all.application.review.repository.SystematicStudyRepository
import br.all.application.reviewmode.repository.ReviewerStudyRepository
import br.all.application.shared.service.AuthorizationService
import br.all.application.shared.service.ReviewCollaborationChecker
import br.all.application.study.find.service.StudyReviewScope
import br.all.domain.shared.exception.EntityNotFoundException
import br.all.application.study.repository.StudyReviewRepository
import br.all.application.study.update.implementation.MarkAsDuplicatedServiceImpl
import br.all.application.study.update.interfaces.MarkAsDuplicatedPresenter
import br.all.application.study.util.TestDataFactory
import br.all.application.user.CredentialsService
import br.all.application.util.PreconditionCheckerMockingNew
import br.all.domain.shared.user.Role
import io.mockk.*
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import org.junit.jupiter.api.*
import org.junit.jupiter.api.extension.ExtendWith

@Tag("UnitTest")
@Tag("ServiceTest")
@ExtendWith(MockKExtension::class)
class MarkAsDuplicatedServiceImplTest {

    @MockK(relaxed = true) private lateinit var studyReviewRepository: StudyReviewRepository
    @MockK(relaxed = true) private lateinit var reviewerStudyRepository: ReviewerStudyRepository
    @MockK(relaxed = true) private lateinit var reviewCollaborationChecker: ReviewCollaborationChecker
    @MockK(relaxed = true) private lateinit var authorizationService: AuthorizationService
    @MockK(relaxUnitFun = true) private lateinit var systematicStudyRepository: SystematicStudyRepository
    @MockK private lateinit var credentialService: CredentialsService
    @MockK(relaxed = true) private lateinit var presenter: MarkAsDuplicatedPresenter

    private lateinit var sut: MarkAsDuplicatedServiceImpl

    private lateinit var factory: TestDataFactory
    private lateinit var preconditionCheckerMocking: PreconditionCheckerMockingNew

    @BeforeEach
    fun setUp() {
        factory = TestDataFactory()
        preconditionCheckerMocking = PreconditionCheckerMockingNew(
            presenter,
            credentialService,
            systematicStudyRepository,
            factory.researcherId,
            factory.systematicStudyId
        )
        sut = MarkAsDuplicatedServiceImpl(
            systematicStudyRepository,
            studyReviewRepository,
            credentialService,
            reviewerStudyRepository,
            reviewCollaborationChecker,
            authorizationService,
        )
    }

    @Nested
    @Tag("ValidClasses")
    @DisplayName("When successfully marking Study Reviews as duplicated")
    inner class WhenSuccessfullyMarkingAsDuplicated {

    }

    @Test
    fun `should mark source study as duplicated`() {
        val sourceDto = factory.generateDto()
        val destinationDto = factory.generateDto(studyReviewId = 10L)
        val request = factory.markAsDuplicatedRequestModel(destinationDto.studyReviewId, listOf(sourceDto.studyReviewId))

        preconditionCheckerMocking.makeEverythingWork()

        every { studyReviewRepository.findById(request.systematicStudyId, request.referenceStudyId) } returns destinationDto
        every { studyReviewRepository.findById(request.systematicStudyId, request.duplicatedStudyIds.first()) } returns sourceDto

        sut.markAsDuplicated(presenter, request)

        verify { presenter.prepareSuccessView(any()) }
    }

    @Test
    fun `should mark reviewer copies as duplicated in collaborative review`() {
        val request = factory.markAsDuplicatedRequestModel(10L, listOf(11L))
        val reference = factory.reviewerStudyDto(
            request.systematicStudyId, request.referenceStudyId, request.userId, request.stage
        )
        val duplicate = factory.reviewerStudyDto(
            request.systematicStudyId, request.duplicatedStudyIds.single(), request.userId, request.stage
        )

        preconditionCheckerMocking.makeEverythingWork()
        every { reviewCollaborationChecker.isCollaborative(request.systematicStudyId) } returns true
        every {
            reviewerStudyRepository.findById(
                request.systematicStudyId,
                request.userId,
                request.referenceStudyId,
                request.stage,
            )
        } returns reference
        every {
            reviewerStudyRepository.findById(
                request.systematicStudyId,
                request.userId,
                request.duplicatedStudyIds.single(),
                request.stage,
            )
        } returns duplicate

        sut.markAsDuplicated(presenter, request)

        verify(exactly = 1) {
            reviewerStudyRepository.saveOrUpdate(match { it.studyReview.selectionStatus == "DUPLICATED" })
        }
        verify(exactly = 0) { studyReviewRepository.saveOrUpdate(any()) }
        verify { presenter.prepareSuccessView(any()) }
    }

    @Test
    fun `should mark main studies when scope is agreement`() {
        val request = factory.markAsDuplicatedRequestModel(10L, listOf(11L))
            .copy(scope = StudyReviewScope.AGREEMENT)
        val reference = factory.generateDto(
            systematicStudyId = request.systematicStudyId,
            studyReviewId = request.referenceStudyId,
        )
        val duplicate = factory.generateDto(
            systematicStudyId = request.systematicStudyId,
            studyReviewId = request.duplicatedStudyIds.single(),
        )

        every { reviewCollaborationChecker.isCollaborative(request.systematicStudyId) } returns true
        every {
            authorizationService.authorize(
                presenter,
                request.userId,
                request.systematicStudyId,
                setOf(Role.OWNER),
            )
        } returns mockk<AuthorizationService.AuthorizationContext>()
        every {
            studyReviewRepository.findById(request.systematicStudyId, request.referenceStudyId)
        } returns reference
        every {
            studyReviewRepository.findById(request.systematicStudyId, request.duplicatedStudyIds.single())
        } returns duplicate

        sut.markAsDuplicated(presenter, request)

        verify(exactly = 1) {
            studyReviewRepository.saveOrUpdate(match { it.selectionStatus == "DUPLICATED" })
        }
        verify(exactly = 0) { reviewerStudyRepository.saveOrUpdate(any()) }
        verify(exactly = 1) {
            authorizationService.authorize(
                presenter,
                request.userId,
                request.systematicStudyId,
                setOf(Role.OWNER),
            )
        }
        verify { presenter.prepareSuccessView(any()) }
    }


    @Nested
    @Tag("InvalidClasses")
    @DisplayName("When failing to mark Study Reviews as duplicated")
    inner class WhenFailingToMarkAsDuplicated {

        @Test
        fun `should not be able to update with non-existent source`() {
            val destinationDto = factory.generateDto(studyReviewId = 10L)
            // Create a request where keptStudyReviewId (destination) is 13L, and duplicateIds contains 10L (the source)
            val request = factory.markAsDuplicatedRequestModel(13L, listOf(10L))

            preconditionCheckerMocking.makeEverythingWork()

            // For this test, the source study (duplicate) should not exist:
            every { studyReviewRepository.findById(request.systematicStudyId, request.duplicatedStudyIds.first()) } returns null
            // The destination study exists:
            every { studyReviewRepository.findById(request.systematicStudyId, request.referenceStudyId) } returns destinationDto

            sut.markAsDuplicated(presenter, request)

            verify { presenter.prepareFailView(match { it is EntityNotFoundException }) }
        }


        @Test
        fun `should not mark as duplicated when unauthenticated`() {
            val request = factory.markAsDuplicatedRequestModel(13L, listOf(10L))

            preconditionCheckerMocking.testForUnauthenticatedUser(presenter, request) { _, _ ->
                sut.markAsDuplicated(presenter, request)
            }
        }

        @Test
        fun `should not mark as duplicated when unauthorized`() {
            val request = factory.markAsDuplicatedRequestModel(13L, listOf(10L))

            preconditionCheckerMocking.testForUnauthorizedUser(presenter, request) { _, _ ->
                sut.markAsDuplicated(presenter, request)
            }
        }

        @Test
        fun `should not mark as duplicated when systematic study does not exist`() {
            val request = factory.markAsDuplicatedRequestModel(13L, listOf(10L))

            preconditionCheckerMocking.testForNonexistentSystematicStudy(presenter, request) { _, _ ->
                sut.markAsDuplicated(presenter, request)
            }
        }
    }
}
