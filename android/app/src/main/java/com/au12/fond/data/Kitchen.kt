package com.au12.fond.data

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.au12.fond.R
import com.au12.fond.ui.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer

/**
 * What you've ticked off while cooking, per recipe, so a screen lock or a restart never loses your
 * place, and any ingredient swapped for today. Forgotten after a day, as on the web.
 */
@Serializable
data class CookState(
    val ing: Set<Int> = emptySet(),
    val steps: Set<Int> = emptySet(),
    val scale: Double = 1.0,
    /** Ingredients swapped for today: the line as written → the swap's id, worked out by the shared core. */
    val swaps: Map<String, String> = emptyMap(),
    val at: Long = System.currentTimeMillis(),
)

class CookProgress(context: Context) {
    private val prefs = context.getSharedPreferences("cook", Context.MODE_PRIVATE)

    fun get(id: Long): CookState {
        val saved = prefs.getString("r$id", null)?.let { runCatching { json.decodeFromString(CookState.serializer(), it) }.getOrNull() }
        return if (saved != null && System.currentTimeMillis() - saved.at < 24 * 3600 * 1000) saved else CookState()
    }

    fun put(id: Long, s: CookState) {
        prefs.edit().putString("r$id", json.encodeToString(CookState.serializer(), s.copy(at = System.currentTimeMillis()))).apply()
    }
}

@Serializable
data class CookTimer(
    val id: String,
    val label: String,
    val recipeId: Long,
    val recipeTitle: String,
    val step: Int,
    val total: Int,
    /** When it rings, while running; null while paused. */
    val endsAt: Long? = null,
    /** Seconds left, while paused. */
    val pausedLeft: Int = 0,
) {
    fun left(now: Long = System.currentTimeMillis()): Int = if (endsAt != null) ((endsAt - now + 999) / 1000).toInt().coerceAtLeast(0) else pausedLeft
    fun done(now: Long = System.currentTimeMillis()) = endsAt != null && endsAt <= now
    val running get() = endsAt != null
}

/**
 * Cooking timers. Each running timer has an alarm with the system, so it rings on time with the
 * screen off or the app closed, and they're kept on disk so they survive the app being stopped.
 */
class Timers(private val context: Context) {
    private val prefs = context.getSharedPreferences("timers", Context.MODE_PRIVATE)
    private val list = ListSerializer(CookTimer.serializer())
    private val _all = MutableStateFlow(load())
    val all = _all.asStateFlow()

    private fun load(): List<CookTimer> = prefs.getString("all", null)?.let { runCatching { json.decodeFromString(list, it) }.getOrNull() } ?: emptyList()
    private fun save(next: List<CookTimer>) {
        _all.value = next
        prefs.edit().putString("all", json.encodeToString(list, next)).apply()
    }

    fun find(recipeId: Long, step: Int, label: String) = _all.value.firstOrNull { it.recipeId == recipeId && it.step == step && it.label == label }

    fun start(label: String, recipeId: Long, recipeTitle: String, step: Int, seconds: Int) {
        val t = CookTimer("${recipeId}-$step-${System.nanoTime()}", label, recipeId, recipeTitle, step, seconds, System.currentTimeMillis() + seconds * 1000L)
        save(_all.value + t)
        schedule(t)
    }

    fun toggle(id: String) {
        val now = System.currentTimeMillis()
        save(_all.value.map {
            if (it.id != id) it
            else if (it.running) it.copy(endsAt = null, pausedLeft = it.left(now)).also { cancel(it) }
            else it.copy(endsAt = now + it.pausedLeft * 1000L).also { t -> schedule(t) }
        })
    }

    fun addMinute(id: String) {
        val now = System.currentTimeMillis()
        save(_all.value.map {
            if (it.id != id) it
            else if (it.running) it.copy(endsAt = maxOf(it.endsAt!!, now) + 60_000, total = it.total + 60).also { t -> schedule(t) }
            else it.copy(pausedLeft = it.pausedLeft + 60, total = it.total + 60)
        })
    }

    fun remove(id: String) {
        _all.value.firstOrNull { it.id == id }?.let { cancel(it) }
        save(_all.value.filter { it.id != id })
        context.getSystemService(NotificationManager::class.java)?.cancel(id.hashCode())
    }

    private fun pending(t: CookTimer): PendingIntent {
        val i = Intent(context, TimerReceiver::class.java).putExtra("id", t.id).putExtra("label", t.label).putExtra("title", t.recipeTitle).putExtra("recipe", t.recipeId)
        return PendingIntent.getBroadcast(context, t.id.hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun schedule(t: CookTimer) {
        val at = t.endsAt ?: return
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(t))
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(t))
    }

    private fun cancel(t: CookTimer) {
        context.getSystemService(AlarmManager::class.java)?.cancel(pending(t))
    }

    companion object {
        const val CHANNEL = "timers"

        fun channel(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL) != null) return
            val ch = NotificationChannel(CHANNEL, context.getString(R.string.timers_channel), NotificationManager.IMPORTANCE_HIGH).apply {
                description = context.getString(R.string.timers_channel_about)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 400, 200, 400, 200, 400)
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                )
            }
            nm.createNotificationChannel(ch)
        }
    }
}

/** Rings a finished timer. */
class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Timers.channel(context)
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val id = intent.getStringExtra("id") ?: return
        val open = PendingIntent.getActivity(
            context, id.hashCode(),
            Intent(context, MainActivity::class.java).putExtra("recipe", intent.getLongExtra("recipe", 0)).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, Timers.CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("${intent.getStringExtra("label")?.replaceFirstChar { it.uppercase() }} is up")
            .setContentText(intent.getStringExtra("title"))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        context.getSystemService(NotificationManager::class.java)?.notify(id.hashCode(), n)
    }
}
