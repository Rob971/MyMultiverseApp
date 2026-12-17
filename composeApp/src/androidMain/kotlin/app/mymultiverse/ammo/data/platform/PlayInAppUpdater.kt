package app.mymultiverse.ammo.data.platform

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.util.Log
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import java.lang.ref.WeakReference

/**
 * Google Play In-App Updates, flexible flow, for Play-installed builds.
 *
 * Play compares this build's versionCode with the newest one published to the user's
 * track and, if newer, shows its own "update available" prompt and downloads in the
 * background. We then finish the install when the app goes to the background, so the
 * user is never restarted mid-task. Builds not installed from Play get no update info
 * and this is a silent no-op.
 *
 * [install] must run from `MainActivity.onCreate`, before the activity resumes: lifecycle
 * callbacks do not replay past events, so registering later would miss the resumed activity.
 */
object PlayInAppUpdater {
    private const val TAG = "AppUpdate"

    private var manager: AppUpdateManager? = null
    private var resumed = WeakReference<Activity>(null)
    private var checkWhenResumed = false
    private var installWhenBackgrounded = false

    fun install(application: Application) {
        if (manager != null) return
        val created = AppUpdateManagerFactory.create(application)
        manager = created
        created.registerListener(InstallStateUpdatedListener { state ->
            if (state.installStatus() == InstallStatus.DOWNLOADED) installWhenBackgrounded = true
        })
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) {
                resumed = WeakReference(activity)
                if (checkWhenResumed) {
                    checkWhenResumed = false
                    checkForUpdate()
                }
            }

            override fun onActivityStopped(activity: Activity) {
                if (installWhenBackgrounded && resumed.get() === activity) {
                    installWhenBackgrounded = false
                    created.completeUpdate()
                }
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    /** False when [install] has not run, so the caller can fall back to the store page. */
    fun checkForUpdate(): Boolean {
        val updateManager = manager ?: return false
        val activity = resumed.get()
        if (activity == null) {
            checkWhenResumed = true
            return true
        }
        updateManager.appUpdateInfo
            .addOnSuccessListener { info ->
                if (info.installStatus() == InstallStatus.DOWNLOADED) {
                    // Downloaded in an earlier session but never installed.
                    installWhenBackgrounded = true
                } else if (info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE &&
                    info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)
                ) {
                    updateManager.startUpdateFlow(
                        info,
                        activity,
                        AppUpdateOptions.newBuilder(AppUpdateType.FLEXIBLE).build(),
                    )
                }
            }
            .addOnFailureListener { e -> Log.w(TAG, "Play update check failed", e) }
        return true
    }
}
