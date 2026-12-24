package ca.scorptech.nyx.month

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.scorptech.nyx.ShellState
import ca.scorptech.nyx.Tab
import java.io.IOException
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal fun interface MonthRepository {
    suspend fun read(ownerId: Long, period: YearMonth, today: LocalDate): Month
}

internal enum class LoadStatus { Loading, Ready, Stale, Retrying, Failed }

internal data class MonthState(
    val ownerId: Long,
    val period: YearMonth,
    val earliest: YearMonth = period,
    val latest: YearMonth = period,
    val snapshot: Month? = null,
    val direction: Int = 0,
    val status: LoadStatus = LoadStatus.Loading,
)

/** Main-thread events. The editor and tab navigation live outside the read lifecycle. */
internal class MonthViewModel(
    ownerId: Long,
    private val clock: Clock,
    private val repository: MonthRepository,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    start: Tab = Tab.Balance,
) : ViewModel() {
    val shell = ShellState(start)
    private val current = MutableStateFlow<MonthState?>(MonthState(ownerId, YearMonth.now(clock)))
    val state = current.asStateFlow()
    private var generation = 0L
    private var request: Job? = null
    private var selected = false

    fun openEntry(entryId: Long) {
        val snapshot = current.value?.snapshot ?: return
        shell.editor.open(snapshot, entryId)
    }

    fun changeOwner(ownerId: Long?) {
        if (ownerId == current.value?.ownerId) return
        generation++
        request?.cancel()
        shell.clear()
        selected = false
        current.value = ownerId?.let { MonthState(it, YearMonth.now(clock)) }
        foreground()
    }

    // The first resume owns the launch read, so composing a tab never triggers one.
    fun foreground() = refresh()

    fun refresh() {
        val active = current.value ?: return
        val today = LocalDate.now(clock)
        load(active, if (selected) active.period else YearMonth.from(today), today)
    }

    fun step(months: Int) {
        require(months == -1 || months == 1)
        val active = current.value ?: return
        val target = active.period.plusMonths(months.toLong())
        if (target !in active.earliest..active.latest) return
        selected = true
        load(active, target, LocalDate.now(clock))
    }

    private fun load(active: MonthState, target: YearMonth, today: LocalDate) {
        val token = ++generation
        request?.cancel()
        val local = YearMonth.from(today)
        val retrying = target == active.period &&
            (active.status == LoadStatus.Stale || active.status == LoadStatus.Retrying)
        val loading = active.copy(
            period = target,
            direction = target.compareTo(active.period).coerceIn(-1, 1),
            earliest = minOf(active.earliest, local),
            latest = maxOf(active.latest, local),
            snapshot = active.snapshot?.takeIf { target == active.period },
            status = if (retrying) LoadStatus.Retrying else LoadStatus.Loading,
        )
        current.value = loading
        request = viewModelScope.launch(dispatcher) {
            val result = try {
                val month = repository.read(active.ownerId, target, today)
                require(month.ownerId == active.ownerId && month.period == target.toString())
                require(month.today == today.toString())
                val first = YearMonth.parse(month.earliestPeriod)
                val last = YearMonth.parse(month.latestPeriod)
                require(first <= last)
                loading.copy(
                    earliest = minOf(first, target, local),
                    latest = maxOf(last, target, local),
                    snapshot = month,
                    status = LoadStatus.Ready,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: IOException) {
                loading.copy(status = if (loading.snapshot == null) LoadStatus.Failed else LoadStatus.Stale)
            } catch (_: Exception) {
                loading.copy(snapshot = null, status = LoadStatus.Failed)
            }
            if (isActive && generation == token) {
                if (result.status == LoadStatus.Ready) {
                    val month = requireNotNull(result.snapshot)
                    shell.insights.accept(month.spending)
                    shell.editor.refreshChoices(month)
                }
                current.value = result
            }
        }
    }
}
