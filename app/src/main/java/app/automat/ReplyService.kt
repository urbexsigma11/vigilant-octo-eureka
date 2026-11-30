package app.automat

import android.app.Notification
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class ReplyService : NotificationListenerService() {

    private val last = HashMap<String, Long>()

    companion object {
        val TARGETS = setOf(
            "com.whatsapp", "com.whatsapp.w4b",
            "org.thoughtcrime.securesms",          // Signal
            "org.telegram.messenger",
            "com.facebook.orca",
            "com.instagram.android",
            "com.google.android.apps.messaging"
        )
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val cfg = getSharedPreferences("cfg", MODE_PRIVATE)
        if (!cfg.getBoolean("on", false)) return
        if (sbn.packageName !in TARGETS) return
        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val title = n.extras.getString(Notification.EXTRA_TITLE) ?: return
        val key = sbn.packageName + "|" + title
        val now = System.currentTimeMillis()
        val cooldown = cfg.getInt("cd", 10) * 60_000L
        if (now - (last[key] ?: 0L) < cooldown) return

        val action = n.actions?.firstOrNull { it.remoteInputs?.isNotEmpty() == true } ?: return
        val inputs = action.remoteInputs
        val text = cfg.getString("text", "Oddzwonię później.") ?: return

        last[key] = now   // przed wysłaniem, żeby uniknąć pętli
        val data = Bundle().apply { putCharSequence(inputs[0].resultKey, text) }
        val intent = Intent()
        RemoteInput.addResultsToIntent(inputs, intent, data)
        try {
            action.actionIntent.send(this, 0, intent)
        } catch (e: Exception) {
            last.remove(key)
        }
    }
}
