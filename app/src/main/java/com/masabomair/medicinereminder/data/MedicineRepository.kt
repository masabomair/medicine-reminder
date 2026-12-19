package com.masabomair.medicinereminder.data

import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FirebaseFirestore

/**
 * Medicines live in Firestore at users/{uid}/medicines/{id}.
 * Firestore keeps an offline cache, so writes made without internet are
 * saved locally and uploaded later. We don't await writes for that reason.
 */
object MedicineRepository {
    fun collection(uid: String): CollectionReference =
        FirebaseFirestore.getInstance()
            .collection("users").document(uid)
            .collection("medicines")

    fun save(uid: String, medicine: Medicine) {
        val col = collection(uid)
        val doc = if (medicine.id.isBlank()) col.document() else col.document(medicine.id)
        doc.set(medicine.toMap())
    }

    fun delete(uid: String, id: String) {
        collection(uid).document(id).delete()
    }
}
