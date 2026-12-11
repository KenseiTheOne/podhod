package dev.podhod.app.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import dev.podhod.app.PodhodApp

/** Status of the install session committed by [AndroidUpdatePlatform.install]. Not exported. */
class InstallStatusReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as PodhodApp).container
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = confirmIntent(intent)
                if (confirm == null) {
                    container.updateManager.onInstallResult(InstallResult.Failed)
                } else {
                    container.updatePlatform.confirmations.value = confirm
                }
            }
            PackageInstaller.STATUS_SUCCESS -> container.updateManager.onInstallResult(InstallResult.Success)
            PackageInstaller.STATUS_FAILURE_ABORTED -> container.updateManager.onInstallResult(InstallResult.Aborted)
            else -> {
                Log.w(TAG, "Install failed: $status ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
                container.updateManager.onInstallResult(InstallResult.Failed)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun confirmIntent(intent: Intent): Intent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        } else {
            intent.getParcelableExtra(Intent.EXTRA_INTENT)
        }

    private companion object {
        const val TAG = "Update"
    }
}
