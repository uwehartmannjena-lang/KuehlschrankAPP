package com.example.myapplication.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class DeliveryProgress(val confirmed: Int, val total: Int)

internal class DeliveryTracker {
    private val state = MutableStateFlow(DeliveryProgress(0, 0))
    val progress = state.asStateFlow()
    private val pending = mutableSetOf<Pair<String, Long>>()
    private var generation = 0L

    @Synchronized fun begin(endpoints: List<String>, ids: List<Long>): Long {
        pending.clear()
        for (peer in endpoints) for (id in ids) pending.add(peer to id)
        state.value = DeliveryProgress(0, pending.size)
        return ++generation
    }

    @Synchronized fun acknowledge(peer: String, id: Long) {
        if (pending.remove(peer to id)) {
            val total = state.value.total
            state.value = DeliveryProgress(total - pending.size, total)
        }
    }

    @Synchronized fun expire(batch: Long) {
        if (batch == generation) begin(emptyList(), emptyList())
    }
}

internal val quickShareDelivery = DeliveryTracker()
