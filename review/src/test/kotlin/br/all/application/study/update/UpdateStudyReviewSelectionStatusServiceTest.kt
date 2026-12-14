package br.all.application.study.update

import br.all.application.review.repository.SystematicStudyRepository
import br.all.application.reviewmode.repository.ReviewerStudyDto
import br.all.application.reviewmode.repository.ReviewerStudyRepository
import br.all.application.reviewmode.repository.ReviewModeRepository
import br.all.application.reviewmode.repository.ReviewModeDto
import br.all.application.reviewmode.repository.SplitDto
import br.all.application.reviewmode.assign.AssignStudiesService
import br.all.application.study.majority.MajorityDecisionApplier
import br.all.domain.shared.exception.EntityNotFoundException
import br.all.application.study.repository.StudyReviewRepository
import br.all.application.study.update.implementation.UpdateStudyReviewSelectionService
import br.all.application.study.update.interfaces.UpdateStudyReviewStatusPresenter
import br.all.application.study.update.interfaces.UpdateStudyReviewStatusService
import br.all.application.study.update.interfaces.UpdateStudyReviewStatusService.ResponseModel
import br.all.application.study.util.TestDataFactory
import br.all.application.user.CredentialsService
import br.all.application.util.PreconditionCheckerMockingNew
import br.all.domain.model.study.StudyReviewStage
import br.all.domain.shared.exception.UnauthorizedUserException
import io.mockk.*
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import org.junit.jupiter.api.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.extension.ExtendWith
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@Tag("UnitTest")
@Tag("ServiceTest")
@ExtendWith(MockKExtension::class)
class UpdateStudyReviewSelectionStatusServiceTest {

    @MockK(relaxed = true) private lateinit var studyReviewRepository: StudyReviewRepository
    @MockK(relaxUnitFun = true) private lateinit var systematicStudyRepository: SystematicStudyRepository
    @MockK private lateinit var credentialService: CredentialsService
    @MockK(relaxed = true) private lateinit var presenter: UpdateStudyReviewStatusPresenter
    @MockK private lateinit var reviewerStudyRepository: ReviewerStudyRepository
    @MockK(relaxed = true) private lateinit var reviewModeRepository: ReviewModeRepository
    @MockK(relaxed = true) private lateinit var assignStudiesService: AssignStudiesService
    @MockK(relaxed = true) private lateinit var majorityApplier: MajorityDecisionApplier


    private lateinit var sut: UpdateStudyReviewSelectionService

    private fun reviewerSut() = UpdateStudyReviewSelectionService(
        systematicStudyRepository, studyReviewRepository, credentialService, reviewerStudyRepository, majorityApplier,
        reviewModeRepository, assignStudiesService
    )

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
        sut = UpdateStudyReviewSelectionService(
            systematicStudyRepository,
            studyReviewRepository,
            credentialService,
            reviewModeRepository = reviewModeRepository,
            assignStudiesService = assignStudiesService,
        )
    }

    @Nested
    @Tag("ValidClasses")
    @DisplayName("When successfully updating a Study Review's selection status")
    inner class WhenSuccessfullyUpdatingAStudyReviewSelection {
        @Test
        fun `should return if it is not the last one in selection`() {
            val dto = factory.generateDto()
            val request = factory.updateStatusRequestModel("INCLUDED", setOf("criteria1"))

            preconditionCheckerMocking.makeEverythingWork(collaborators = setOf(factory.researcherId))
            every { studyReviewRepository.findById(request.systematicStudyId, request.studyReviewId.first()) } returns dto
            every {
                studyReviewRepository.existsBySystematicStudyIdAndSelectionStatusUnclassified(request.systematicStudyId)
            } returns true

            sut.changeStatus(presenter, request)

            verify(exactly = 1) { presenter.prepareSuccessView(any()) }
            verify(exactly = 0) { reviewModeRepository.findById(any()) }
        }

        @Test
        fun `should ignore redistribution if review mode is not configured`() {
            val dto = factory.generateDto()
            val request = factory.updateStatusRequestModel("INCLUDED", setOf("criteria1"))

            preconditionCheckerMocking.makeEverythingWork()
            every { studyReviewRepository.findById(request.systematicStudyId, request.studyReviewId.first()) } returns dto
            every {
                studyReviewRepository.existsBySystematicStudyIdAndSelectionStatusUnclassified(request.systematicStudyId)
            } returns false
            every { reviewModeRepository.findById(request.systematicStudyId) } returns null

            sut.changeStatus(presenter, request)

            verify(exactly = 0) { assignStudiesService.assign(any(), any()) }
        }

        @Test
        fun `should return payload with error if extraction review mode is not configured`() {
            val dto = factory.generateDto()
            val request = factory.updateStatusRequestModel("INCLUDED", setOf("criteria1"))

            preconditionCheckerMocking.makeEverythingWork()
            every { studyReviewRepository.findById(request.systematicStudyId, request.studyReviewId.first()) } returns dto
            every {
                studyReviewRepository.existsBySystematicStudyIdAndSelectionStatusUnclassified(request.systematicStudyId)
            } returns false
            every { reviewModeRepository.findById(request.systematicStudyId) } returns ReviewModeDto(
                systematicStudyId = request.systematicStudyId,
                selection = SplitDto(reviewers = listOf(factory.researcherId), reviewPerStudy = 1),
            )

            sut.changeStatus(presenter, request)

            verify(exactly = 0) { assignStudiesService.assign(any(), any()) }
            val response = slot<ResponseModel>()
            verify { presenter.prepareSuccessView(capture(response)) }
            assertEquals(true, response.captured.redistributionError)
            assertEquals(
                "Extraction review mode is not configured; studies were not redistributed.",
                response.captured.redistributionErrorMessage
            )
        }

        @Test
        fun `should call assign studies for extraction`() {
            val dto = factory.generateDto()
            val request = factory.updateStatusRequestModel("INCLUDED", setOf("criteria1"))

            preconditionCheckerMocking.makeEverythingWork()
            every { studyReviewRepository.findById(request.systematicStudyId, request.studyReviewId.first()) } returns dto
            every {
                studyReviewRepository.existsBySystematicStudyIdAndSelectionStatusUnclassified(request.systematicStudyId)
            } returns false
            every { reviewModeRepository.findById(request.systematicStudyId) } returns ReviewModeDto(
                systematicStudyId = request.systematicStudyId,
                extraction = SplitDto(reviewers = listOf(factory.researcherId), reviewPerStudy = 1),
            )

            sut.changeStatus(presenter, request)

            verify(exactly = 1) {
                assignStudiesService.assign(
                    any(),
                    AssignStudiesService.RequestModel(
                        request.userId,
                        request.systematicStudyId,
                        StudyReviewStage.EXTRACTION
                    )
                )
            }
        }

        @Test
        fun `should successfully update a Study Review's selection status`() {
            val dto = factory.generateDto()
            val request = factory.updateStatusRequestModel("INCLUDED", setOf("criteria1", "criteria2"))

            preconditionCheckerMocking.makeEverythingWork()

            every { studyReviewRepository.findById(request.systematicStudyId, request.studyReviewId.first()) } returns dto
            every {
                studyReviewRepository.existsBySystematicStudyIdAndSelectionStatusUnclassified(request.systematicStudyId)
            } returns true

            sut.changeStatus(presenter, request)

            verify(exactly = 1) {
                studyReviewRepository.saveOrUpdate(any())
                presenter.prepareSuccessView(any())
            }
        }

        @Test
        fun `should update the reviewer's own copy and apply the majority`() {
            val request = factory.updateStatusRequestModel("INCLUDED", setOf("criteria1"))
                .copy(reviewerId = factory.researcherId)
            val studyId = request.studyReviewId.first()
            val copy = factory.generateReviewerStudyDto(studyId, factory.researcherId)

            preconditionCheckerMocking.makeEverythingWork(collaborators = setOf(factory.researcherId, UUID.randomUUID()))
            every {
                reviewerStudyRepository.findById(request.systematicStudyId, factory.researcherId, studyId, StudyReviewStage.SELECTION)
            } returns copy
            every { reviewerStudyRepository.saveOrUpdate(any()) } just Runs
            every {
                studyReviewRepository.existsBySystematicStudyIdAndSelectionStatusUnclassified(request.systematicStudyId)
            } returns true

            reviewerSut().changeStatus(presenter, request)

            verify(exactly = 1) {
                reviewerStudyRepository.saveOrUpdate(any())
                majorityApplier.apply(request.systematicStudyId, studyId, StudyReviewStage.SELECTION)
                presenter.prepareSuccessView(any())
            }
            verify(exactly = 0) { studyReviewRepository.saveOrUpdate(any()) }
        }

        @Test
        fun `should redistribute studies after the last reviewer selection classification`() {
            val request = factory.updateStatusRequestModel("INCLUDED", setOf("criteria1"))
                .copy(reviewerId = factory.researcherId)
            val studyId = request.studyReviewId.first()
            val copy = factory.generateReviewerStudyDto(studyId, factory.researcherId)


            preconditionCheckerMocking.makeEverythingWork(collaborators = setOf(factory.researcherId, UUID.randomUUID()))
            every {
                reviewerStudyRepository.findById(request.systematicStudyId, factory.researcherId, studyId, StudyReviewStage.SELECTION)
            } returns copy
            every { reviewerStudyRepository.saveOrUpdate(any()) } just Runs
            every {
                studyReviewRepository.existsBySystematicStudyIdAndSelectionStatusUnclassified(request.systematicStudyId)
            } returns false
            every { reviewModeRepository.findById(request.systematicStudyId) } returns ReviewModeDto(
                systematicStudyId = request.systematicStudyId,
                extraction = SplitDto(reviewers = listOf(factory.researcherId), reviewPerStudy = 1),
            )

            reviewerSut().changeStatus(presenter, request)

            verify(exactly = 1) {
                assignStudiesService.assign(
                    any(),
                    AssignStudiesService.RequestModel(
                        request.userId,
                        request.systematicStudyId,
                        StudyReviewStage.EXTRACTION
                    )
                )
            }
        }

        @Test
        fun `should keep updating the original study and not apply the majority when no reviewer is informed`() {
            val dto = factory.generateDto()
            val request = factory.updateStatusRequestModel("INCLUDED", setOf("criteria1"))

            preconditionCheckerMocking.makeEverythingWork()
            every { studyReviewRepository.findById(request.systematicStudyId, request.studyReviewId.first()) } returns dto
            every {
                studyReviewRepository.existsBySystematicStudyIdAndSelectionStatusUnclassified(request.systematicStudyId)
            } returns true

            reviewerSut().changeStatus(presenter, request)

            verify(exactly = 1) { studyReviewRepository.saveOrUpdate(any()) }
            verify(exactly = 0) { majorityApplier.apply(any(), any(), any()) }
        }

        @Test
        fun `reviewer excluding in selection should not change the extraction status of the copy`() {
            val request = factory.updateStatusRequestModel("EXCLUDED", setOf("criteria1"))
                .copy(reviewerId = factory.researcherId)
            val studyId = request.studyReviewId.first()
            val base = factory.generateReviewerStudyDto(studyId, factory.researcherId)
            val copy = base.copy(
                studyReview = base.studyReview.copy(selectionStatus = "UNCLASSIFIED", extractionStatus = "INCLUDED")
            )

            preconditionCheckerMocking.makeEverythingWork(collaborators = setOf(factory.researcherId, UUID.randomUUID()))
            every {
                reviewerStudyRepository.findById(request.systematicStudyId, factory.researcherId, studyId, StudyReviewStage.SELECTION)
            } returns copy
            every { reviewerStudyRepository.saveOrUpdate(any()) } just Runs
            every {
                studyReviewRepository.existsBySystematicStudyIdAndSelectionStatusUnclassified(request.systematicStudyId)
            } returns true

            reviewerSut().changeStatus(presenter, request)

            val saved = slot<ReviewerStudyDto>()
            verify(exactly = 1) { reviewerStudyRepository.saveOrUpdate(capture(saved)) }
            assertEquals("EXCLUDED", saved.captured.studyReview.selectionStatus)
            assertEquals("INCLUDED", saved.captured.studyReview.extractionStatus)
        }

        @Test
        fun `reviewer should declassify in selection even when the extraction was already classified`() {
            val request = factory.updateStatusRequestModel("UNCLASSIFIED", emptySet())
                .copy(reviewerId = factory.researcherId)
            val studyId = request.studyReviewId.first()
            val base = factory.generateReviewerStudyDto(studyId, factory.researcherId)
            val copy = base.copy(
                studyReview = base.studyReview.copy(selectionStatus = "INCLUDED", extractionStatus = "INCLUDED")
            )

            preconditionCheckerMocking.makeEverythingWork(collaborators = setOf(factory.researcherId, UUID.randomUUID()))
            every {
                reviewerStudyRepository.findById(request.systematicStudyId, factory.researcherId, studyId, StudyReviewStage.SELECTION)
            } returns copy
            every { reviewerStudyRepository.saveOrUpdate(any()) } just Runs

            reviewerSut().changeStatus(presenter, request)

            val saved = slot<ReviewerStudyDto>()
            verify(exactly = 1) { reviewerStudyRepository.saveOrUpdate(capture(saved)) }
            assertEquals("UNCLASSIFIED", saved.captured.studyReview.selectionStatus)
            assertEquals("INCLUDED", saved.captured.studyReview.extractionStatus)
            verify(exactly = 0) { presenter.prepareFailView(any()) }
        }
    }

    @Nested
    @Tag("InvalidClasses")
    @DisplayName("When failing to update a study review's selection status")
    inner class WhenFailingToUpdateAStudyReviewSelection {
        @Test
        fun `should not be able to update a non-existent study`() {
            val request = factory.updateStatusRequestModel("INCLUDED", setOf("criteria1", "criteria2"))

            preconditionCheckerMocking.makeEverythingWork()

            every { studyReviewRepository.findById(request.systematicStudyId, request.studyReviewId.first()) } returns null
            sut.changeStatus(presenter, request)

            verify {
                presenter.prepareFailView(any<EntityNotFoundException>())
            }

            @Test
            fun `should not let a reviewer classify another reviewer's copy`() {
                val request = factory.updateStatusRequestModel("INCLUDED", setOf("criteria1"))
                    .copy(reviewerId = UUID.randomUUID())

                preconditionCheckerMocking.makeEverythingWork()

                reviewerSut().changeStatus(presenter, request)

                verify(exactly = 1) { presenter.prepareFailView(any<UnauthorizedUserException>()) }
                verify(exactly = 0) { reviewerStudyRepository.saveOrUpdate(any()) }
                verify(exactly = 0) { majorityApplier.apply(any(), any(), any()) }
            }

            @Test
            fun `should not find a copy that was not assigned to the reviewer`() {
                val request = factory.updateStatusRequestModel("INCLUDED", setOf("criteria1"))
                    .copy(reviewerId = factory.researcherId)

                preconditionCheckerMocking.makeEverythingWork()
                every {
                    reviewerStudyRepository.findById(any(), any(), any(), any())
                } returns null

                reviewerSut().changeStatus(presenter, request)

                verify(exactly = 1) { presenter.prepareFailView(any<EntityNotFoundException>()) }
                verify(exactly = 0) { majorityApplier.apply(any(), any(), any()) }
            }
        }

        @Test
        fun `should not accept duplicated as a new status`() {
            val dto = factory.generateDto()
            val request = factory.updateStatusRequestModel("DUPLICATED", setOf("criteria1", "criteria2"))

            preconditionCheckerMocking.makeEverythingWork()

            every { studyReviewRepository.findById(request.systematicStudyId, request.studyReviewId.first()) } returns dto
            sut.changeStatus(presenter, request)

            verify {
                presenter.prepareFailView(any<IllegalArgumentException>())
            }
        }

        @Test
        fun `should not accept invalid statuses`() {
            val dto = factory.generateDto()
            val request = factory.updateStatusRequestModel("NOTREAL", setOf("criteria1", "criteria2"))

            preconditionCheckerMocking.makeEverythingWork()

            every { studyReviewRepository.findById(request.systematicStudyId, request.studyReviewId.first()) } returns dto

            assertFailsWith<IllegalArgumentException> {
                sut.changeStatus(presenter, request)
            }
        }

        @Test
        fun `should not update when unauthenticated`() {
            val request = factory.updateStatusRequestModel("status!", setOf("criteria1", "criteria2"))

            preconditionCheckerMocking.testForUnauthenticatedUser(presenter, request) { _, _ ->
                sut.changeStatus(presenter, request)
            }

        }

        @Test
        fun `should not update when unauthorized`() {
            val request = factory.updateStatusRequestModel("status!", setOf("criteria1", "criteria2"))

            preconditionCheckerMocking.testForUnauthorizedUser(presenter, request) { _, _ ->
                sut.changeStatus(presenter, request)
            }

        }

        @Test
        fun `should not update when systematic study doesnt exist`() {
            val request = factory.updateStatusRequestModel("status!", setOf("criteria1", "criteria2"))

            preconditionCheckerMocking.testForNonexistentSystematicStudy(presenter, request) { _, _ ->
                sut.changeStatus(presenter, request)
            }

        }
    }

}
