package com.masabomair.medicinereminder.data

import com.google.firebase.firestore.DocumentSnapshot

/** A medicine with one or more daily reminder times ("HH:mm", 24h). */
data class Medicine(
    val id: String = "",
    val name: String = "",
    val dosage: String = "",
    val note: String = "",
    val times: List<String> = emptyList(),
    val enabled: Boolean = true,
) {
    fun toMap(): Map<String, Any> = mapOf(
        "name" to name,
        "dosage" to dosage,
        "note" to note,
        "times" to times,
        "enabled" to enabled,
    )

    companion object {
        fun fromDoc(doc: DocumentSnapshot) = Medicine(
            id = doc.id,
            name = doc.getString("name") ?: "",
            dosage = doc.getString("dosage") ?: "",
            note = doc.getString("note") ?: "",
            times = (doc.get("times") as? List<*>)?.filterIsInstance<String>()?.sorted() ?: emptyList(),
            enabled = doc.getBoolean("enabled") ?: true,
        )
    }
}
