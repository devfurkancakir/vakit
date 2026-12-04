package com.vakit.app

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import java.time.LocalDate

/**
 * Vakitleri internetten indirir. Yalnızca önbellekte 7 günden az veri kaldığında, ağ varken
 * çalışır (pratikte ayda ~1 kez). Hata olursa JobScheduler geri çekilerek yeniden dener.
 */
class FetchJob : JobService() {

    override fun onStartJob(params: JobParameters): Boolean {
        Thread {
            val ok = runCatching { refresh(applicationContext) }.isSuccess
            jobFinished(params, !ok)
        }.start()
        return true
    }

    override fun onStopJob(params: JobParameters) = true

    companion object {
        private const val JOB_ID = 1
        private const val MIN_DAYS_LEFT = 7L
        private const val MIN_GAP_MS = 6 * 60 * 60 * 1000L

        /** Ağ çağrısı yapar: ana thread'den çağırmayın. */
        fun refresh(context: Context) {
            val store = Store(context)
            val place = store.place() ?: return
            store.saveTimes(Diyanet.times(place.districtId), LocalDate.now())
            PrayerUpdater.updateAll(context)
        }

        fun scheduleIfNeeded(context: Context, store: Store, today: LocalDate) {
            val last = store.lastDate()
            if (last != null && last.isAfter(today.plusDays(MIN_DAYS_LEFT))) return
            // API aynı aralığı döndürse bile günde birkaç kez indirmeye çalışmasın.
            if (last != null && !last.isBefore(today) &&
                System.currentTimeMillis() - store.lastFetchMillis < MIN_GAP_MS
            ) return
            schedule(context)
        }

        fun schedule(context: Context) {
            val js = context.getSystemService(JobScheduler::class.java)
            if (js.getPendingJob(JOB_ID) != null) return
            js.schedule(
                JobInfo.Builder(JOB_ID, ComponentName(context, FetchJob::class.java))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true)
                    .build(),
            )
        }
    }
}
