package app.mymultiverse.ammo.data.platform

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.util.Log
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.UpdateAvailability
import java.lang.ref.WeakReference

/**
 * Google Play In-App Updates, IMMEDIATE (forced) flow, for Play-installed builds.
 *
 * Whenever Play has a newer version for the user's track, Play shows its full-screen update
 * UI and the app is unusable until the update installs. The check runs every time the host
 * activity resumes, so dismissing the Play screen, or returning from an interrupted update,
 * starts the flow again. Builds not installed from Play get no update info and this is a
 * silent no-op.
 *
 * [install] must run from `MainActivity.onCreate`, before the activity resumes: lifecycle
 * callbacks do not replay past events, so registering later would miss the resumed activity.
 */
object PlayInAppUpdater {
    private const val TAG = "AppUpdate"

    private var manager: AppUpdateManager? = null
    private var resumed = WeakReference<Activity>(null)

    fun install(application: Application) {
        if (manager != null) return
        manager = AppUpdateManagerFactory.create(application)
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) {
                resumed = WeakReference(activity)
                checkForUpdate()
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    /** False when [install] has not run, so the caller can fall back to the store page. */
    fun checkForUpdate(): Boolean {
        val updateManager = manager ?: return false
        val activity = resumed.get() ?: return true // the next resume runs the check
        updateManager.appUpdateInfo
            .addOnSuccessListener { info ->
                val inProgress =
                    info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS
                val available =
                    info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE &&
                        info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)
                if (inProgress || available) {
                    // For an update already in progress this resumes it, as Play requires.
                    updateManager.startUpdateFlow(
                        info,
                        activity,
                        AppUpdateOptions.newBuilder(AppUpdateType.IMMEDIATE).build(),
                    )
                }
            }
            .addOnFailureListener { e -> Log.w(TAG, "Play update check failed", e) }
        return true
    }
}
