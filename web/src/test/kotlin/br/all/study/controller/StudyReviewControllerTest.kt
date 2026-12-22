package br.all.study.controller

import br.all.domain.model.study.StudyReviewStage
import br.all.infrastructure.question.MongoQuestionRepository
import br.all.infrastructure.collaborator.MongoCollaboratorRepository
import br.all.infrastructure.review.MongoSystematicStudyRepository
import br.all.infrastructure.reviewmode.MongoReviewModeRepository
import br.all.infrastructure.reviewmode.MongoReviewerStudyRepository
import br.all.infrastructure.reviewmode.ReviewModeDocument
import br.all.infrastructure.reviewmode.ReviewerStudyDocument
import br.all.infrastructure.reviewmode.ReviewerStudyDocumentId
import br.all.infrastructure.reviewmode.SplitDocument
import br.all.infrastructure.shared.toNullable
import br.all.infrastructure.study.MongoStudyReviewRepository
import br.all.infrastructure.study.StudyReviewId
import br.all.infrastructure.study.StudyReviewIdGeneratorService
import br.all.security.service.ApplicationUser
import br.all.shared.TestHelperService
import br.all.study.utils.TestDataFactory
import br.all.review.shared.TestDataFactory as SystematicStudyTestDataFactory
import org.hamcrest.Matchers.containsString
import org.hamcrest.Matchers.hasItem
import org.hamcrest.Matchers.hasSize
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultHandlers.print
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.util.UUID

@SpringBootTest
@AutoConfigureMockMvc
@Tag("IntegrationTest")
@Tag("ControllerTest")
class StudyReviewControllerTest @Autowired constructor(
    val repository: MongoStudyReviewRepository,
    val reviewerStudyRepository: MongoReviewerStudyRepository,
    val systematicStudyRepository: MongoSystematicStudyRepository,
    val collaboratorRepository: MongoCollaboratorRepository,
    private val testHelperService: TestHelperService,
    val idService: StudyReviewIdGeneratorService,
    val mockMvc: MockMvc,
    val reviewModeRepository: MongoReviewModeRepository,
) {

    private lateinit var factory: TestDataFactory
    private lateinit var user: ApplicationUser

    private lateinit var systematicStudyId: UUID
    private lateinit var searchSessionId: UUID

    private fun reviewerPatchJson(studyId: Long, status: String, stage: String? = null) = """
        {
            "studyReviewId": [$studyId],
            "status": "$status",
            "criteria": []${if (stage != null) ",\n            \"stage\": \"$stage\"" else ""}
        }
    """.trimIndent()

    private fun insertReviewerStudy(
        studyId: Long,
        stage: StudyReviewStage,
    ) {
        reviewerStudyRepository.insert(
            factory.reviewerStudyDocument(systematicStudyId, studyId, user.id, stage)
        )
    }

    private fun findReviewerStudy(
        studyId: Long,
        stage: StudyReviewStage,
    ) = reviewerStudyRepository.findById(
        ReviewerStudyDocumentId(systematicStudyId, user.id, studyId, stage)
    ).toNullable()

    private fun addRandomCollaboratorToSystematicStudy() {
        val systematicStudy = systematicStudyRepository.findById(systematicStudyId).orElseThrow()
        systematicStudyRepository.save(
            systematicStudy.copy(collaborators = systematicStudy.collaborators + UUID.randomUUID())
        )
    }

    fun postUrl() = "/api/v1/systematic-study/$systematicStudyId/study-review"

    fun findUrl(studyId: String = "") =
        "/api/v1/systematic-study/$systematicStudyId/study-review$studyId"

    fun findBySourceUrl(searchSource: String = "") =
        "/api/v1/systematic-study/$systematicStudyId/search-source/$searchSource"

    fun findBySessionUrl(sessionId: String = "") =
        "/api/v1/systematic-study/$systematicStudyId/find-by-search-session/$sessionId"

    fun findByAuthorUrl(author: String = "") =
        "/api/v1/systematic-study/$systematicStudyId/study-review/author/$author"

    fun findByReviewerUrl(reviewerId: UUID, stage: String? = null) =
        "/api/v1/systematic-study/$systematicStudyId/study-review/reviewer/$reviewerId" +
                (stage?.let { "?stage=$it" } ?: "")

    fun updateStudyUrl(studyReviewId: Long) =
        "/api/v1/systematic-study/$systematicStudyId/study-review/$studyReviewId"

    fun updateStatusStatus(attributeName: String) =
        "/api/v1/systematic-study/$systematicStudyId/study-review/$attributeName"

    fun markAsDuplicatedUrl(studyToUpdateId: Long) =
        "/api/v1/systematic-study/$systematicStudyId/study-review/$studyToUpdateId/duplicated"

    fun reviewerDuplicatedUrl(reviewerId: UUID, referenceStudyId: Long) =
        "/api/v1/systematic-study/$systematicStudyId/study-review/reviewer/$reviewerId/$referenceStudyId/duplicated"

    fun duplicatedJson(duplicatedIds: List<Long>, stage: String) =
        """{ "duplicatedStudyIds": ${duplicatedIds}, "stage": "$stage" }"""

    fun unclassifiedCopy(studyId: Long, reviewerId: UUID, stage: StudyReviewStage): ReviewerStudyDocument {
        val doc = factory.reviewerStudyDocument(systematicStudyId, studyId, reviewerId, stage)
        return doc.copy(studyReview = doc.studyReview.copy(selectionStatus = "UNCLASSIFIED", extractionStatus = "UNCLASSIFIED"))
    }

    fun copyOf(studyId: Long, reviewerId: UUID, stage: StudyReviewStage) =
        reviewerStudyRepository.findById(ReviewerStudyDocumentId(systematicStudyId, reviewerId, studyId, stage)).toNullable()

    fun batchAnswerQuestion(studyReviewId: Long) =
        "/api/v1/systematic-study/$systematicStudyId/study-review/$studyReviewId/batch-answer-question"

    @BeforeEach
    fun setUp() {
        repository.deleteAll()
        reviewerStudyRepository.deleteAll()

        factory = TestDataFactory()
        systematicStudyId = factory.systematicStudyId
        searchSessionId = factory.searchSessionId

        idService.reset(systematicStudyId)

        user = testHelperService.createApplicationUser()

        val systematicStudyFactory = SystematicStudyTestDataFactory()
        systematicStudyRepository.deleteAll()
        systematicStudyRepository.save(
            systematicStudyFactory.createSystematicStudyDocument(id = systematicStudyId, owner = user.id)
        )
        collaboratorRepository.deleteAll()
        collaboratorRepository.save(systematicStudyFactory.createCollaboratorDocument(user, systematicStudyId))
    }

    @AfterEach
    fun teardown() {
        repository.deleteAll()
        reviewerStudyRepository.deleteAll()
        collaboratorRepository.deleteAll()
        testHelperService.deleteApplicationUser(user.id)
        reviewModeRepository.deleteAll()
    }

    @Nested
    @DisplayName("When creating a study review")
    inner class CreateTests {

        @Test
        fun `should create study and return 201`() {
            val json = factory.validPostRequest()

            mockMvc.perform(
                post(postUrl())
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(json)
            )
                .andDo(print())
                .andExpect(status().isCreated)
                .andExpect(jsonPath("$.systematicStudyId").value(systematicStudyId.toString()))
                .andExpect(jsonPath("$.studyReviewId").exists())
                .andExpect(jsonPath("$._links").exists())
        }

        @Test
        fun `should not create study with invalid input and return 400`() {
            val json = factory.invalidPostRequest()

            mockMvc.perform(
                post(postUrl())
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(json)
            ).andExpect(status().isBadRequest)
        }

        @Test
        fun `should not create if user is unauthorized`() {
            testHelperService.testForUnauthorizedUser(
                mockMvc,
                post(postUrl()).content(factory.validPostRequest())
            )
        }

        @Test
        fun `should not create if user is unauthenticated`() {
            testHelperService.testForUnauthenticatedUser(
                mockMvc,
                post(postUrl()),
            )
        }
    }

    @Nested
    @DisplayName("When updating study review")
    inner class UpdateTests {

        @Test
        fun `should update a study and return 200`() {
            val studyId = 20L
            val studyReview = factory.reviewDocument(systematicStudyId, studyId)
            val initialTitle = studyReview.title

            repository.insert(studyReview)

            val json = factory.validPutRequest(systematicStudyId, studyId)

            mockMvc.perform(
                put(updateStudyUrl(studyId))
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(json)
            ).andExpect(status().isOk)

            val updatedReview = repository.findById(StudyReviewId(systematicStudyId, studyId))
            assertTrue(initialTitle != updatedReview.get().title)
        }

        @Test
        fun `should not update upon invalid request and return 400`() {
            val studyId = 10L
            val studyReview = factory.reviewDocument(systematicStudyId, studyId)

            repository.insert(studyReview)

            val json = factory.invalidPutRequest()

            mockMvc.perform(
                put(updateStudyUrl(studyId))
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(json)
            ).andExpect(status().isBadRequest)
        }

        @Test
        fun `should not update if study review does not exist and return 404`() {
            val studyId = 5L
            val json = factory.validPutRequest(systematicStudyId, studyId)

            mockMvc.perform(
                put(updateStudyUrl(studyId))
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(json)
            ).andExpect(status().isNotFound)
        }

        @Test
        fun `should not update if user is unauthorized`() {
            val studyId = 5L

            testHelperService.testForUnauthorizedUser(
                mockMvc,
                put(updateStudyUrl(studyId))
                    .content(factory.validPutRequest(systematicStudyId, studyId))
            )
        }

        @Test
        fun `should not update if user is unauthenticated`() {
            val studyId = 5L

            testHelperService.testForUnauthenticatedUser(
                mockMvc,
                put(updateStudyUrl(studyId)),
            )
        }
    }

    @Nested
    @DisplayName("When finding study review")
    inner class FindTests {

        @Test
        fun `should find the study and return 200`() {
            val studyReview = factory.reviewDocument(systematicStudyId, idService.next(systematicStudyId))
            repository.insert(studyReview)

            mockMvc.perform(
                get(findUrl("/${studyReview.id.studyReviewId}"))
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
            )
                .andExpect(status().isOk)
                .andExpect(jsonPath("$.systematicStudyId").value(studyReview.id.systematicStudyId.toString()))
                .andExpect(jsonPath("$._links").exists())
        }

        @Test
        fun `should return 404 if don't find the study review`() {
            mockMvc.perform(
                get(findUrl("/-1"))
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
            ).andExpect(status().isNotFound)
        }

        @Test
        fun `should not find if user is unauthorized`() {
            val studyReview = factory.reviewDocument(systematicStudyId, idService.next(systematicStudyId))
            repository.insert(studyReview)

            testHelperService.testForUnauthorizedUser(
                mockMvc,
                get(findUrl("/${studyReview.id.studyReviewId}"))
            )
        }

        @Test
        fun `should not find if user is unauthenticated`() {
            val studyReview = factory.reviewDocument(systematicStudyId, idService.next(systematicStudyId))
            repository.insert(studyReview)

            testHelperService.testForUnauthenticatedUser(
                mockMvc,
                get(findUrl("/${studyReview.id.studyReviewId}")),
            )
        }

        @Test
        fun `should find all studies and return 200`() {
            repository.insert(
                factory.reviewDocument(
                    systematicStudyId,
                    idService.next(systematicStudyId),
                    searchSessionId,
                    "study"
                )
            )
            repository.insert(
                factory.reviewDocument(
                    systematicStudyId,
                    idService.next(systematicStudyId),
                    searchSessionId,
                    "study"
                )
            )
            repository.insert(
                factory.reviewDocument(
                    UUID.randomUUID(),
                    idService.next(systematicStudyId),
                    searchSessionId,
                    "study"
                )
            )

            mockMvc.perform(
                get(findUrl())
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
            )
                .andExpect(status().isOk)
                .andExpect(jsonPath("$.systematicStudyId").value(systematicStudyId.toString()))
                .andExpect(jsonPath("$.size").value(2))
        }

        @Test
        fun `should return empty list and return 200 if no study is found`() {
            mockMvc.perform(
                get(findUrl())
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
            )
                .andDo(print())
                .andExpect(status().isOk)
                .andExpect(jsonPath("$.systematicStudyId").value(systematicStudyId.toString()))
                .andExpect(jsonPath("$.size").value(0))
                .andExpect(jsonPath("$.studyReviews").isEmpty())
        }

        @Test
        fun `should find all studies by source and return 200`() {
            repository.insert(
                factory.reviewDocument(
                    systematicStudyId,
                    idService.next(systematicStudyId),
                    searchSessionId,
                    "study",
                    sources = setOf("ACM")
                )
            )
            repository.insert(
                factory.reviewDocument(
                    systematicStudyId,
                    idService.next(systematicStudyId),
                    searchSessionId,
                    "study"
                )
            )
            repository.insert(
                factory.reviewDocument(
                    UUID.randomUUID(),
                    idService.next(systematicStudyId),
                    searchSessionId,
                    "study",
                    sources = setOf("ACM")
                )
            )

            mockMvc.perform(
                get(findBySourceUrl("ACM"))
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
            )
                .andExpect(status().isOk)
                .andExpect(jsonPath("$.systematicStudyId").value(systematicStudyId.toString()))
                .andExpect(jsonPath("$.size").value(1))
        }

        @Test
        fun `should find all studies by session and return 200`() {
            repository.insert(
                factory.reviewDocument(
                    systematicStudyId,
                    idService.next(systematicStudyId),
                    searchSessionId
                )
            )
            repository.insert(
                factory.reviewDocument(
                    systematicStudyId,
                    idService.next(systematicStudyId),
                    UUID.randomUUID()
                )
            )
            repository.insert(
                factory.reviewDocument(
                    UUID.randomUUID(),
                    idService.next(systematicStudyId),
                    UUID.randomUUID()
                )
            )

            mockMvc.perform(
                get(findBySessionUrl(searchSessionId.toString()))
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
            )
                .andExpect(status().isOk)
                .andExpect(jsonPath("$.systematicStudyId").value(systematicStudyId.toString()))
                .andExpect(jsonPath("$.size").value(1))
        }

        @Test
        fun `should find all studies by author and return 200`() {
            repository.insert(
                factory.reviewDocument(
                    systematicStudyId,
                    idService.next(systematicStudyId),
                    searchSessionId
                )
            )
            repository.insert(
                factory.reviewDocument(
                    systematicStudyId,
                    idService.next(systematicStudyId),
                    UUID.randomUUID(),
                    authors = "Test"
                )
            )
            repository.insert(
                factory.reviewDocument(
                    UUID.randomUUID(),
                    idService.next(systematicStudyId),
                    UUID.randomUUID()
                )
            )

            mockMvc.perform(
                get(findByAuthorUrl("Marie Curie"))
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
            )
                .andExpect(status().isOk)
                .andExpect(jsonPath("$.systematicStudyId").value(systematicStudyId.toString()))
                .andExpect(jsonPath("$.size").value(1))
        }

        @Test
        fun `should find only the studies assigned to the reviewer in the stage and return 200`() {
            val reviewerId = UUID.randomUUID()
            val otherReviewerId = UUID.randomUUID()

            reviewerStudyRepository.insert(
                factory.reviewerStudyDocument(systematicStudyId, 1L, reviewerId)
            )
            reviewerStudyRepository.insert(
                factory.reviewerStudyDocument(systematicStudyId, 2L, reviewerId)
            )
            reviewerStudyRepository.insert(
                factory.reviewerStudyDocument(
                    systematicStudyId,
                    3L,
                    reviewerId,
                    StudyReviewStage.EXTRACTION
                )
            )
            reviewerStudyRepository.insert(
                factory.reviewerStudyDocument(systematicStudyId, 1L, otherReviewerId)
            )

            mockMvc.perform(
                get(findByReviewerUrl(reviewerId, "SELECTION"))
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
            )
                .andExpect(status().isOk)
                .andExpect(jsonPath("$.systematicStudyId").value(systematicStudyId.toString()))
                .andExpect(jsonPath("$.reviewerId").value(reviewerId.toString()))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(2))
        }

        @Test
        fun `should find the studies of all stages when no stage is informed`() {
            val reviewerId = user.id
            reviewerStudyRepository.insert(
                factory.reviewerStudyDocument(systematicStudyId, 1L, reviewerId)
            )
            reviewerStudyRepository.insert(
                factory.reviewerStudyDocument(
                    systematicStudyId,
                    1L,
                    reviewerId,
                    StudyReviewStage.EXTRACTION
                )
            )

            mockMvc.perform(
                get(findByReviewerUrl(reviewerId))
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
            )
                .andExpect(status().isOk)
                .andExpect(jsonPath("$.size").value(2))
        }

        @Test
        fun `should return 200 with no studies when reviewer has none assigned`() {
            mockMvc.perform(
                get(findByReviewerUrl(UUID.randomUUID(), "SELECTION"))
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
            )
                .andExpect(status().isOk)
                .andExpect(jsonPath("$.size").value(0))
        }

        @Test
        fun `reviewer should find his own copy of a study and return 200`() {
            val studyId = idService.next(systematicStudyId)
            repository.insert(factory.reviewDocument(systematicStudyId, studyId))
            reviewerStudyRepository.insert(
                factory.reviewerStudyDocument(systematicStudyId, studyId, user.id, StudyReviewStage.SELECTION)
            )

            mockMvc.perform(
                get("/api/v1/systematic-study/$systematicStudyId/study-review/reviewer/${user.id}/$studyId?stage=SELECTION")
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
            )
                .andExpect(status().isOk)
                .andExpect(jsonPath("$.studyReviewId").value(studyId))
        }

        @Test
        fun `should return 404 when the study was not assigned to the reviewer in the stage`() {
            val studyId = idService.next(systematicStudyId)
            repository.insert(factory.reviewDocument(systematicStudyId, studyId))
            reviewerStudyRepository.insert(
                factory.reviewerStudyDocument(systematicStudyId, studyId, user.id, StudyReviewStage.SELECTION)
            )

            mockMvc.perform(
                get("/api/v1/systematic-study/$systematicStudyId/study-review/reviewer/${user.id}/$studyId?stage=EXTRACTION")
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
            ).andExpect(status().isNotFound)
        }

        @Test
        fun `should not find another reviewer's copy and return 403`() {
            mockMvc.perform(
                get("/api/v1/systematic-study/$systematicStudyId/study-review/reviewer/${UUID.randomUUID()}/1?stage=SELECTION")
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
            ).andExpect(status().isForbidden)
        }

        @Test
        fun `should search only the logged reviewer's copies and return 200`() {
            val studyA = idService.next(systematicStudyId)
            val studyB = idService.next(systematicStudyId)
            reviewerStudyRepository.insert(
                factory.reviewerStudyDocument(systematicStudyId, studyA, user.id, StudyReviewStage.SELECTION)
            )
            reviewerStudyRepository.insert(
                factory.reviewerStudyDocument(systematicStudyId, studyB, UUID.randomUUID(), StudyReviewStage.SELECTION)
            )

            mockMvc.perform(
                get("/api/v1/systematic-study/$systematicStudyId/study-review/reviewer/${user.id}/search?stage=SELECTION")
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
            )
                .andExpect(status().isOk)
                .andExpect(jsonPath("$.studyReviews.length()").value(1))
                .andExpect(jsonPath("$.totalElements").value(1))
        }

        @Test
        fun `should not search another reviewer's copies and return 403`() {
            mockMvc.perform(
                get("/api/v1/systematic-study/$systematicStudyId/study-review/reviewer/${UUID.randomUUID()}/search")
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
            ).andExpect(status().isForbidden)
        }
    }

    @Nested
    @DisplayName("When updating study review status")
    inner class UpdateStatusTests {

        @Test
        fun `should update the study selection status and return 200`() {
            val studyId = idService.next(systematicStudyId)
            val statusToBeUpdated = "INCLUDED"

            repository.insert(factory.reviewDocument(systematicStudyId, studyId))
            insertReviewerStudy(studyId, StudyReviewStage.SELECTION)

            addRandomCollaboratorToSystematicStudy()

            mockMvc.perform(
                patch(updateStatusStatus("selection-status"))
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(reviewerPatchJson(studyId, statusToBeUpdated))
            ).andExpect(status().isOk)

            val updatedReview = findReviewerStudy(studyId, StudyReviewStage.SELECTION)
            assertEquals(statusToBeUpdated, updatedReview?.studyReview?.selectionStatus)
        }

        @Test
        fun `should not update the study selection if the status is invalid and return 400`() {
            val studyId = idService.next(systematicStudyId)
            val original = factory.reviewDocument(systematicStudyId, studyId)
            val reviewerCopy = factory.reviewerStudyDocument(
                systematicStudyId,
                studyId,
                user.id,
                StudyReviewStage.SELECTION
            )

            repository.insert(original)
            reviewerStudyRepository.insert(reviewerCopy)

            mockMvc.perform(
                patch(updateStatusStatus("selection-status"))
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(reviewerPatchJson(studyId, "KILLED"))
            ).andExpect(status().isBadRequest)

            val updatedCopy = findReviewerStudy(studyId, StudyReviewStage.SELECTION)
            assertEquals(reviewerCopy.studyReview, updatedCopy?.studyReview)
            assertEquals(
                original,
                repository.findById(StudyReviewId(systematicStudyId, studyId)).toNullable()
            )
        }

        @Test
        fun `should update the study extraction status and return 200`() {
            val studyId = idService.next(systematicStudyId)
            val statusToBeUpdated = "EXCLUDED"

            repository.insert(factory.reviewDocument(systematicStudyId, studyId))
            insertReviewerStudy(studyId, StudyReviewStage.EXTRACTION)

            addRandomCollaboratorToSystematicStudy()

            mockMvc.perform(
                patch(updateStatusStatus("extraction-status"))
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(reviewerPatchJson(studyId, statusToBeUpdated))
            ).andExpect(status().isOk)

            val updatedReview = findReviewerStudy(studyId, StudyReviewStage.EXTRACTION)
            assertEquals(statusToBeUpdated, updatedReview?.studyReview?.extractionStatus)
        }

        @Test
        fun `should not update the study extraction if the status is invalid and return 400`() {
            val studyId = idService.next(systematicStudyId)
            val original = factory.reviewDocument(systematicStudyId, studyId)
            val reviewerCopy = factory.reviewerStudyDocument(
                systematicStudyId,
                studyId,
                user.id,
                StudyReviewStage.EXTRACTION
            )

            repository.insert(original)
            reviewerStudyRepository.insert(reviewerCopy)

            mockMvc.perform(
                patch(updateStatusStatus("extraction-status"))
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(reviewerPatchJson(studyId, "DISPATCHED"))
            ).andExpect(status().isBadRequest)

            val updatedCopy = findReviewerStudy(studyId, StudyReviewStage.EXTRACTION)
            assertEquals(reviewerCopy.studyReview, updatedCopy?.studyReview)
            assertEquals(
                original,
                repository.findById(StudyReviewId(systematicStudyId, studyId)).toNullable()
            )
        }

        @Test
        fun `should update the study reading priority and return 200`() {
            val studyId = idService.next(systematicStudyId)
            val statusToBeUpdated = "HIGH"

            repository.insert(factory.reviewDocument(systematicStudyId, studyId))
            insertReviewerStudy(studyId, StudyReviewStage.SELECTION)

            addRandomCollaboratorToSystematicStudy()

            mockMvc.perform(
                patch(updateStatusStatus("reading-priority"))
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(reviewerPatchJson(studyId, statusToBeUpdated, "SELECTION"))
            ).andExpect(status().isOk)

            val updatedReview = findReviewerStudy(studyId, StudyReviewStage.SELECTION)
            assertEquals(statusToBeUpdated, updatedReview?.studyReview?.readingPriority)
        }

        @Test
        fun `should not update the study reading priority if the status is invalid and return 400`() {
            val studyId = idService.next(systematicStudyId)
            val original = factory.reviewDocument(systematicStudyId, studyId)
            val reviewerCopy = factory.reviewerStudyDocument(
                systematicStudyId,
                studyId,
                user.id,
                StudyReviewStage.SELECTION
            )

            repository.insert(original)
            reviewerStudyRepository.insert(reviewerCopy)

            mockMvc.perform(
                patch(updateStatusStatus("reading-priority"))
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(reviewerPatchJson(studyId, "NONE", "SELECTION"))
            ).andExpect(status().isBadRequest)

            val updatedCopy = findReviewerStudy(studyId, StudyReviewStage.SELECTION)
            assertEquals(reviewerCopy.studyReview, updatedCopy?.studyReview)
            assertEquals(
                original,
                repository.findById(StudyReviewId(systematicStudyId, studyId)).toNullable()
            )
        }

        @Test
        fun `should not update if user is unauthorized`() {
            val studyId = idService.next(systematicStudyId)

            testHelperService.testForUnauthorizedUser(
                mockMvc,
                patch(updateStatusStatus("reading-priority"))
                    .content(reviewerPatchJson(studyId, "HIGH", "SELECTION"))
            )
        }

        @Test
        fun `should not update if user is unauthenticated`() {
            testHelperService.testForUnauthenticatedUser(
                mockMvc,
                patch(updateStatusStatus("reading-priority")),
            )
        }
    }

    @Nested
    @DisplayName("When batch answering questions in a review")
    inner class BatchAnswerQuestionTests @Autowired constructor(
        val questionRepository: MongoQuestionRepository
    ) {

        @Test
        fun `should handle partial success correctly by saving answers to their respective contexts`() {
            val studyId = idService.next(systematicStudyId)

            val studyReview = factory.reviewDocument(systematicStudyId, studyId).copy(
                qualityAnswers = mutableMapOf(),
                formAnswers = mutableMapOf()
            )
            repository.insert(studyReview)

            val reviewerCopy = factory.reviewerStudyDocument(
                systematicStudyId,
                studyId,
                user.id,
                StudyReviewStage.EXTRACTION
            ).let {
                it.copy(
                    studyReview = it.studyReview.copy(
                        qualityAnswers = mutableMapOf(),
                        formAnswers = mutableMapOf()
                    )
                )
            }
            reviewerStudyRepository.insert(reviewerCopy)

            addRandomCollaboratorToSystematicStudy()

            val validRobQId = UUID.randomUUID()
            val validExtractionQId = UUID.randomUUID()
            val invalidRobQId = UUID.randomUUID()

            val question1 = factory.generateRobQuestionTextualDto(validRobQId, systematicStudyId)
            val question2 = factory.generateExtractionQuestionTextualDto(validExtractionQId, systematicStudyId)
            val question3 = factory.generateRobQuestionNumberScaleDto(invalidRobQId, systematicStudyId)

            questionRepository.insert(question1)
            questionRepository.insert(question2)
            questionRepository.insert(question3)

            val jsonPayload = """
                {
                    "answers": [
                        {
                            "questionId": "$validRobQId",
                            "type": "TEXTUAL",
                            "answer": "Valid ROB answer"
                        },
                        {
                            "questionId": "$validExtractionQId",
                            "type": "TEXTUAL",
                            "answer": "Valid Extraction answer"
                        },
                        {
                            "questionId": "$invalidRobQId",
                            "type": "NUMBERED_SCALE",
                            "answer": "This answer is invalid for a number scale"
                        }
                    ]
                }
            """.trimIndent()

            mockMvc.perform(
                patch(batchAnswerQuestion(studyId))
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(jsonPayload)
            )
                .andExpect(status().isOk)
                .andExpect(jsonPath("$.totalAnswered").value(2))
                .andExpect(jsonPath("$.succeededAnswers", hasSize<Any>(2)))
                .andExpect(jsonPath("$.succeededAnswers", hasItem(validRobQId.toString())))
                .andExpect(jsonPath("$.succeededAnswers", hasItem(validExtractionQId.toString())))
                .andExpect(jsonPath("$.failedAnswers", hasSize<Any>(1)))
                .andExpect(jsonPath("$.failedAnswers[0].questionId").value(invalidRobQId.toString()))
                .andExpect(
                    jsonPath(
                        "$.failedAnswers[0].reason",
                        containsString("not compatible with question type 'NUMBERED_SCALE'")
                    )
                )

            val updatedReview = findReviewerStudy(studyId, StudyReviewStage.EXTRACTION)?.studyReview

            assertEquals(1, updatedReview?.qualityAnswers?.size)
            assertEquals("Valid ROB answer", updatedReview?.qualityAnswers?.get(validRobQId))

            assertEquals(1, updatedReview?.formAnswers?.size)
            assertEquals("Valid Extraction answer", updatedReview?.formAnswers?.get(validExtractionQId))

            assertNull(updatedReview?.qualityAnswers?.get(invalidRobQId))
            assertNull(updatedReview?.formAnswers?.get(invalidRobQId))

            val unchangedOriginal = repository.findById(
                StudyReviewId(systematicStudyId, studyId)
            ).toNullable()

            assertEquals(studyReview, unchangedOriginal)
        }

        @Test
        fun `should not update if user is unauthenticated`() {
            testHelperService.testForUnauthenticatedUser(
                mockMvc,
                patch(batchAnswerQuestion(1L))
            )
        }

        @Test
        fun `should not update if user is unauthorized`() {
            val jsonPayload = """{ "answers": [] }"""

            testHelperService.testForUnauthorizedUser(
                mockMvc,
                patch(batchAnswerQuestion(1L)).content(jsonPayload)
            )
        }
    }

    @Nested
    @DisplayName("When marking a study review as duplicated")
    inner class MarkingAsDuplicatedTests {

        @Test
        fun `should mark as duplicated and return 200`() {
            val studyToUpdateId = idService.next(systematicStudyId)
            val studyToDuplicateId = idService.next(systematicStudyId)

            repository.insert(factory.reviewDocument(systematicStudyId, studyToUpdateId))
            repository.insert(factory.reviewDocument(systematicStudyId, studyToDuplicateId))

            val duplicateIds = listOf(studyToDuplicateId)

            mockMvc.perform(
                patch(markAsDuplicatedUrl(studyToUpdateId))
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(factory.validMarkAsDuplicateRequest(duplicateIds))
            )
                .andDo(print())
                .andExpect(status().isOk)

            val duplicateStudy = repository.findById(
                StudyReviewId(systematicStudyId, studyToDuplicateId)
            ).toNullable()

            assertEquals("DUPLICATED", duplicateStudy?.selectionStatus)
        }

        @Test
        fun `standard request should mark the reviewer's copies in a collaborative review`() {
            val referenceId = idService.next(systematicStudyId)
            val duplicateId = idService.next(systematicStudyId)
            val originalReference = factory.reviewDocument(systematicStudyId, referenceId)
            val originalDuplicate = factory.reviewDocument(systematicStudyId, duplicateId)
            repository.insert(originalReference)
            repository.insert(originalDuplicate)

            val collaborator = testHelperService.createApplicationUser()
            val systematicStudy = systematicStudyRepository.findById(systematicStudyId).orElseThrow()
            systematicStudyRepository.save(
                systematicStudy.copy(collaborators = systematicStudy.collaborators + collaborator.id)
            )
            collaboratorRepository.save(
                SystematicStudyTestDataFactory().createCollaboratorDocument(collaborator, systematicStudyId)
            )

            listOf(StudyReviewStage.SELECTION, StudyReviewStage.EXTRACTION).forEach { stage ->
                reviewerStudyRepository.insert(unclassifiedCopy(referenceId, user.id, stage))
                reviewerStudyRepository.insert(unclassifiedCopy(duplicateId, user.id, stage))

                mockMvc.perform(
                    patch(markAsDuplicatedUrl(referenceId))
                        .with(SecurityMockMvcRequestPostProcessors.user(user))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(duplicatedJson(listOf(duplicateId), stage.name))
                ).andExpect(status().isOk)
            }

            assertEquals("DUPLICATED", copyOf(duplicateId, user.id, StudyReviewStage.SELECTION)?.studyReview?.selectionStatus)
            assertEquals("DUPLICATED", copyOf(duplicateId, user.id, StudyReviewStage.EXTRACTION)?.studyReview?.extractionStatus)
            assertEquals(originalReference, repository.findById(StudyReviewId(systematicStudyId, referenceId)).toNullable())
            assertEquals(originalDuplicate, repository.findById(StudyReviewId(systematicStudyId, duplicateId)).toNullable())
        }

        @Test
        fun `agreement scope should mark the main studies in a collaborative review`() {
            val referenceId = idService.next(systematicStudyId)
            val duplicateId = idService.next(systematicStudyId)
            repository.insert(factory.reviewDocument(systematicStudyId, referenceId))
            repository.insert(factory.reviewDocument(systematicStudyId, duplicateId))
            reviewerStudyRepository.insert(unclassifiedCopy(referenceId, user.id, StudyReviewStage.SELECTION))
            reviewerStudyRepository.insert(unclassifiedCopy(duplicateId, user.id, StudyReviewStage.SELECTION))

            val collaborator = testHelperService.createApplicationUser()
            val systematicStudy = systematicStudyRepository.findById(systematicStudyId).orElseThrow()
            systematicStudyRepository.save(
                systematicStudy.copy(collaborators = systematicStudy.collaborators + collaborator.id)
            )
            collaboratorRepository.save(
                SystematicStudyTestDataFactory().createCollaboratorDocument(collaborator, systematicStudyId)
            )

            mockMvc.perform(
                patch(markAsDuplicatedUrl(referenceId))
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """{"duplicatedStudyIds":[$duplicateId],"stage":"SELECTION","scope":"AGREEMENT"}"""
                    )
            ).andExpect(status().isOk)

            assertEquals(
                "DUPLICATED",
                repository.findById(StudyReviewId(systematicStudyId, duplicateId)).toNullable()?.selectionStatus,
            )
            assertEquals(
                "UNCLASSIFIED",
                copyOf(duplicateId, user.id, StudyReviewStage.SELECTION)?.studyReview?.selectionStatus,
            )
        }

        @Test
        fun `should return 404 if study to be marked as duplicated (source) is not found`() {
            val studyToUpdateId = idService.next(systematicStudyId)
            val studyToDuplicateId = idService.next(systematicStudyId)

            repository.insert(factory.reviewDocument(systematicStudyId, studyToUpdateId))

            mockMvc.perform(
                patch(markAsDuplicatedUrl(studyToUpdateId))
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(factory.validMarkAsDuplicateRequest(listOf(studyToDuplicateId)))
            ).andExpect(status().isNotFound)
        }

        @Test
        fun `should return 404 if study to update (destination) is not found`() {
            val studyToUpdateId = idService.next(systematicStudyId)
            val studyToDuplicateId = idService.next(systematicStudyId)

            repository.insert(factory.reviewDocument(systematicStudyId, studyToDuplicateId))

            mockMvc.perform(
                patch(markAsDuplicatedUrl(studyToUpdateId))
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(factory.validMarkAsDuplicateRequest(listOf(studyToDuplicateId)))
            ).andExpect(status().isNotFound)
        }

        @Test
        fun `should not update if user is unauthorized`() {
            val studyToUpdateId = idService.next(systematicStudyId)
            val studyToDuplicateId = idService.next(systematicStudyId)

            testHelperService.testForUnauthorizedUser(
                mockMvc,
                patch(markAsDuplicatedUrl(studyToUpdateId))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(factory.validMarkAsDuplicateRequest(listOf(studyToDuplicateId)))
            )
        }

        @Test
        fun `should not update if user is unauthenticated`() {
            val studyToUpdateId = idService.next(systematicStudyId)
            val studyToDuplicateId = idService.next(systematicStudyId)

            testHelperService.testForUnauthenticatedUser(
                mockMvc,
                patch(markAsDuplicatedUrl(studyToUpdateId))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(factory.validMarkAsDuplicateRequest(listOf(studyToDuplicateId)))
            )
        }

        @Test
        fun `reviewer should mark his own copy as duplicated in selection and return 200`() {
            val referenceId = idService.next(systematicStudyId)
            val duplicateId = idService.next(systematicStudyId)
            val originalDuplicate = factory.reviewDocument(systematicStudyId, duplicateId)
            repository.insert(factory.reviewDocument(systematicStudyId, referenceId))
            repository.insert(originalDuplicate)
            reviewerStudyRepository.insert(unclassifiedCopy(referenceId, user.id, StudyReviewStage.SELECTION))
            reviewerStudyRepository.insert(unclassifiedCopy(duplicateId, user.id, StudyReviewStage.SELECTION))

            mockMvc.perform(
                patch(reviewerDuplicatedUrl(user.id, referenceId))
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(duplicatedJson(listOf(duplicateId), "SELECTION"))
            )
                .andExpect(status().isOk)
                .andExpect(jsonPath("$.systematicStudyId").value(systematicStudyId.toString()))

            val duplicateCopy = copyOf(duplicateId, user.id, StudyReviewStage.SELECTION)
            assertEquals("DUPLICATED", duplicateCopy?.studyReview?.selectionStatus)
            assertEquals("UNCLASSIFIED", duplicateCopy?.studyReview?.extractionStatus)
            assertEquals("UNCLASSIFIED", copyOf(referenceId, user.id, StudyReviewStage.SELECTION)?.studyReview?.selectionStatus)
            assertEquals(originalDuplicate, repository.findById(StudyReviewId(systematicStudyId, duplicateId)).toNullable())
        }

        @Test
        fun `reviewer should mark his own copy as duplicated in extraction and return 200`() {
            val referenceId = idService.next(systematicStudyId)
            val duplicateId = idService.next(systematicStudyId)
            repository.insert(factory.reviewDocument(systematicStudyId, referenceId))
            repository.insert(factory.reviewDocument(systematicStudyId, duplicateId))
            reviewerStudyRepository.insert(unclassifiedCopy(referenceId, user.id, StudyReviewStage.EXTRACTION))
            reviewerStudyRepository.insert(unclassifiedCopy(duplicateId, user.id, StudyReviewStage.EXTRACTION))

            mockMvc.perform(
                patch(reviewerDuplicatedUrl(user.id, referenceId))
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(duplicatedJson(listOf(duplicateId), "EXTRACTION"))
            ).andExpect(status().isOk)

            val duplicateCopy = copyOf(duplicateId, user.id, StudyReviewStage.EXTRACTION)
            assertEquals("DUPLICATED", duplicateCopy?.studyReview?.extractionStatus)
            assertEquals("UNCLASSIFIED", duplicateCopy?.studyReview?.selectionStatus)
        }

        @Test
        fun `should not let a user mark another reviewer's copies and return 403`() {
            mockMvc.perform(
                patch(reviewerDuplicatedUrl(UUID.randomUUID(), 1L))
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(duplicatedJson(listOf(2L), "SELECTION"))
            ).andExpect(status().isForbidden)
        }

        @Test
        fun `should return 404 when a copy was not assigned to the reviewer in the stage`() {
            val referenceId = idService.next(systematicStudyId)
            val duplicateId = idService.next(systematicStudyId)
            reviewerStudyRepository.insert(unclassifiedCopy(referenceId, user.id, StudyReviewStage.SELECTION))
            // a duplicada só tem cópia na Extração
            reviewerStudyRepository.insert(unclassifiedCopy(duplicateId, user.id, StudyReviewStage.EXTRACTION))

            mockMvc.perform(
                patch(reviewerDuplicatedUrl(user.id, referenceId))
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(duplicatedJson(listOf(duplicateId), "SELECTION"))
            ).andExpect(status().isNotFound)
        }

        @Test
        fun `should not mark a study as duplicate of itself and return 400`() {
            val studyId = idService.next(systematicStudyId)
            reviewerStudyRepository.insert(unclassifiedCopy(studyId, user.id, StudyReviewStage.SELECTION))

            mockMvc.perform(
                patch(reviewerDuplicatedUrl(user.id, studyId))
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(duplicatedJson(listOf(studyId), "SELECTION"))
            ).andExpect(status().isBadRequest)
        }

        @Test
        fun `should not mark as duplicated if user is unauthenticated`() {
            testHelperService.testForUnauthenticatedUser(
                mockMvc,
                patch(reviewerDuplicatedUrl(UUID.randomUUID(), 1L)).content(duplicatedJson(listOf(2L), "SELECTION"))
            )
        }

        @Test
        fun `should not mark as duplicated if user is unauthorized`() {
            testHelperService.testForUnauthorizedUser(
                mockMvc,
                patch(reviewerDuplicatedUrl(UUID.randomUUID(), 1L)).content(duplicatedJson(listOf(2L), "SELECTION"))
            )
        }
    }

    @Nested
    @DisplayName("When classifying a study review")
    inner class ClassifyTests {

        @Test
        fun `reviewer should classify only his own copy and return 200`() {
            val studyId = idService.next(systematicStudyId)
            val original = factory.reviewDocument(systematicStudyId, studyId)

            repository.insert(original)
            insertReviewerStudy(studyId, StudyReviewStage.SELECTION)

            addRandomCollaboratorToSystematicStudy()

            mockMvc.perform(
                patch(updateStatusStatus("selection-status"))
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(reviewerPatchJson(studyId, "INCLUDED"))
            ).andExpect(status().isOk)

            val copy = findReviewerStudy(studyId, StudyReviewStage.SELECTION)
            assertEquals("INCLUDED", copy?.studyReview?.selectionStatus)

            val untouched = repository.findById(
                StudyReviewId(systematicStudyId, studyId)
            ).toNullable()

            assertEquals(original, untouched)
        }

        @Test
        fun `should apply the majority to the original study when the option is enabled and return 200`() {
            val studyId = idService.next(systematicStudyId)
            val reviewer2 = UUID.randomUUID()
            val reviewer3 = UUID.randomUUID()

            reviewModeRepository.save(
                ReviewModeDocument(
                    systematicStudyId,
                    selection = SplitDocument(
                        listOf(user.id, reviewer2, reviewer3),
                        3,
                        acceptMajority = true
                    ),
                )
            )

            repository.insert(factory.reviewDocument(systematicStudyId, studyId))

            reviewerStudyRepository.insert(
                factory.reviewerStudyDocument(
                    systematicStudyId,
                    studyId,
                    user.id,
                    StudyReviewStage.SELECTION
                )
            )

            factory.reviewerStudyDocument(
                systematicStudyId,
                studyId,
                reviewer2,
                StudyReviewStage.SELECTION
            ).let {
                reviewerStudyRepository.insert(
                    it.copy(
                        studyReview = it.studyReview.copy(selectionStatus = "INCLUDED")
                    )
                )
            }

            reviewerStudyRepository.insert(
                factory.reviewerStudyDocument(
                    systematicStudyId,
                    studyId,
                    reviewer3,
                    StudyReviewStage.SELECTION
                )
            )

            mockMvc.perform(
                patch(updateStatusStatus("selection-status"))
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(reviewerPatchJson(studyId, "INCLUDED"))
            ).andExpect(status().isOk)

            val original = repository.findById(
                StudyReviewId(systematicStudyId, studyId)
            ).toNullable()

            assertEquals("INCLUDED", original?.selectionStatus)
        }

        @Test
        fun `should return 404 when the study was not assigned to the reviewer`() {
            val studyId = idService.next(systematicStudyId)

            repository.insert(factory.reviewDocument(systematicStudyId, studyId))

            addRandomCollaboratorToSystematicStudy()

            mockMvc.perform(
                patch(updateStatusStatus("selection-status"))
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(reviewerPatchJson(studyId, "INCLUDED"))
            ).andExpect(status().isNotFound)
        }

        @Test
        fun `reviewer should include in extraction a copy whose selection status is excluded and return 200`() {
            val studyId = idService.next(systematicStudyId)
            repository.insert(factory.reviewDocument(systematicStudyId, studyId))
            val doc = factory.reviewerStudyDocument(systematicStudyId, studyId, user.id, StudyReviewStage.EXTRACTION)
            reviewerStudyRepository.insert(
                doc.copy(studyReview = doc.studyReview.copy(selectionStatus = "EXCLUDED", extractionStatus = "UNCLASSIFIED"))
            )

            addRandomCollaboratorToSystematicStudy()

            mockMvc.perform(
                patch("/api/v1/systematic-study/$systematicStudyId/study-review/extraction-status")
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{ "studyReviewId": [$studyId], "status": "INCLUDED", "criteria": [] }""")
            ).andExpect(status().isOk)

            val copy = reviewerStudyRepository.findById(
                ReviewerStudyDocumentId(systematicStudyId, user.id, studyId, StudyReviewStage.EXTRACTION)
            ).toNullable()
            assertEquals("EXCLUDED", copy?.studyReview?.selectionStatus)
            assertEquals("INCLUDED", copy?.studyReview?.extractionStatus)
        }

        @Test
        fun `reviewer excluding in selection should keep the extraction status of the copy and return 200`() {
            val studyId = idService.next(systematicStudyId)
            repository.insert(factory.reviewDocument(systematicStudyId, studyId))
            val doc = factory.reviewerStudyDocument(systematicStudyId, studyId, user.id, StudyReviewStage.SELECTION)
            reviewerStudyRepository.insert(
                doc.copy(studyReview = doc.studyReview.copy(selectionStatus = "UNCLASSIFIED", extractionStatus = "INCLUDED"))
            )

            addRandomCollaboratorToSystematicStudy()

            mockMvc.perform(
                patch("/api/v1/systematic-study/$systematicStudyId/study-review/selection-status")
                    .with(SecurityMockMvcRequestPostProcessors.user(user))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{ "studyReviewId": [$studyId], "status": "EXCLUDED", "criteria": [] }""")
            ).andExpect(status().isOk)

            val copy = reviewerStudyRepository.findById(
                ReviewerStudyDocumentId(systematicStudyId, user.id, studyId, StudyReviewStage.SELECTION)
            ).toNullable()
            assertEquals("EXCLUDED", copy?.studyReview?.selectionStatus)
            assertEquals("INCLUDED", copy?.studyReview?.extractionStatus)
        }
    }
}