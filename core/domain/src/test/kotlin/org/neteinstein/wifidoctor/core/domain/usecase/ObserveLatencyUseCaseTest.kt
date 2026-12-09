package org.neteinstein.wifidoctor.core.domain.usecase

import app.cash.turbine.test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveLatencyUseCase.Companion.INTERNET_HOST
import org.neteinstein.wifidoctor.core.model.LatencyTarget
import org.neteinstein.wifidoctor.core.testing.FakeLatencyRepository

@OptIn(ExperimentalCoroutinesApi::class)
class ObserveLatencyUseCaseTest {
    private val gateway = "192.168.1.1"

    @Test
    fun `starts empty, then adds one probe per target every second`() = runTest {
        val repository = FakeLatencyRepository(mapOf(gateway to listOf(3f, 4f), INTERNET_HOST to listOf(20f, null)))

        ObserveLatencyUseCase(repository)(gateway).test {
            val first = awaitItem()
            assertEquals(gateway, first.router?.host)
            assertEquals(LatencyTarget.INTERNET, first.internet.target)
            assertTrue(first.reports.all { it.samples.isEmpty() })

            assertEquals(listOf<Float?>(3f), awaitItem().router?.samples)
            expectNoEvents()

            advanceTimeBy(ObserveLatencyUseCase.INTERVAL_MILLIS + 1)
            val second = awaitItem()
            assertEquals(listOf<Float?>(3f, 4f), second.router?.samples)
            assertEquals(listOf(20f, null), second.internet.samples)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `keeps a rolling window`() = runTest {
        val replies = List(ObserveLatencyUseCase.WINDOW + 5) { it.toFloat() }
        val repository = FakeLatencyRepository(mapOf(INTERNET_HOST to replies))

        val snapshots = ObserveLatencyUseCase(repository)(gateway).take(ObserveLatencyUseCase.WINDOW + 6).toList()

        val last = snapshots.last().internet.samples
        assertEquals(ObserveLatencyUseCase.WINDOW, last.size)
        assertEquals(replies.takeLast(ObserveLatencyUseCase.WINDOW), last)
        // The router never answered: every probe counts as lost.
        assertEquals(100, snapshots.last().router?.lossPercent)
    }

    @Test
    fun `without a router address only the internet is measured`() = runTest {
        val repository = FakeLatencyRepository(mapOf(INTERNET_HOST to listOf(15f)))

        val snapshots = ObserveLatencyUseCase(repository)(gatewayAddress = null).take(3).toList()

        assertTrue(snapshots.all { it.router == null })
        assertEquals(listOf(INTERNET_HOST, INTERNET_HOST), repository.pinged)
        assertEquals(listOf<Float?>(15f, 15f), snapshots.last().internet.samples)
        assertNull(snapshots.first().internet.averageMillis)
    }

    @Test
    fun `leaves the router alone until local network access is allowed`() = runTest {
        val repository = FakeLatencyRepository(mapOf(gateway to listOf(3f), INTERNET_HOST to listOf(20f)))
        repository.localNetworkAccess = false

        ObserveLatencyUseCase(repository)(gateway).test {
            assertTrue(awaitItem().isRouterBlocked)
            with(awaitItem()) {
                assertTrue(isRouterBlocked)
                assertEquals(emptyList(), router?.samples)
                assertEquals(listOf<Float?>(20f), internet.samples)
            }
            assertEquals(listOf(INTERNET_HOST), repository.pinged)

            repository.localNetworkAccess = true
            advanceTimeBy(ObserveLatencyUseCase.INTERVAL_MILLIS + 1)
            with(awaitItem()) {
                assertFalse(isRouterBlocked)
                assertEquals(listOf<Float?>(3f), router?.samples)
            }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `nothing is blocked without a router to reach`() = runTest {
        val repository = FakeLatencyRepository(mapOf(INTERNET_HOST to listOf(15f)))
        repository.localNetworkAccess = false

        val snapshots = ObserveLatencyUseCase(repository)(gatewayAddress = null).take(2).toList()

        assertTrue(snapshots.none { it.isRouterBlocked })
    }
}
