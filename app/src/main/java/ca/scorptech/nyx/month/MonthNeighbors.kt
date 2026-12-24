package ca.scorptech.nyx.month

import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.yield

internal class MonthOwnerMismatch : IllegalArgumentException()

/**
 * Main-thread state owned by a single unlocked session. The selected month stays in
 * MonthState. Only adjacent months can be kept here, and only for the same local day.
 */
internal class MonthNeighbors(
    private val scope: CoroutineScope,
    read: suspend (Long, YearMonth, LocalDate) -> Month,
    private val onFailure: (Exception) -> Unit = {},
) {
    private val source = read
    private data class Key(val owner: Long, val period: YearMonth, val day: LocalDate)

    private val cached = mutableMapOf<Key, Month>()
    private val pending = mutableMapOf<Key, Deferred<Result<Month>>>()

    fun clear() = retain(emptySet())

    private fun retain(keys: Set<Key>) {
        cached.keys.retainAll(keys)
        for (key in pending.keys - keys) pending.remove(key)?.cancel()
    }

    // Return a preview synchronously. Keep the outgoing successful read for a quick return.
    fun move(active: MonthState, target: YearMonth, today: LocalDate): Month? {
        val key = Key(active.ownerId, target, today)
        val previous = key.copy(period = active.period)
        retain(setOf(key, previous))
        val month = active.snapshot
        val preview = active.direction != 0 && active.status == LoadStatus.Loading
        if (month != null && (active.status == LoadStatus.Ready || preview) && !active.savedAwaitingRead &&
            month.today == today.toString() &&
            month.ownerId == previous.owner && month.period == previous.period.toString()
        ) {
            cached[previous] = month.withoutChoices()
        }
        val match = cached.remove(key) ?: return null
        // The matching preview is already visible while its refresh runs. Start the
        // next neighbor now so a second tap can use or join it without another wait.
        val ahead = target.plusMonths(if (target < active.period) -1L else 1L)
        if (ahead in active.earliest..active.latest) start(key.copy(period = ahead))
        return match
    }

    // If a preload is still running, the visible request takes ownership of its result
    // and cancellation. A completed preview instead gets a fresh, authoritative read.
    suspend fun read(ownerId: Long, target: YearMonth, today: LocalDate): Month {
        val key = Key(ownerId, target, today)
        val flight = pending.remove(key) ?: return source(ownerId, target, today)
        return try {
            flight.await().getOrThrow()
        } finally {
            flight.cancel()
        }
    }

    fun preload(active: MonthState, today: LocalDate) {
        if (active.status != LoadStatus.Ready || active.snapshot?.today != today.toString()) return
        val keys = setOf(active.period.minusMonths(1), active.period.plusMonths(1))
            .filter { it in active.earliest..active.latest }
            .mapTo(mutableSetOf()) { Key(active.ownerId, it, today) }
        retain(keys)
        keys.forEach(::start)
    }

    private fun start(key: Key) {
        if (key in cached || key in pending) return
        // Register before starting, even for a repository that returns immediately.
        lateinit var flight: Deferred<Result<Month>>
        flight = scope.async(start = CoroutineStart.LAZY) {
            yield()
            try {
                val month = source(key.owner, key.period, key.day)
                ensureActive()
                if (month.ownerId != key.owner) throw MonthOwnerMismatch()
                require(month.period == key.period.toString())
                require(month.today == key.day.toString())
                require(YearMonth.parse(month.earliestPeriod) <= YearMonth.parse(month.latestPeriod))
                if (pending.remove(key, flight)) cached[key] = month.withoutChoices()
                Result.success(month)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                ensureActive()
                if (pending.remove(key, flight)) onFailure(error)
                Result.failure(error)
            }
        }
        pending[key] = flight
        flight.start()
    }

    private fun Month.withoutChoices() = if (choices == null) this else withEditorAccess(choices = null)
}
