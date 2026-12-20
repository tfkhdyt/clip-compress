package dev.hidayat.clipcompress.batch

import dev.hidayat.clipcompress.model.DestinationFolder
import dev.hidayat.clipcompress.model.label
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object BatchStateHolder {

    private val _state = MutableStateFlow(BatchRunState())
    val state: StateFlow<BatchRunState> = _state.asStateFlow()

    fun prepare(plan: BatchPlan) {
        _state.value = BatchRunState(
            phase = RunPhase.RUNNING,
            items = plan.items.map { item ->
                item.copy(
                    status = ItemStatus.PENDING,
                    progress = 0f,
                    message = null,
                    errorDetail = null,
                    warning = null,
                    outputUri = null
                )
            },
            destinationLabel = destinationLabel(plan.destination),
            warnings = emptyList(),
            startedAtMs = System.currentTimeMillis(),
            finishedAtMs = null
        )
    }

    fun reset() {
        _state.value = BatchRunState()
    }

    fun markCancelling() {
        _state.update { state ->
            if (state.phase == RunPhase.RUNNING) state.copy(phase = RunPhase.CANCELLING) else state
        }
    }

    fun update(transform: (BatchRunState) -> BatchRunState) {
        _state.update(transform)
    }

    fun updateItem(index: Int, transform: (BatchItem) -> BatchItem) {
        _state.update { state ->
            if (index !in state.items.indices) return@update state
            val items = state.items.toMutableList()
            items[index] = transform(items[index])
            state.copy(items = items)
        }
    }

    fun destinationLabel(folder: DestinationFolder): String = folder.label()
}
