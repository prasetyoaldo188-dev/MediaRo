package id.my.mediaro.domain.repository

import id.my.mediaro.domain.model.AppUpdate

interface AppUpdateRepository {
    suspend fun checkForUpdate(currentVersion: String): AppUpdate?
}
