package name.bhw.kvaesitso.rooms

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import kotlin.concurrent.thread

/**
 * Refreshes the room list. It is a job because a search query is over in milliseconds, after which
 * Android may cut the process's network or freeze it. Nothing runs periodically: only a search
 * that finds the list stale schedules it.
 */
class RefreshService : JobService() {

    override fun onStartJob(params: JobParameters): Boolean {
        thread {
            try {
                RoomStore.get(this).refresh()
            } catch (e: Exception) {
                Log.w("ElementXRooms", "Cannot refresh the room list", e)
            }
            // No retry: the next search asks again.
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters) = false

    companion object {
        private const val ID = 1

        fun schedule(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            // Scheduling an ID again would stop the job already running under it.
            if (scheduler.getPendingJob(ID) != null) return
            val job = JobInfo.Builder(ID, ComponentName(context, RefreshService::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            if (scheduler.schedule(job.setExpedited(true).build()) != JobScheduler.RESULT_SUCCESS) {
                scheduler.schedule(job.setExpedited(false).build())
            }
        }
    }
}
