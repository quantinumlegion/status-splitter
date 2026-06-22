package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class SplitSessionRepository(private val splitSessionDao: SplitSessionDao) {
    val allSessions: Flow<List<SplitSession>> = splitSessionDao.getAllSessions()

    suspend fun insertSession(session: SplitSession) = withContext(Dispatchers.IO) {
        splitSessionDao.insertSession(session)
    }

    suspend fun deleteSessionById(id: Int) = withContext(Dispatchers.IO) {
        splitSessionDao.deleteSessionById(id)
    }

    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        splitSessionDao.clearAllHistory()
    }
}
