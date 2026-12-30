package app.dpadmouse.data

import app.dpadmouse.DLog
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate

interface LogRepository {
    val changes: Flow<Unit>
    fun lines(level: Char?): List<DLog.Entry>
    fun dump(): String
    fun clear()
}

/** Only one collector at a time: [DLog] has a single listener. */
class DefaultLogRepository : LogRepository {
    override val changes: Flow<Unit> = callbackFlow {
        DLog.listener = { trySend(Unit) }
        awaitClose { DLog.listener = null }
    }.conflate()

    override fun lines(level: Char?) = DLog.snapshot(level)
    override fun dump() = DLog.dumpAll()
    override fun clear() = DLog.clear()
}
