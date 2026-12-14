package br.all.domain.model.reviewmode

import br.all.domain.shared.user.ResearcherId
import org.junit.jupiter.api.Assertions.assertAll
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.util.UUID
import kotlin.collections.emptyList
import kotlin.test.Test

@Tag("UnitTest")
class SplitTest {
    private val reviewers = listOf(
        ResearcherId(UUID.randomUUID()),
        ResearcherId(UUID.randomUUID()),
    )

    private val reviewerStudies: Map<ResearcherId, Set<Long>> = mapOf(
        reviewers[0] to setOf(100L, 101L),
        reviewers[1] to setOf(102L),
    )

    private val trio = List(3) { ResearcherId(UUID.randomUUID()) }

    @Nested
    @DisplayName("When creating a new Split")
    inner class WhenCreatingANewSplit {
        @Nested
        @Tag("InvalidClasses")
        @DisplayName("And providing invalid states")
        inner class AndProvidingInvalidStates {
            @ParameterizedTest(name = "[{index}]: reviewPerStudy = {0}")
            @ValueSource(ints = [0, -1])
            fun `should not create split with review per study not greater than zero`(reviewPerStudy: Int) {
                assertThrows<IllegalArgumentException> { Split(listOf(ResearcherId( UUID.randomUUID())), reviewPerStudy) }
            }

            @Test
            fun `should not create split with review per study greater than number of reviewers`() {
                assertThrows<IllegalArgumentException> { Split(reviewers, reviewPerStudy = 3) }
            }

            @Test
            fun `should not create split without reviewers`() {
                assertThrows<IllegalArgumentException> { Split(emptyList(), reviewPerStudy = 1) }
            }

            @Test
            fun `should not create split with duplicated reviewers`() {
                val duplicatedReviewers = listOf(reviewers[0], reviewers[0], reviewers[1])

                assertThrows<IllegalArgumentException> { Split(duplicatedReviewers, reviewPerStudy = 2) }
            }
        }

        @Nested
        @Tag("ValidClasses")
        @DisplayName("And being succeed")
        inner class AndBeingSucceed {
            @Test
            fun `should allow review per study equal to number of reviewers`() {
                assertDoesNotThrow { Split(reviewers, reviewPerStudy = reviewers.size) }
            }
        }
    }

    @Nested
    @DisplayName("When assigning")
    inner class WhenAssigning {
        @Nested
        @Tag("InvalidClasses")
        @DisplayName("And providing invalid states")
        inner class AndProvidingInvalidStates{
            @Test
            fun `should not split when there are no available studies`() {
                val split = Split(reviewers, reviewPerStudy = 1)

                assertThrows<IllegalArgumentException> {
                    split.assign(emptyList(), reviewerStudies)
                }
            }

            @Test
            fun `should not split when reviewer studies contain a researcher not configured in the split`() {
                val split = Split(reviewers, reviewPerStudy = 1)
                val notConfigured = ResearcherId(UUID.randomUUID())
                val studies = mapOf(notConfigured to setOf(1L))

                assertThrows<IllegalArgumentException> {
                    split.assign(listOf(2L), studies)
                }
            }

            @Test
            fun `should not split when available study is already assigned to maximum of reviewers`() {
                val split = Split(reviewers, reviewPerStudy = 2)
                val fullyAssigned = 100L
                val studies = mapOf(
                    reviewers[0] to setOf(fullyAssigned),
                    reviewers[1] to setOf(fullyAssigned),
                )

                assertThrows<IllegalArgumentException> {
                    split.assign(listOf(fullyAssigned), studies)
                }
            }
        }

        @Nested
        @Tag("ValidClasses")
        @DisplayName("And providing valid states")
        inner class AndProvidingValidStates{
            @Test
            fun `should give a single study to one reviewer when review per study is one`() {
                val split = Split(reviewers, reviewPerStudy = 1)
                val study = 1L

                val result = split.assign(listOf(study), emptyMap())

                assertEquals(1, result.values.count { study in it })
            }

            @Test
            fun `should give a study only to the missing reviewers when some already have it`() {
                val split = Split(trio, reviewPerStudy = 2)
                val study = 1L
                val reviewerStudies = mapOf(trio[0] to setOf(study))

                val result = split.assign(listOf(study), reviewerStudies)

                assertAll(
                    { assertFalse(study in result.getValue(trio[0])) },
                    { assertEquals(1, trio.drop(1).count { study in result.getValue(it) }) }
                )
            }

            @Test
            fun `should give every study to exactly reviewPerStudy reviewers`() {
                val split = Split(reviewers, reviewPerStudy = 2)
                val studies = List(10) { it.toLong() + 1 }

                val result = split.assign(studies, emptyMap())

                studies.forEach { study ->
                    assertEquals(2, result.values.count { study in it })
                }
            }

            @Test
            fun `should give fewer new studies to reviewers who already have more studies`() {
                val split = Split(trio, reviewPerStudy = 1)
                val reviewerStudies = mapOf(trio[0] to (100L..104L).toSet())
                val studies = (1L..6L).toList()

                val result = split.assign(studies, reviewerStudies)

                assertAll(
                    { assertEquals(0, result.getValue(trio[0]).size) },
                    { assertEquals(3, result.getValue(trio[1]).size) },
                    { assertEquals(3, result.getValue(trio[2]).size) }
                )
            }

            @Test
            fun `should balance new studies as evenly as possible when no reviewer has studies yet`() {
                val split = Split(trio, reviewPerStudy = 2)
                val studies = (1L..10L).toList()

                val result = split.assign(studies, emptyMap())

                assertEquals(listOf(7, 7, 6), trio.map { result.getValue(it).size })
            }
        }
    }


    @Nested
    @DisplayName("When assigning On Extraction")
    inner class WhenAssigningOnExtraction {
        @Nested
        @Tag("InvalidClasses")
        @DisplayName("And providing invalid states")
        inner class AndProvidingInvalidStates{
            @Test
            fun `should not assign when there are no available studies`() {
                val split = Split(reviewers, reviewPerStudy = 1)

                assertThrows<IllegalArgumentException> {
                    split.assignExtraction(emptyList(), emptyMap(), emptyMap())
                }
            }

            @Test
            fun `should not assign when selection studies contain a researcher not configured in the split`() {
                val split = Split(reviewers, reviewPerStudy = 1)
                val notConfigured = ResearcherId(UUID.randomUUID())
                val selectionStudies = mapOf(notConfigured to setOf(1L))

                assertThrows<IllegalArgumentException> {
                    split.assignExtraction(listOf(2L), emptyMap(), selectionStudies)
                }
            }

            @Test
            fun `should not assign when reviewer quantities contain a researcher not configured in the split`() {
                val split = Split(reviewers, reviewPerStudy = 1)
                val notConfigured = ResearcherId(UUID.randomUUID())

                assertThrows<IllegalArgumentException> {
                    split.assignExtraction(listOf(1L), mapOf(notConfigured to 1), emptyMap())
                }
            }

            @Test
            fun `should not assign when reviewer quantity is negative`() {
                val split = Split(reviewers, reviewPerStudy = 1)

                assertThrows<IllegalArgumentException> {
                    split.assignExtraction(listOf(1L), mapOf(reviewers[0] to -1), emptyMap())
                }
            }
        }

        @Nested
        @Tag("ValidClasses")
        @DisplayName("And providing valid states")
        inner class AndProvidingValidStates {
            @Test
            fun `should give every study to exactly reviewPerStudy reviewers`() {
                val trio = List(3) { ResearcherId(UUID.randomUUID()) }
                val split = Split(trio, reviewPerStudy = 2)
                val studies = (1L..10L).toList()

                val result = split.assignExtraction(studies, emptyMap(), emptyMap())

                studies.forEach { study ->
                    assertEquals(2, result.values.count { study in it })
                }
            }

            @Test
            fun `should balance new studies as evenly as possible`() {
                val trio = List(3) { ResearcherId(UUID.randomUUID()) }
                val split = Split(trio, reviewPerStudy = 2)
                val studies = (1L..4L).toList()

                val result = split.assignExtraction(studies, emptyMap(), emptyMap())

                assertEquals(listOf(2, 3, 3), trio.map { result.getValue(it).size }.sorted())
            }

            @Test
            fun `should give fewer new studies to reviewers who already have more studies`() {
                val split = Split(reviewers, reviewPerStudy = 1)
                val study = 1L
                val reviewerQuantStudies = mapOf(reviewers[0] to 2, reviewers[1] to 1)

                val result = split.assignExtraction(listOf(study), reviewerQuantStudies, emptyMap())

                assertAll(
                    { assertEquals(0, result.getValue(reviewers[0]).size) },
                    { assertEquals(1, result.getValue(reviewers[1]).size) }
                )
            }

            @Test
            fun `should use the same studies of selection when possible`() {
                val trio = List(3) { ResearcherId(UUID.randomUUID()) }
                val split = Split(trio, reviewPerStudy = 2)
                val studies = (1L..30L).toList()
                val firstHalf = studies.take(15).toSet()
                val secondHalf = studies.drop(15).toSet()
                val reviewerSelectionStudies = mapOf(
                    trio[0] to studies.toSet(),
                    trio[1] to firstHalf,
                    trio[2] to secondHalf
                )

                val result = split.assignExtraction(studies, emptyMap(), reviewerSelectionStudies)

                assertAll(
                    { assertEquals(listOf(20, 20, 20), trio.map { result.getValue(it).size }.sorted()) },
                    { assertTrue(1L in result.getValue(trio[0])) },
                    { assertTrue(1L in result.getValue(trio[1])) },
                    { assertTrue(30L in result.getValue(trio[2])) }
                )
            }

            @Test
            fun `should work when enough reviewers have reviewed all available studies`() {
                val split = Split(trio, reviewPerStudy = 2)
                val studies = (1L..30L).toList()
                val reviewerSelectionStudies = mapOf(
                    trio[0] to studies.toSet(),
                    trio[1] to studies.toSet()
                )

                val result = split.assignExtraction(studies, emptyMap(), reviewerSelectionStudies)

                assertAll(
                    { studies.forEach { study -> assertEquals(2, result.values.count { study in it }) } },
                    { assertEquals(listOf(20, 20, 20), trio.map { result.getValue(it).size }.sorted()) }
                )
            }
        }
    }
}
