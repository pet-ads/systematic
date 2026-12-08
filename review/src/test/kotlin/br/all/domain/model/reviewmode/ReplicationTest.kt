package br.all.domain.model.reviewmode

import br.all.domain.shared.user.ResearcherId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@Tag("UnitTest")
class ReplicationTest {
    private val mainReviewer = ResearcherId(UUID.randomUUID())
    private val secondaryA = ResearcherId(UUID.randomUUID())
    private val secondaryB = ResearcherId(UUID.randomUUID())
    private val secondaryC = ResearcherId(UUID.randomUUID())
    private val studies = (1L..10L).toList()

    @Nested
    @DisplayName("When creating a new Replication")
    inner class WhenCreatingANewReplication {
        @Nested
        @Tag("ValidClasses")
        @DisplayName("And being succeed")
        inner class AndBeingSucceed {
            @Test
            fun `should main reviewer be part of reviewers`() {
                val sut = Replication(mainReviewer)

                assertTrue(mainReviewer in sut.reviewers)
            }

            @Test
            fun `should allow secondary percentages summing exactly 100 when studies are not shared`() {
                val secondaries = mapOf(
                    ResearcherId(UUID.randomUUID()) to 60.0,
                    ResearcherId(UUID.randomUUID()) to 40.0,
                )

                assertDoesNotThrow {
                    Replication(mainReviewer, secondaries, noStudySharedBySecondaries = true)
                }
            }

            @Test
            fun `should allow secondary percentages above 100 when studies are shared`() {
                val secondaries = mapOf(
                    ResearcherId(UUID.randomUUID()) to 60.0,
                    ResearcherId(UUID.randomUUID()) to 50.0,
                )

                assertDoesNotThrow {
                    Replication(mainReviewer, secondaries, noStudySharedBySecondaries = false)
                }
            }
        }

        @Nested
        @Tag("InvalidClasses")
        @DisplayName("And providing invalid states")
        inner class AndProvidingInvalidStates {
            @Test
            fun `should not allow secondary percentages above 100 when studies are not shared`() {
                val secondaries = mapOf(
                    ResearcherId(UUID.randomUUID()) to 50.1,
                    ResearcherId(UUID.randomUUID()) to 50.0,
                )

                assertThrows<IllegalArgumentException> {
                    Replication(mainReviewer, secondaries, noStudySharedBySecondaries = true)
                }
            }

            @ParameterizedTest(name = "[{index}]: percentage = {0}")
            @ValueSource(doubles = [-0.1, 100.1])
            fun `should not allow a reviewer percentage outside 0 to 100`(percentage: Double) {
                val secondaries = mapOf(ResearcherId(UUID.randomUUID()) to percentage)

                assertThrows<IllegalArgumentException> {
                    Replication(mainReviewer, secondaries, noStudySharedBySecondaries = false)
                }
            }

            @Test
            fun `should not allow the main reviewer to also be a secondary reviewer`() {
                val secondaries = mapOf(mainReviewer to 50.0)

                assertThrows<IllegalArgumentException> {
                    Replication(mainReviewer, secondaries)
                }
            }
        }
    }

    @Nested
    @DisplayName("When assigning")
    inner class WhenAssigning {
        @Nested
        @Tag("ValidClasses")
        @DisplayName("And being succeed")
        inner class AndBeingSucceed {
            @Test
            fun `should assign every available study to the main reviewer`() {
                val replication = Replication(mainReviewer)

                val result = replication.assign(studies, emptyMap())

                assertEquals(studies.toSet(), result.getValue(mainReviewer))
            }

            @Test
            fun `should assign to a secondary the configured percentage of studies`() {
                val replication = Replication(mainReviewer, mapOf(secondaryA to 30.0))

                val result = replication.assign(studies, emptyMap())

                assertEquals(3, result.getValue(secondaryA).size)
            }

            @Test
            fun `should not share studies between secondaries when configured`() {
                val replication = Replication(mainReviewer, mapOf(secondaryA to 50.0, secondaryB to 50.0))

                val result = replication.assign(studies, emptyMap())

                assertTrue(result.getValue(secondaryA).intersect(result.getValue(secondaryB)).isEmpty())
                assertEquals(10, result.getValue(secondaryA).size + result.getValue(secondaryB).size)
            }

            @Test
            fun `should not exceed the number of studies when rounding without sharing`() {
                val replication = Replication(mainReviewer, mapOf(secondaryA to 50.0, secondaryB to 50.0))
                val fiveStudies = (1L..5L).toList()

                val result = replication.assign(fiveStudies, emptyMap())

                val a = result.getValue(secondaryA)
                val b = result.getValue(secondaryB)
                assertTrue(a.intersect(b).isEmpty())
                assertEquals(5, a.size + b.size)
            }
        }

        @Nested
        @Tag("InvalidClasses")
        @DisplayName("And providing invalid states")
        inner class AndProvidingInvalidStates {
            @Test
            fun `should require at least one available study to assign`() {
                val replication = Replication(mainReviewer)

                assertThrows<IllegalArgumentException> {
                    replication.assign(emptyList(), emptyMap())
                }
            }
        }
    }

    @Nested
    @DisplayName("When assigning on extraction")
    inner class WhenAssigningOnExtraction {
        @Nested
        @Tag("InvalidClasses")
        @DisplayName("And providing invalid states")
        inner class AndProvidingInvalidStates {
            @Test
            fun `should not assign when there are no available studies`() {
                val replication = Replication(mainReviewer)

                assertThrows<IllegalArgumentException> {
                    replication.assignExtraction(emptyList(), emptyMap(), emptyMap())
                }
            }

            @Test
            fun `should not assign when reviewer quantity is negative`() {
                val replication = Replication(mainReviewer)

                assertThrows<IllegalArgumentException> {
                    replication.assignExtraction(studies, mapOf(mainReviewer to -1), emptyMap())
                }
            }

            @Test
            fun `should not assign when reviewer quantities contain a researcher not configured in the split`() {
                val replication = Replication(mainReviewer)
                val notConfigured = ResearcherId(UUID.randomUUID())

                assertThrows<IllegalArgumentException> {
                    replication.assignExtraction(studies, mapOf(notConfigured to 1), emptyMap())
                }
            }

            @Test
            fun `should not assign when selection studies contain a researcher not configured in the split`() {
                val replication = Replication(mainReviewer)
                val notConfigured = ResearcherId(UUID.randomUUID())
                val selectionStudies = mapOf(notConfigured to setOf(1L))

                assertThrows<IllegalArgumentException> {
                    replication.assignExtraction(listOf(2L), emptyMap(), selectionStudies)
                }
            }
        }

        @Nested
        @Tag("ValidClasses")
        @DisplayName("And providing valid states")
        inner class AndProvidingValidStates {
            @Test
            fun `should assign every available study to the main reviewer`() {
                val replication = Replication(mainReviewer)

                val result = replication.assignExtraction(studies, emptyMap(), emptyMap())

                assertEquals(studies.toSet(), result.getValue(mainReviewer))
            }

            @Test
            fun `should assign to a secondary the configured percentage of studies`() {
                val replication = Replication(mainReviewer, mapOf(secondaryA to 30.0))

                val result = replication.assignExtraction(studies, emptyMap(), emptyMap())

                assertEquals(3, result.getValue(secondaryA).size)
            }

            @Test
            fun `should share studies between secondaries when configured`() {
                val replication = Replication(
                    mainReviewer,
                    mapOf(secondaryA to 50.0, secondaryB to 60.0),
                    noStudySharedBySecondaries = false,
                )

                val result = replication.assignExtraction(studies, emptyMap(), emptyMap())

                assertEquals(1, result.getValue(secondaryA).intersect(result.getValue(secondaryB)).size)
            }

            @Test
            fun `should not share studies between secondaries when configured`() {
                val replication = Replication(
                    mainReviewer,
                    mapOf(secondaryA to 50.0, secondaryB to 50.0),
                    noStudySharedBySecondaries = true,
                )

                val result = replication.assignExtraction(studies, emptyMap(), emptyMap())

                assertTrue(result.getValue(secondaryA).intersect(result.getValue(secondaryB)).isEmpty())
            }

            @Test
            fun `should not exceed the number of studies when rounding without sharing`() {
                val replication = Replication(
                    mainReviewer,
                    mapOf(secondaryA to 50.0, secondaryB to 50.0),
                    noStudySharedBySecondaries = true,
                )
                val fiveStudies = (1L..5L).toList()

                val result = replication.assignExtraction(fiveStudies, emptyMap(), emptyMap())
                val a = result.getValue(secondaryA)
                val b = result.getValue(secondaryB)

                assertTrue(a.intersect(b).isEmpty())
                assertEquals(5, a.size + b.size)
            }

            @Test
            fun `should have a correct percentage of studies when reviewer already has studies`() {
                val replication = Replication(mainReviewer, mapOf(secondaryA to 30.0))

                val result = replication.assignExtraction(
                    studies.take(8),
                    mapOf(secondaryA to 2, mainReviewer to 2),
                    emptyMap(),
                )

                assertEquals(1, result.getValue(secondaryA).size)
            }

            @Test
            fun `should use the same studies of selection when possible`() {
                val replication = Replication(
                    mainReviewer,
                    mapOf(secondaryA to 50.0, secondaryB to 50.0),
                    noStudySharedBySecondaries = true,
                )
                val twoStudies = listOf(1L, 2L)
                val reviewerSelectionStudies = mapOf(
                    secondaryA to setOf(1L),
                    secondaryB to setOf(2L),
                )

                val result = replication.assignExtraction(twoStudies, emptyMap(), reviewerSelectionStudies)

                assertEquals(setOf(1L), result.getValue(secondaryA))
                assertEquals(setOf(2L), result.getValue(secondaryB))
            }

            @Test
            fun `should not share when is not needed`(){
                val replication = Replication(
                    mainReviewer,
                    mapOf(secondaryA to 50.0, secondaryB to 50.0),
                    noStudySharedBySecondaries = false,
                )

                val reviewerSelectionStudies = mapOf(
                    secondaryA to setOf(1L, 2L, 3L, 4L),
                    secondaryB to setOf(3L, 4L, 5L, 6L),
                )

                val result = replication.assignExtraction(studies, mapOf(secondaryA to 5, secondaryB to 5, mainReviewer to 10), reviewerSelectionStudies)

                assertTrue(result.getValue(secondaryA).intersect(result.getValue(secondaryB)).isEmpty())
            }

            @Test
            fun `should have balanced selection studies for each reviewer`() {
                val replication = Replication(
                    mainReviewer,
                    mapOf(secondaryA to 50.0, secondaryB to 20.0, secondaryC to 30.0),
                    noStudySharedBySecondaries = true,
                )
                val reviewerSelectionStudies = mapOf(
                    secondaryA to studies.take(7).toSet(),
                    secondaryB to studies.takeLast(5).toSet(),
                    secondaryC to studies.drop(5).take(1).toSet(),
                )

                val result = replication.assignExtraction(studies, emptyMap(), reviewerSelectionStudies)

                assertTrue(result.getValue(secondaryA).intersect(reviewerSelectionStudies.getValue(secondaryA)).isNotEmpty())
                assertTrue(result.getValue(secondaryB).intersect(reviewerSelectionStudies.getValue(secondaryB)).isNotEmpty())
                assertTrue(result.getValue(secondaryC).intersect(reviewerSelectionStudies.getValue(secondaryC)).isNotEmpty())
            }
        }
    }
}
