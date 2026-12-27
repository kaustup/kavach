package com.example.guard

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.example.MainActivity
import com.example.data.PhoneScore
import com.example.data.Records
import com.example.data.SettingsStore
import com.example.data.T
import com.example.data.ne
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.launch

// Runs the real phone check and writes the score down.
suspend fun scanPhone(context: Context): List<Finding> = PhoneCheck.run(context).also { found ->
    Health.phone(found).percent?.let { Records.get(context).add(PhoneScore(System.currentTimeMillis(), it, found.count(Finding::bad))) }
}

// Once a week, if the person wants it: checks the phone and says how it stands.
class WeeklyCheck : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onStartJob(job: JobParameters): Boolean {
        scope.launch {
            runCatching {
                val found = scanPhone(this@WeeklyCheck)
                val percent = Health.phone(found).percent ?: return@runCatching
                val fixes = found.count(Finding::bad)
                val lang = SettingsStore.get(this@WeeklyCheck).now.lang
                Alerts.show(
                    this@WeeklyCheck, 80, T("Phone Check: $percent%", "फोन जाँच: ${percent.ne}%")[lang],
                    (if (fixes == 0) T("All fine this week.", "यो हप्ता सबै ठीक।") else if (fixes == 1) T("1 thing to fix.", "१ कुरा मिलाउनुहोस्।") else T("$fixes things to fix.", "${fixes.ne} कुरा मिलाउनुहोस्।"))[lang], MainActivity.open(this@WeeklyCheck, "phone"),
                )
            }
            jobFinished(job, false)
        }
        return true
    }

    override fun onStopJob(job: JobParameters): Boolean {
        scope.coroutineContext.cancelChildren()
        return false
    }

    companion object {
        private const val WEEK = 7 * 86_400_000L

        fun sync(context: Context) {
            val jobs = context.getSystemService(JobScheduler::class.java)
            if (!SettingsStore.get(context).now.weekly) return jobs.cancel(9)
            if (jobs.getPendingJob(9) == null) jobs.schedule(JobInfo.Builder(9, ComponentName(context, WeeklyCheck::class.java)).setPeriodic(WEEK).setPersisted(true).build())
        }
    }
}
