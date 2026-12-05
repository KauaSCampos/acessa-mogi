package com.acessamogi.app.navigation

import android.content.Context
import android.util.AtomicFile
import java.io.File

internal class InstallationOnboardingStore(context: Context) : OnboardingStore {
    // Not backed up or transferred to a new installation; unrelated to session files/keys.
    private val marker = AtomicFile(File(context.noBackupFilesDir, "onboarding-complete.v1"))
    // Compatibility with people who already used authentication before this marker existed.
    private val previousEntry = context.getSharedPreferences("auth-ui", Context.MODE_PRIVATE)
    override fun isComplete(): Boolean = marker.baseFile.exists() || previousEntry.getBoolean("entered", false)
    override fun complete() {
        val output = marker.startWrite()
        try {
            output.write(1)
            marker.finishWrite(output)
        } catch (e: Exception) {
            marker.failWrite(output)
            throw e
        }
    }
}
