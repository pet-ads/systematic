package br.all.domain.model.reviewmode

import br.all.domain.model.protocol.Criterion
import br.all.domain.model.review.SystematicStudyId
import br.all.domain.model.search.SearchSessionID
import br.all.domain.model.study.ExtractionStatus
import br.all.domain.model.study.SelectionStatus
import br.all.domain.model.study.StudyReview
import br.all.domain.model.study.StudyReviewId
import br.all.domain.model.study.StudyReviewStage
import br.all.domain.model.study.StudyType
import br.all.domain.shared.user.ResearcherId
import org.junit.jupiter.api.Tag
import java.util.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

@Tag("UnitTest")
class ReviewerStudyTest {

    private val systematicStudyId = UUID.randomUUID()
    private val reviewerId = UUID.randomUUID()

    private fun studyReview(
        studyId: Long = 1L,
        selectionStatus: SelectionStatus = SelectionStatus.UNCLASSIFIED,
        extractionStatus: ExtractionStatus = ExtractionStatus.UNCLASSIFIED,
        searchSources: MutableSet<String> = mutableSetOf("Scopus"),
    ) = StudyReview(
        StudyReviewId(studyId),
        SystematicStudyId(systematicStudyId),
        SearchSessionID(UUID.randomUUID()),
        StudyType.INBOOK,
        "Title",
        2020,
        "Author",
        "Venue",
        "Abstract",
        searchSources = searchSources,
        selectionStatus = selectionStatus,
        extractionStatus = extractionStatus,
    )

    private fun reviewerStudy(
        stage: StudyReviewStage,
        studyId: Long = 1L,
        reviewer: UUID = reviewerId,
        selectionStatus: SelectionStatus = SelectionStatus.UNCLASSIFIED,
        extractionStatus: ExtractionStatus = ExtractionStatus.UNCLASSIFIED,
        searchSources: MutableSet<String> = mutableSetOf("Scopus"),
    ) = ReviewerStudy(
        studyId,
        SystematicStudyId(systematicStudyId),
        ResearcherId(reviewer),
        stage,
        studyReview(studyId, selectionStatus, extractionStatus, searchSources),
    )

    @Test
    fun `excluding in selection should not change the extraction status`() {
        val study = reviewerStudy(StudyReviewStage.SELECTION)

        study.exclude()

        assertEquals(SelectionStatus.EXCLUDED, study.studyReview.selectionStatus)
        assertEquals(ExtractionStatus.UNCLASSIFIED, study.studyReview.extractionStatus)
    }

    @Test
    fun `excluding in selection should keep an extraction status that was already included`() {
        val study = reviewerStudy(StudyReviewStage.SELECTION, extractionStatus = ExtractionStatus.INCLUDED)

        study.exclude()

        assertEquals(SelectionStatus.EXCLUDED, study.studyReview.selectionStatus)
        assertEquals(ExtractionStatus.INCLUDED, study.studyReview.extractionStatus)
    }

    @Test
    fun `including in selection should change only the selection status`() {
        val study = reviewerStudy(StudyReviewStage.SELECTION)

        study.include()

        assertEquals(SelectionStatus.INCLUDED, study.studyReview.selectionStatus)
        assertEquals(ExtractionStatus.UNCLASSIFIED, study.studyReview.extractionStatus)
    }

    @Test
    fun `declassifying in selection should not fail nor reset a classified extraction`() {
        val study = reviewerStudy(
            StudyReviewStage.SELECTION,
            selectionStatus = SelectionStatus.INCLUDED,
            extractionStatus = ExtractionStatus.INCLUDED,
        )
        study.addCriterion(Criterion.toInclude("extraction only"))

        study.declassify()

        assertEquals(SelectionStatus.UNCLASSIFIED, study.studyReview.selectionStatus)
        assertEquals(ExtractionStatus.INCLUDED, study.studyReview.extractionStatus)
    }

    @Test
    fun `including in extraction a study excluded in selection should be allowed`() {
        val study = reviewerStudy(StudyReviewStage.EXTRACTION, selectionStatus = SelectionStatus.EXCLUDED)

        study.include()

        assertEquals(SelectionStatus.EXCLUDED, study.studyReview.selectionStatus)
        assertEquals(ExtractionStatus.INCLUDED, study.studyReview.extractionStatus)
    }

    @Test
    fun `including in extraction should not change an unclassified selection status`() {
        val study = reviewerStudy(StudyReviewStage.EXTRACTION)

        study.include()

        assertEquals(SelectionStatus.UNCLASSIFIED, study.studyReview.selectionStatus)
        assertEquals(ExtractionStatus.INCLUDED, study.studyReview.extractionStatus)
    }

    @Test
    fun `excluding in extraction should not change the selection status nor clear other stage criteria`() {
        val study = reviewerStudy(StudyReviewStage.EXTRACTION)

        study.exclude()

        assertEquals(SelectionStatus.UNCLASSIFIED, study.studyReview.selectionStatus)
        assertEquals(ExtractionStatus.EXCLUDED, study.studyReview.extractionStatus)
    }

    @Test
    fun `declassifying in extraction should keep the selection status`() {
        val study = reviewerStudy(
            StudyReviewStage.EXTRACTION,
            selectionStatus = SelectionStatus.INCLUDED,
            extractionStatus = ExtractionStatus.INCLUDED,
        )

        study.declassify()

        assertEquals(SelectionStatus.INCLUDED, study.studyReview.selectionStatus)
        assertEquals(ExtractionStatus.UNCLASSIFIED, study.studyReview.extractionStatus)
    }

    @Test
    fun `should add criteria only to the stage of the copy`() {
        val selectionCopy = reviewerStudy(StudyReviewStage.SELECTION)
        val extractionCopy = reviewerStudy(StudyReviewStage.EXTRACTION)

        selectionCopy.addCriterion(Criterion.toInclude("S"))
        extractionCopy.addCriterion(Criterion.toExclude("E"))

        assertEquals(setOf("S"), selectionCopy.studyReview.selectionCriteria.map { it.description }.toSet())
        assertTrue(selectionCopy.studyReview.extractionCriteria.isEmpty())
        assertEquals(setOf("E"), extractionCopy.studyReview.extractionCriteria.map { it.description }.toSet())
        assertTrue(extractionCopy.studyReview.selectionCriteria.isEmpty())
    }

    @Test
    fun `removing the last selection criterion should only declassify the selection`() {
        val study = reviewerStudy(StudyReviewStage.SELECTION, extractionStatus = ExtractionStatus.INCLUDED)
        val criterion = Criterion.toInclude("S")
        study.addCriterion(criterion)
        study.include()

        study.removeCriterion(criterion)

        assertEquals(SelectionStatus.UNCLASSIFIED, study.studyReview.selectionStatus)
        assertEquals(ExtractionStatus.INCLUDED, study.studyReview.extractionStatus)
    }

    @Test
    fun `removing a selection criterion that is not the last should keep the status`() {
        val study = reviewerStudy(StudyReviewStage.SELECTION)
        val first = Criterion.toInclude("S1")
        study.addCriterion(first)
        study.addCriterion(Criterion.toInclude("S2"))
        study.include()

        study.removeCriterion(first)

        assertEquals(SelectionStatus.INCLUDED, study.studyReview.selectionStatus)
    }

    @Test
    fun `removing a criterion that does not exist should not declassify the study`() {
        val study = reviewerStudy(StudyReviewStage.SELECTION)
        study.include()

        study.removeCriterion(Criterion.toInclude("missing"))

        assertEquals(SelectionStatus.INCLUDED, study.studyReview.selectionStatus)
    }

    @Test
    fun `removing an extraction criterion should not change the status`() {
        val study = reviewerStudy(StudyReviewStage.EXTRACTION)
        val criterion = Criterion.toInclude("E")
        study.addCriterion(criterion)
        study.include()

        study.removeCriterion(criterion)

        assertEquals(ExtractionStatus.INCLUDED, study.studyReview.extractionStatus)
    }

    @Test
    fun `marking as duplicated in selection should not change the extraction status`() {
        val reference = reviewerStudy(StudyReviewStage.SELECTION, studyId = 1L)
        val duplicate = reviewerStudy(StudyReviewStage.SELECTION, studyId = 2L)

        reference.markAsReferenceOf(listOf(duplicate))

        assertEquals(SelectionStatus.DUPLICATED, duplicate.studyReview.selectionStatus)
        assertEquals(ExtractionStatus.UNCLASSIFIED, duplicate.studyReview.extractionStatus)
        assertEquals(SelectionStatus.UNCLASSIFIED, reference.studyReview.selectionStatus)
    }

    @Test
    fun `marking as duplicated in extraction should not change the selection status`() {
        val reference = reviewerStudy(StudyReviewStage.EXTRACTION, studyId = 1L)
        val duplicate = reviewerStudy(
            StudyReviewStage.EXTRACTION, studyId = 2L, selectionStatus = SelectionStatus.INCLUDED
        )

        reference.markAsReferenceOf(listOf(duplicate))

        assertEquals(ExtractionStatus.DUPLICATED, duplicate.studyReview.extractionStatus)
        assertEquals(SelectionStatus.INCLUDED, duplicate.studyReview.selectionStatus)
    }

    @Test
    fun `reference should incorporate the search sources of the duplicates`() {
        val reference = reviewerStudy(StudyReviewStage.SELECTION, studyId = 1L, searchSources = mutableSetOf("Scopus"))
        val duplicate = reviewerStudy(StudyReviewStage.SELECTION, studyId = 2L, searchSources = mutableSetOf("IEEE"))

        reference.markAsReferenceOf(listOf(duplicate))

        assertEquals(setOf("Scopus", "IEEE"), reference.studyReview.searchSources)
    }

    @Test
    fun `should not mark a study as duplicate of itself`() {
        val study = reviewerStudy(StudyReviewStage.SELECTION, studyId = 1L)

        assertFailsWith<IllegalArgumentException> { study.markAsReferenceOf(listOf(study)) }
    }

    @Test
    fun `should not mark as duplicate a copy of another reviewer or another stage`() {
        val reference = reviewerStudy(StudyReviewStage.SELECTION, studyId = 1L)

        assertFailsWith<IllegalArgumentException> {
            reference.markAsReferenceOf(listOf(reviewerStudy(StudyReviewStage.SELECTION, studyId = 2L, reviewer = UUID.randomUUID())))
        }
        assertFailsWith<IllegalArgumentException> {
            reference.markAsReferenceOf(listOf(reviewerStudy(StudyReviewStage.EXTRACTION, studyId = 2L)))
        }
    }
}