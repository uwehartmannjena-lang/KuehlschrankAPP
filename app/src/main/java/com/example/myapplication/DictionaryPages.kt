package com.example.myapplication

import androidx.paging.PagingSource
import com.example.myapplication.data.MarketProductEntry
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

// FIX: Auch außerhalb von Compose seitenweise lesen. Das Ranking bleibt über alle Seiten erhalten.
internal suspend fun PagingSource<Int, MarketProductEntry>.visitDictionary(
    visit: (MarketProductEntry) -> Boolean
) {
    val pageSize = 128
    var request: PagingSource.LoadParams<Int> = PagingSource.LoadParams.Refresh(null, pageSize, false)
    try {
        while (true) {
            currentCoroutineContext().ensureActive()
            when (val page = load(request)) {
                is PagingSource.LoadResult.Page -> {
                    for (row in page.data) if (!visit(row)) return
                    val next = page.nextKey ?: return
                    check(page.data.isNotEmpty() && next > (request.key ?: -1))
                    request = PagingSource.LoadParams.Append(next, pageSize, false)
                }
                is PagingSource.LoadResult.Error -> throw page.throwable
                is PagingSource.LoadResult.Invalid -> error("Katalog während der Suche geändert")
            }
        }
    } finally {
        invalidate()
    }
}

internal suspend fun PagingSource<Int, MarketProductEntry>.bestMatches(
    limit: Int,
    distance: (MarketProductEntry) -> Int
): List<MarketProductEntry> {
    require(limit > 0)
    val best = mutableListOf<Pair<MarketProductEntry, Int>>()
    visitDictionary { item ->
        val score = distance(item)
        if (best.size < limit || score < best.last().second) {
            // Gleichstand behält die Kaufhäufigkeit und die stabile ID-Reihenfolge der Abfrage.
            val index = best.indexOfFirst { it.second > score }
            if (index < 0) best.add(item to score) else best.add(index, item to score)
            if (best.size > limit) best.removeAt(limit)
        }
        true
    }
    return best.map { it.first }
}
