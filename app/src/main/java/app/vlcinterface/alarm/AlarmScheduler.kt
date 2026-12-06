package app.vlcinterface.alarm

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Alarms are given to Android with setAlarmClock (exact, rings in Doze, shown as the system's next alarm) and set
 * again after a phone restart, a time / time zone change and an app update. A guard alarm checks every 90 s that a
 * ringing alarm is still alive (app killed → started again).
 */
object AlarmScheduler {
    const val ACTION_RING = "app.vlcinterface.alarm.RING"
    const val ACTION_GUARD = "app.vlcinterface.alarm.GUARD"
    const val ACTION_SNOOZE = "app.vlcinterface.alarm.SNOOZE"
    const val ACTION_AWAKE = "app.vlcinterface.alarm.AWAKE"
    const val ACTION_RESHOW = "app.vlcinterface.alarm.RESHOW"
    const val EXTRA_ID = "id"
    const val EXTRA_N = "n"
    const val EXTRA_SNOOZED = "snoozed"
    const val NEXT_ID = 7301
    const val MISSED_ID = 7302
    const val CH_NEXT = "alarm_next_quiet"

    /** Next ring time, or 0 when there is none (a dated single alarm whose date has passed). */
    fun nextTime(a: Alarm, from0: Long = System.currentTimeMillis()): Long {
        // Specific dates: the first one still to come.
        if (a.mode == "dates") return a.dates.mapNotNull { atDate(it, a) }.filter { it > from0 }.minOrNull() ?: 0L
        // Once: on its date, or the next time the clock shows that time.
        if (a.mode == "once") return if (a.date.isNotEmpty()) (atDate(a.date, a)?.takeIf { it > from0 } ?: 0L) else nextTime(a.copy(mode = "weekly", days = 0), from0)
        var from = from0
        // A date: nothing before that day.
        if (a.date.isNotEmpty()) try {
            val d = Calendar.getInstance(Alarms.zone()).apply {
                val p = a.date.split('-').map { it.toInt() }
                set(p[0], p[1] - 1, p[2], 0, 0, 0); set(Calendar.MILLISECOND, 0)
            }
            if (a.days == 0) {
                d.set(Calendar.HOUR_OF_DAY, a.hour); d.set(Calendar.MINUTE, a.minute)
                return if (d.timeInMillis > from0) d.timeInMillis else 0L
            }
            if (d.timeInMillis - 1 > from) from = d.timeInMillis - 1
        } catch (_: Exception) {}
        val c = Calendar.getInstance(Alarms.zone()).apply { timeInMillis = from; set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            set(Calendar.HOUR_OF_DAY, a.hour); set(Calendar.MINUTE, a.minute) }
        if (c.timeInMillis <= from) c.add(Calendar.DAY_OF_YEAR, 1)
        if (a.days != 0) {
            repeat(8) {
                val dow = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7   // Monday = 0
                if (a.days and (1 shl dow) != 0) return c.timeInMillis
                c.add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return c.timeInMillis
    }

    /** The alarm's time on a date "yyyy-MM-dd", in the clock's time zone. */
    fun atDate(d: String, a: Alarm): Long? = try {
        val p = d.split('-').map { it.toInt() }
        Calendar.getInstance(Alarms.zone()).apply { set(p[0], p[1] - 1, p[2], a.hour, a.minute, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    } catch (_: Exception) { null }

    /** After an alarm rang (or was missed): one-time alarms switch off, passed dates drop out. */
    fun afterRing(a: Alarm, now: Long = System.currentTimeMillis()) {
        when (a.mode) {
            "weekly" -> return
            "dates" -> {
                val left = a.dates.filter { (atDate(it, a) ?: 0L) > now + 60_000 }
                Alarms.put(a.copy(dates = left, on = left.isNotEmpty() && a.on, used = if (left.isEmpty()) now else 0L))
            }
            else -> Alarms.put(a.copy(on = false, used = now))     // one-time: into the alarm history
        }
    }

    private fun ringIntent(ctx: Context, id: String, snoozed: Boolean): PendingIntent =
        PendingIntent.getBroadcast(ctx, id.hashCode(), Intent(ctx, AlarmReceiver::class.java).setAction(ACTION_RING)
            .setData(Uri.parse("alarm://$id")).putExtra(EXTRA_ID, id).putExtra(EXTRA_SNOOZED, snoozed),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun showIntent(ctx: Context): PendingIntent = PendingIntent.getActivity(ctx, 7300,
        Intent(ctx, app.vlcinterface.MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)

    // Android 10 / 11: exact alarms need no permission.
    fun canExact(ctx: Context): Boolean = android.os.Build.VERSION.SDK_INT < 31 || ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    private fun setAt(ctx: Context, at: Long, pi: PendingIntent) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        try {
            if (canExact(ctx)) am.setAlarmClock(AlarmManager.AlarmClockInfo(at, showIntent(ctx)), pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } catch (_: Exception) { try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) } catch (_: Exception) {} }
    }

    /** All alarms set again; a missed one (phone off, app updated) rings now or is announced. */
    fun reschedule(ctx: Context, checkMissed: Boolean = false) {
        val now = System.currentTimeMillis()
        val d = Alarms.current
        val am = ctx.getSystemService(AlarmManager::class.java)
        // Alarm system off (Settings): nothing set with Android, no next-alarm notification, no calendar events;
        // the alarms themselves are kept for when it's switched on again.
        if (!d.global.systemOn) {
            for (a in d.alarms) { am.cancel(ringIntent(ctx, a.id, false)); clearSnooze(ctx, a.id); Alarms.setPlanned(a.id, 0) }
            guard(ctx, false)
            ctx.getSystemService(NotificationManager::class.java).cancel(NEXT_ID)
            AlarmCalendar.sync(ctx)
            return
        }
        for (a in d.alarms) {
            if (checkMissed && a.on) {
                val p = Alarms.planned(a.id)
                if (p in 1 until now - 60_000 && Alarms.lastRung(a.id) < p && Alarms.active.isEmpty()) {
                    Alarms.setRung(a.id, now)
                    if (d.global.missed == "ring30" && now - p < 30 * 60_000L) AlarmEngine.startRing(ctx, a.id, false)
                    else missedNote(ctx, a, p)
                    if (a.mode != "weekly") { afterRing(a, now); return }
                }
            }
            // A snooze set earlier keeps its own time.
            if (Alarms.planned(a.id) > now && snoozedUntil(ctx, a.id) > 0) continue
            val t = if (a.on) nextTime(a, now) else 0L
            if (t > 0) { Alarms.setPlanned(a.id, t); setAt(ctx, t, ringIntent(ctx, a.id, false)) }
            else { am.cancel(ringIntent(ctx, a.id, false)); Alarms.setPlanned(a.id, 0) }
        }
        updateNextNote(ctx)
        AlarmCalendar.sync(ctx)
    }

    fun snoozedUntil(ctx: Context, id: String): Long =
        ctx.getSharedPreferences("alarms", Context.MODE_PRIVATE).getLong("snooze_$id", 0).takeIf { it > System.currentTimeMillis() } ?: 0

    fun snooze(ctx: Context, id: String, minutes: Int) {
        val at = System.currentTimeMillis() + minutes * 60_000L
        ctx.getSharedPreferences("alarms", Context.MODE_PRIVATE).edit().putLong("snooze_$id", at).apply()
        Alarms.setPlanned(id, at)
        setAt(ctx, at, ringIntent(ctx, id, true))
        updateNextNote(ctx)
    }

    fun clearSnooze(ctx: Context, id: String) {
        ctx.getSharedPreferences("alarms", Context.MODE_PRIVATE).edit().remove("snooze_$id").apply()
    }

    /** Guard: every 90 s while an alarm rings or is watched. */
    fun guard(ctx: Context, on: Boolean) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(ctx, 7399, Intent(ctx, AlarmReceiver::class.java).setAction(ACTION_GUARD), PendingIntent.FLAG_IMMUTABLE)
        if (!on) { am.cancel(pi); return }
        try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 90_000, pi) }
        catch (_: Exception) { try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 90_000, pi) } catch (_: Exception) {} }
    }

    fun next(): Pair<Alarm, Long>? = Alarms.current.alarms.filter { it.on }.map { it to Alarms.planned(it.id).let { p ->
        if (p > System.currentTimeMillis()) p else nextTime(it) } }.filter { it.second > 0 }.minByOrNull { it.second }

    fun whenText(t: Long): String = SimpleDateFormat("EEE HH:mm", Locale.getDefault()).apply { timeZone = Alarms.zone() }.format(Date(t))

    private fun channel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CH_NEXT) == null) nm.createNotificationChannel(
            NotificationChannel(CH_NEXT, "Next alarm", NotificationManager.IMPORTANCE_LOW).apply { setSound(null, null); enableVibration(false); setShowBadge(false) })
    }

    fun updateNextNote(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val n = next()
        if (!Alarms.current.global.nextInNotif || n == null) { nm.cancel(NEXT_ID); return }
        channel(ctx)
        val (a, t) = n
        nm.notify(NEXT_ID, Notification.Builder(ctx, CH_NEXT).setSmallIcon(app.vlcinterface.R.drawable.ic_stat_cone)
            .setContentTitle("Next alarm: " + whenText(t)).setContentText(a.name.ifEmpty { Alarm.daysText(a.days) })
            .setOngoing(true).setShowWhen(false).setContentIntent(showIntent(ctx)).build())
    }

    private fun missedNote(ctx: Context, a: Alarm, t: Long) {
        channel(ctx)
        ctx.getSystemService(NotificationManager::class.java).notify(MISSED_ID, Notification.Builder(ctx, CH_NEXT)
            .setSmallIcon(app.vlcinterface.R.drawable.ic_stat_cone).setContentTitle("Missed alarm " + whenText(t))
            .setContentText(a.name.ifEmpty { "The phone was off or restarting" }).setAutoCancel(true).build())
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        app.vlcinterface.App.entered("an alarm timer (" + (intent.action?.substringAfterLast('.') ?: "?") + (intent.getStringExtra("id")?.let { " · $it" } ?: "") + ")")
        // The app's start (App.onCreate) has loaded the alarms already.
        when (intent.action) {
            AlarmScheduler.ACTION_RING -> {
                val id = intent.getStringExtra(AlarmScheduler.EXTRA_ID) ?: return
                AlarmScheduler.clearSnooze(ctx, id)
                AlarmEngine.startRing(ctx, id, intent.getBooleanExtra(AlarmScheduler.EXTRA_SNOOZED, false))
            }
            AlarmScheduler.ACTION_GUARD -> AlarmEngine.guardCheck(ctx)
            // The sound and vibration last the chosen time (13:22): the receiver stays alive until they're done.
            ShortAlarms.ACTION -> intent.getStringExtra("id")?.let { id ->
                val pending = try { goAsync() } catch (_: Exception) { null }
                ShortAlarms.fire(ctx, id)
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ try { pending?.finish() } catch (_: Exception) {} },
                    ShortAlarms.sound.value.seconds * 1000L + 500L)
            }
            // The clock's timer (2026-12-06 02:24).
            ClockTimer.ACTION_FIRE -> ClockTimer.fire(ctx)
            ClockTimer.ACTION_STOP -> { ClockTimer.load(ctx); ClockTimer.cancel(ctx) }
            ClockTimer.ACTION_ADD -> { ClockTimer.load(ctx); ClockTimer.add(ctx, intent.getIntExtra("n", 1)) }
            AlarmScheduler.ACTION_SNOOZE -> AlarmEngine.snooze(ctx, intent.getIntExtra(AlarmScheduler.EXTRA_N, 0))
            AlarmScheduler.ACTION_AWAKE -> AlarmEngine.awake(ctx, "notification")
            AlarmScheduler.ACTION_RESHOW -> AlarmEngine.reshow(ctx)
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_LOCKED_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
                AlarmScheduler.reschedule(ctx, checkMissed = true)
                try { ShortAlarms.scheduleAll(ctx) } catch (_: Exception) {}
                try { ClockTimer.load(ctx); ClockTimer.rearm(ctx) } catch (_: Exception) {}
                if (Alarms.active.isNotEmpty()) AlarmEngine.guardCheck(ctx)
                // Only to set the alarms again (phone restarted, app updated): closed again at once (2026-11-29 19:30).
                if (Alarms.active.isEmpty() && !ClockTimer.run.value.active) TimeChangeReceiver.closeIfIdle(this)
            }
        }
    }
}

/**
 * The phone's time or time zone changed (2026-11-29 19:28: on Android 12 the app was started again after Exit when the
 * connection went from Wi-Fi to mobile data — the mobile network sets the time / zone and Android tells every app that
 * listens). Alarms are set again for the new time. After Exit it's switched off when no alarm needs it (no alarm on,
 * no short alarm on); a start by it with nothing else to do closes the app again at once.
 */
class TimeChangeReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val fresh = android.os.SystemClock.uptimeMillis() - android.os.Process.getStartUptimeMillis() < 5_000
        app.vlcinterface.App.entered("the phone's time / time zone changed (" + (intent.action?.substringAfterLast('.') ?: "?") + ")")
        try { AlarmScheduler.reschedule(ctx, checkMissed = false) } catch (_: Exception) {}
        try { ShortAlarms.scheduleAll(ctx) } catch (_: Exception) {}
        // Started only for this (nothing open, nothing playing): closed again right away.
        if (fresh) closeIfIdle(this)
    }

    companion object {
        /**
         * A start only to set the alarms again (time change, phone restart, app update) with nothing open or playing and
         * no alarm ringing: the app closes again after 1.5 s (2026-11-29 19:28 / 19:30).
         */
        fun closeIfIdle(r: BroadcastReceiver) {
            val fresh = android.os.SystemClock.uptimeMillis() - android.os.Process.getStartUptimeMillis() < 5_000
            if (!fresh || app.vlcinterface.MainActivity.instance != null || app.vlcinterface.App.instance.player.state.value.item != null) return
            val pending = try { r.goAsync() } catch (_: Exception) { null }
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                try { pending?.finish() } catch (_: Exception) {}
                if (app.vlcinterface.MainActivity.instance == null && app.vlcinterface.App.instance.player.state.value.item == null && Alarms.active.isEmpty() && !ClockTimer.run.value.ringing)
                    android.os.Process.killProcess(android.os.Process.myPid())
            }, 1_500)
        }

        /** An alarm or short alarm is on: Android may start the app at its time (and after a restart / time change). */
        fun alarmsNeeded(ctx: Context): Boolean = try {
            val d = Alarms.current
            if (ShortAlarms.list.value.isEmpty()) ShortAlarms.load(ctx)
            (d.global.systemOn && d.alarms.any { it.on }) || ShortAlarms.list.value.any { it.on } || Alarms.active.isNotEmpty() ||
                ClockTimer.run.value.active
        } catch (_: Exception) { true }

        /**
         * Exit (2026-11-29 19:30): after it only "Open with" a file, or opening the app, starts it — and alarms, when one is on.
         * With no alarm on, the alarm parts are switched off for Android too (the time listener, the alarm timers' receiver,
         * the alarm service); App.onCreate switches everything on again.
         */
        fun onExit(ctx: Context) {
            if (alarmsNeeded(ctx)) return
            for (c in listOf(TimeChangeReceiver::class.java, AlarmReceiver::class.java, AlarmService::class.java)) enable(ctx, c, false)
        }
        fun enable(ctx: Context, c: Class<*>, on: Boolean) = try {
            ctx.packageManager.setComponentEnabledSetting(android.content.ComponentName(ctx, c),
                if (on) android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DEFAULT else android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                android.content.pm.PackageManager.DONT_KILL_APP)
        } catch (_: Exception) {}
        fun set(ctx: Context, on: Boolean) {
            for (c in listOf(TimeChangeReceiver::class.java, AlarmReceiver::class.java, AlarmService::class.java)) enable(ctx, c, on)
        }
    }
}
