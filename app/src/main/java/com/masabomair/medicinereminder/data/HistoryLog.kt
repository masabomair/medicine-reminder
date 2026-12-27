package com.masabomair.medicinereminder.data

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.masabomair.medicinereminder.alarm.AlarmScheduler
import com.masabomair.medicinereminder.alarm.DoseRules
import com.masabomair.medicinereminder.alarm.Notifier
import com.masabomair.medicinereminder.alarm.PendingReminders
import com.masabomair.medicinereminder.alarm.Reminder
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

/** One thing that happened to a dose: taken, snoozed, skipped or missed. */
data class HistoryEntry(
    val id: String,
    val medId: String,
    val name: String,
    val dosage: String,
    /** Reminder time of day, "HH:mm". */
    val scheduledTime: String,
    /** Day the dose was due, "yyyy-MM-dd". */
    val date: String,
    val action: String,
    /** When it happened, epoch millis. */
    val at: Long,
    /** Account the entry belongs to; only uploaded to that account. */
    val uid: String = "",
) {
    fun toMap(): Map<String, Any> = mapOf(
        "medId" to medId, "name" to name, "dosage" to dosage,
        "scheduledTime" to scheduledTime, "date" to date,
        "action" to action, "at" to at,
    )

    fun toJson(): JSONObject = JSONObject(toMap()).put("id", id).put("uid", uid)

    companion object {
        fun fromJson(o: JSONObject) = HistoryEntry(
            o.getString("id"), o.optString("medId"), o.optString("name"),
            o.optString("dosage"), o.optString("scheduledTime"), o.optString("date"),
            o.optString("action"), o.optLong("at"), o.optString("uid"),
        )

        fun fromDoc(d: DocumentSnapshot) = HistoryEntry(
            id = d.id,
            medId = d.getString("medId") ?: "",
            name = d.getString("name") ?: "",
            dosage = d.getString("dosage") ?: "",
            scheduledTime = d.getString("scheduledTime") ?: "",
            date = d.getString("date") ?: "",
            action = d.getString("action") ?: "",
            at = d.getLong("at") ?: 0L,
        )
    }
}

/**
 * Saves dose history to Firestore at users/{uid}/history/{id}.
 * Entries go to a small on-phone outbox first, so nothing is lost if the
 * phone is offline or the app is closed before the upload finishes.
 */
object HistoryLog {
    const val TAKEN = "taken"
    const val SNOOZED = "snoozed"
    const val MISSED = "missed"
    const val SKIPPED = "skipped"

    private const val PREFS = "history_outbox"
    private const val KEY = "items"

    fun collection(uid: String) = FirebaseFirestore.getInstance()
        .collection("users").document(uid).collection("history")

    fun record(context: Context, r: Reminder, action: String) {
        if (r.medId == AlarmScheduler.TEST_ID) return
        if (FirebaseApp.getApps(context).isEmpty()) return
        // Reminders only exist while someone is signed in; record for that account.
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val due = DoseRules.lastDue(r.time, if (r.firedAt > 0) r.firedAt else now, zone)
        val date = Instant.ofEpochMilli(due).atZone(zone).toLocalDate().toString()
        val entry = HistoryEntry(
            // Taken, Skipped and Missed share one id per dose, so a late answer replaces "Missed".
            id = if (action == SNOOZED) UUID.randomUUID().toString()
            else "${r.medId}_${date}_${r.time.replace(":", "")}",
            medId = r.medId,
            name = r.name,
            dosage = r.dosage,
            scheduledTime = r.time,
            date = date,
            action = action,
            at = if (action == MISSED) due else now,
            uid = uid,
        )
        synchronized(this) { save(context, load(context).filterNot { it.id == entry.id } + entry) }
        flush(context)
    }

    /** Upload anything waiting in the outbox. Safe to call often. */
    fun flush(context: Context) {
        if (FirebaseApp.getApps(context).isEmpty()) return
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        val app = context.applicationContext
        // Never upload one person's entries into another person's account.
        load(app).filter { it.uid == uid }.forEach { entry ->
            val doc = collection(uid).document(entry.id)
            if (entry.action == MISSED) {
                // Never overwrite an answer, e.g. "Taken" tapped on another phone.
                FirebaseFirestore.getInstance().runTransaction { tx ->
                    val existing = tx.get(doc)
                    if (!existing.exists()) tx.set(doc, entry.toMap())
                    existing.getString("action") in listOf(TAKEN, SKIPPED)
                }.addOnSuccessListener { alreadyAnswered ->
                    uploaded(app, entry)
                    if (alreadyAnswered) {
                        PendingReminders.all(app)
                            .filter { it.missed && it.firedAt == entry.at && it.medId == entry.medId }
                            .forEach {
                                Notifier.dismiss(app, it)
                                PendingReminders.remove(app, it)
                            }
                    }
                }
            } else {
                doc.set(entry.toMap()).addOnSuccessListener { uploaded(app, entry) }
            }
        }
    }

    private fun uploaded(context: Context, entry: HistoryEntry) {
        synchronized(this) { save(context, load(context).filterNot { it == entry }) }
    }

    /** Called on sign-out: drop anything not yet uploaded for that account. */
    fun clearFor(context: Context, uid: String) {
        synchronized(this) { save(context, load(context).filterNot { it.uid == uid }) }
    }

    private fun load(context: Context): List<HistoryEntry> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { HistoryEntry.fromJson(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())
    }

    private fun save(context: Context, list: List<HistoryEntry>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, arr.toString()).commit()
    }
}
