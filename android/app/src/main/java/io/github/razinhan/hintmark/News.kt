package io.github.razinhan.hintmark

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlin.concurrent.thread

fun youTubeLink(id: String): Intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$id")).setPackage(SubsService.YOUTUBE)

/** Tells you about new videos of your channels and about finished subs. Phones let a job like this run late, sometimes by hours,
 *  so SubsService also looks when you unlock the phone. */
class News : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        thread {
            look(this)
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters) = true

    companion object {
        private const val CHANNEL = "news"
        @Volatile var every = 30 * 60_000L // milliseconds

        fun wanted(context: Context) = settings(context).getBoolean("tell", true)
        fun allowed(context: Context) = context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

        /** Slow, so never use it from the screen's own thread. */
        fun look(context: Context) {
            Library.open(context)
            Channels.open(context)
            if (!wanted(context) || Channels.all.isEmpty() || System.currentTimeMillis() - settings(context).getLong("looked", 0) in 0 until every) return
            runCatching { Channels.look(context) } // YouTube's feed is often away for a while. The next look finds the same videos
            tell(context)
        }

        fun plan(context: Context) {
            val jobs = context.getSystemService(JobScheduler::class.java)
            if (!wanted(context) || Channels.all.isEmpty()) return jobs.cancel(1)
            if (jobs.getPendingJob(1) == null) jobs.schedule(JobInfo.Builder(1, ComponentName(context, News::class.java))
                .setPeriodic(60 * 60_000L).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build())
        }

        /** While the app is open you can see the list yourself, so then nothing is shown. */
        @Synchronized fun tell(context: Context, show: Boolean = true) {
            val known = settings(context).getStringSet("known", null)
            settings(context).edit().putStringSet("known", Library.videos.mapNotNull(::news).toSet()).apply()
            if (known == null || !show || !wanted(context)) return
            for (video in Library.videos.filter { news(it).let { word -> word != null && word !in known } }) {
                val title = when (video.status) { "ready" -> "Subs are ready"; "new" -> "New from ${video.channel}"; "incomplete" -> "Some subs are missing"; else -> "Making subs stopped" }
                val text = listOf(if (video.status == "ready") "" else video.message, Library.name(video)).filter { it.isNotEmpty() }.joinToString("\n")
                notify(context, video.id.hashCode(), title, text, if (video.status == "ready" || video.status == "new") youTubeLink(video.id) else Intent(context, MainActivity::class.java))
            }
        }

        fun notify(context: Context, number: Int, title: String, text: String, next: Intent) {
            val notices = context.getSystemService(NotificationManager::class.java)
            notices.createNotificationChannel(NotificationChannel(CHANNEL, "New videos and subs", NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(context, number, next, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            notices.notify(number, Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.logo_small).setContentTitle(title).setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text)).setContentIntent(open).setAutoCancel(true).build())
        }
    }
}
