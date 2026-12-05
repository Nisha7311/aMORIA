package com.twoverse.app.notify

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.twoverse.app.MainActivity
import com.twoverse.app.R
import com.twoverse.app.TwoVerseApp
import com.twoverse.app.domain.Bills
import com.twoverse.app.domain.Money
import com.twoverse.app.domain.Nudges
import com.twoverse.app.domain.SoundCategory
import com.twoverse.app.domain.Target
import com.twoverse.app.domain.Write
import com.twoverse.app.domain.file
import com.twoverse.app.domain.long
import com.twoverse.app.domain.newId
import com.twoverse.app.domain.patchOf
import com.twoverse.app.domain.stableId
import com.twoverse.app.domain.text
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Notifications whose buttons act without opening the app. */
object ReminderNotifications {
    private const val PAID = "paid"
    private const val LATER = "later"
    private const val DONE = "done"
    private const val SNOOZE_MENU = "menu"
    private const val SNOOZE = "snooze"
    private const val REPLY = "reply"
    private const val REPLY_TEXT = "reply_text"

    private fun idFor(target: Target) = when (target) {
        is Target.Pay -> "pay:${target.bill}:${target.cycle}".hashCode()
        is Target.Nudge -> "nudge:${target.id}:${target.date}".hashCode()
    }

    /** A love reminder is a message from the partner; a bill is a reminder. */
    private fun category(target: Target) = if (target is Target.Nudge) SoundCategory.PARTNER else SoundCategory.REMINDER

    private fun allowed(context: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Shows a reminder once, whether it arrived by push, by sync or from this phone's alarm. */
    suspend fun deliver(app: TwoVerseApp, target: Target, title: String, body: String) {
        val text = Target.text(target)
        val open = app.openCachedSpace()
        val state = app.engine.state.value
        if (open && !Target.stillWanted(state.items, target, Instant.now(), ZoneId.systemDefault())) {
            // An unknown record may simply not have synchronised yet; show it in that case.
            val known = state.items.any { it.id == if (target is Target.Pay) target.bill else (target as Target.Nudge).id }
            if (known) return
        }
        if (target is Target.Nudge && open && target.slot != state.slot) return
        if (!app.settings.enabled(category(target).id) || !allowed(app) || !app.settings.firstTime("act:$text")) return
        show(app, target, title, body, snoozing = false)
        if (target is Target.Nudge && open) {
            app.apply(Nudges.delivered(app.engine.state.value.items, target.id, target.date, target.slot))
        }
    }

    private fun open(context: Context, screen: String, id: Int): PendingIntent = PendingIntent.getActivity(
        context, id,
        Intent(context, MainActivity::class.java).putExtra(MainActivity.TARGET, screen)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun action(context: Context, target: Target, name: String, title: String, body: String, minutes: Int = 0, mutable: Boolean = false): PendingIntent {
        val app = context.applicationContext as TwoVerseApp
        val text = Target.text(target)
        val intent = Intent(context, ReminderActionReceiver::class.java)
            .setData(Uri.parse("amoria://action/$name/$minutes/${Uri.encode(text)}"))
            .putExtra("target", text).putExtra("action", name).putExtra("minutes", minutes)
            .putExtra("title", title).putExtra("body", body)
            // The buttons only work for the account the notification was made for.
            .putExtra("account", app.appearance.lastAccount)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (mutable && Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE
            else if (mutable) 0 else PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context, 0, intent, flags)
    }

    private fun portrait(app: TwoVerseApp, senderSlot: Int): Bitmap? = runCatching {
        val state = app.engine.state.value
        val avatar = state.items.firstOrNull { it.id == stableId("avatar", state.coupleId, senderSlot) && !it.deleted }
        val file = avatar?.file()?.let { app.engine.mediaFile(it.id) }?.takeIf { it.exists() } ?: return null
        val options = BitmapFactory.Options().apply { inSampleSize = 4 }
        val source = BitmapFactory.decodeFile(file.path, options) ?: return null
        val size = minOf(source.width, source.height)
        val round = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        Canvas(round).drawCircle(size / 2f, size / 2f, size / 2f, paint)
        round
    }.getOrNull()

    private fun show(app: TwoVerseApp, target: Target, title: String, body: String, snoozing: Boolean) {
        val id = idFor(target)
        val shown = if (app.settings.hidePreviews) "Open Amoria to see it" else body
        val heading = if (target is Target.Pay) "Amoria ❤️ – Payment Reminder" else "$title · Amoria"
        val builder = NotificationCompat.Builder(app, app.channels.id(category(target)))
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(app.accentColour())
            .setContentTitle(heading)
            .setContentText(shown)
            .setStyle(NotificationCompat.BigTextStyle().bigText(shown))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setOnlyAlertOnce(snoozing)
        when (target) {
            is Target.Pay -> {
                builder.setContentIntent(open(app, "money", id))
                    .addAction(0, "✓ Paid", action(app, target, PAID, title, body))
                    .addAction(0, "Snooze for Later", action(app, target, LATER, title, body))
            }
            is Target.Nudge -> {
                builder.setContentIntent(open(app, "chat", id))
                val sender = app.engine.state.value.items.firstOrNull { it.id == target.id }?.slot
                sender?.let { portrait(app, it) }?.let(builder::setLargeIcon)
                if (snoozing) {
                    listOf(5, 10, 30).forEach { builder.addAction(0, "$it minutes", action(app, target, SNOOZE, title, body, it)) }
                } else {
                    val input = RemoteInput.Builder(REPLY_TEXT).setLabel("Reply…").setChoices(arrayOf("❤️", "Miss you too", "Done 😘")).build()
                    builder.addAction(0, "Mark as Done", action(app, target, DONE, title, body))
                        .addAction(0, "Snooze", action(app, target, SNOOZE_MENU, title, body))
                        .addAction(NotificationCompat.Action.Builder(0, "Reply", action(app, target, REPLY, title, body, mutable = true)).addRemoteInput(input).build())
                }
            }
        }
        app.getSystemService(NotificationManager::class.java).notify(id, builder.build())
    }

    private fun confirm(app: TwoVerseApp, target: Target, title: String, body: String) {
        if (!allowed(app)) return
        app.getSystemService(NotificationManager::class.java).notify(
            idFor(target),
            NotificationCompat.Builder(app, app.channels.id(category(target)))
                .setSmallIcon(R.drawable.ic_notification).setColor(app.accentColour())
                .setContentTitle(title).setContentText(body)
                .setSilent(true).setAutoCancel(true).setTimeoutAfter(15_000)
                .setContentIntent(open(app, if (target is Target.Pay) "money" else "nudges", idFor(target)))
                .build(),
        )
    }

    suspend fun handle(app: TwoVerseApp, intent: Intent) {
        val target = Target.parse(intent.getStringExtra("target").orEmpty()) ?: return
        val name = intent.getStringExtra("action") ?: return
        val title = intent.getStringExtra("title").orEmpty()
        val body = intent.getStringExtra("body").orEmpty()
        val open = app.openCachedSpace()
        if (!open || intent.getStringExtra("account") != app.appearance.lastAccount) {
            confirm(app, target, "Sign in to Amoria", "That reminder belongs to an account that is not signed in here.")
            return
        }
        val items = app.engine.state.value.items
        val mySlot = app.engine.state.value.slot
        val now = System.currentTimeMillis()
        when {
            target is Target.Pay && name == PAID -> {
                val bill = items.firstOrNull { it.id == target.bill }
                val writes = Bills.pay(items, target.bill, target.cycle, mySlot, LocalDateTime.now(), now)
                val label = "${bill?.text("name").orEmpty()} – ${Money.format(bill?.long("amount") ?: 0, app.settings.currency)}"
                when {
                    writes.isNotEmpty() -> {
                        app.apply(writes)
                        confirm(app, target, "Marked as Paid ✓", "$label added to Expenses")
                    }
                    items.any { it.id == Bills.paymentId(target.bill, target.cycle) && !it.deleted } -> confirm(app, target, "Already paid ✓", label)
                    else -> confirm(app, target, "Not recorded", "Open Amoria to check this payment.")
                }
            }
            target is Target.Pay && name == LATER -> {
                val tomorrow = LocalDate.now().plusDays(1)
                val writes = Bills.snooze(items, target.bill, target.cycle, tomorrow, mySlot)
                app.apply(writes)
                val paid = items.any { it.id == Bills.paymentId(target.bill, target.cycle) && !it.deleted }
                confirm(app, target, if (paid) "Already paid ✓" else "Snoozed", if (paid) "Nothing to remind." else "We'll remind you again tomorrow. Still pending.")
            }
            target is Target.Nudge && name == DONE -> {
                app.apply(Nudges.done(items, target.id, target.date, target.slot, now))
                confirm(app, target, "Done ✓", body)
            }
            target is Target.Nudge && name == SNOOZE_MENU -> show(app, target, title, body, snoozing = true)
            target is Target.Nudge && name == SNOOZE -> {
                val minutes = intent.getIntExtra("minutes", 10)
                app.apply(Nudges.snooze(items, target.id, target.date, target.slot, minutes, now))
                confirm(app, target, "Snoozed $minutes minutes", body)
            }
            target is Target.Nudge && name == REPLY -> {
                val reply = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(REPLY_TEXT)?.toString()?.trim().orEmpty()
                if (reply.isNotEmpty()) {
                    app.apply(listOf(Write("message", newId(), patchOf("text" to reply.take(1000), "style" to "normal", "at" to now))))
                    confirm(app, target, "Reply sent 💌", reply)
                }
            }
        }
        // Best effort now; the queued work retries if there is no connection.
        withTimeoutOrNull(7_000) { app.syncAndNotify() }
    }
}

class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as TwoVerseApp
        val pending = goAsync()
        app.scope.launch {
            try {
                withTimeoutOrNull(9_000) { ReminderNotifications.handle(app, intent) }
            } finally {
                pending.finish()
            }
        }
    }
}
