package com.drdisagree.teledrive.core.update

/**
 * Update checks remain inactive until RayDrive has its own public update endpoint.
 * This prevents the app from contacting the upstream TeleDrive repository.
 */
class UpdateChecker(
    private val currentVersion: String
) {
    suspend fun newerRelease(): Result<AppRelease?> = Result.success(null)
}
