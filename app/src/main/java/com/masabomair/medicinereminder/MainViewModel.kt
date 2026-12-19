package com.masabomair.medicinereminder

import android.app.Activity
import android.app.Application
import android.app.DownloadManager
import android.net.Uri
import android.os.Environment
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.masabomair.medicinereminder.data.HistoryEntry
import com.masabomair.medicinereminder.data.HistoryLog
import com.masabomair.medicinereminder.alarm.AlarmScheduler
import com.masabomair.medicinereminder.data.Medicine
import com.masabomair.medicinereminder.data.MedicineRepository
import com.masabomair.medicinereminder.update.AppRelease
import com.masabomair.medicinereminder.update.Updater
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlinx.coroutines.tasks.await

class MainViewModel(app: Application) : AndroidViewModel(app) {

    /** False when the APK was built without google-services.json. */
    val firebaseReady: Boolean = FirebaseApp.getApps(app).isNotEmpty()

    var user by mutableStateOf<FirebaseUser?>(null); private set
    var medicines by mutableStateOf<List<Medicine>>(emptyList()); private set
    var loading by mutableStateOf(true); private set
    var error by mutableStateOf<String?>(null); private set

    var signingIn by mutableStateOf(false); private set
    var signInError by mutableStateOf<String?>(null); private set

    /** Editor state lives here so it survives screen rotation. */
    var editorOpen by mutableStateOf(false); private set
    var editing by mutableStateOf<Medicine?>(null); private set

    // ---- History screen state
    var historyOpen by mutableStateOf(false); private set
    var historyFilter by mutableStateOf<String?>(null)
    var history by mutableStateOf<List<HistoryEntry>>(emptyList()); private set
    var historyLoading by mutableStateOf(false); private set
    var historyError by mutableStateOf<String?>(null); private set
    private var historyListener: ListenerRegistration? = null

    private var listener: ListenerRegistration? = null
    private val authListener = FirebaseAuth.AuthStateListener { auth ->
        val u = auth.currentUser
        if (u?.uid != user?.uid) {
            user = u
            listen(u)
        }
    }

    // ---- In-app update state
    var update by mutableStateOf<AppRelease?>(null); private set
    var updateDialog by mutableStateOf(false); private set
    var updateProgress by mutableStateOf<Float?>(null); private set
    var updateFile by mutableStateOf<File?>(null); private set
    var updateMessage by mutableStateOf<String?>(null); private set

    init {
        checkForUpdate(manual = false)
        if (firebaseReady) {
            user = FirebaseAuth.getInstance().currentUser
            listen(user)
            FirebaseAuth.getInstance().addAuthStateListener(authListener)
        }
    }

    private fun listen(u: FirebaseUser?) {
        listener?.remove()
        listener = null
        if (u == null) {
            medicines = emptyList()
            return
        }
        loading = true
        HistoryLog.flush(getApplication())
        listener = MedicineRepository.collection(u.uid).addSnapshotListener { snap, e ->
            if (e != null) {
                error = e.message
                loading = false
                return@addSnapshotListener
            }
            val list = snap?.documents?.map(Medicine::fromDoc)
                ?.sortedBy { it.name.lowercase() } ?: emptyList()
            medicines = list
            loading = false
            error = null
            AlarmScheduler.sync(getApplication(), list)
        }
    }

    fun signIn(activity: Activity) {
        val app = getApplication<Application>()
        val resId = app.resources.getIdentifier("default_web_client_id", "string", app.packageName)
        if (resId == 0) {
            signInError = "Google sign-in is not enabled in Firebase yet."
            return
        }
        val webClientId = app.getString(resId)
        signingIn = true
        signInError = null
        viewModelScope.launch {
            try {
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(GetSignInWithGoogleOption.Builder(webClientId).build())
                    .build()
                val result = CredentialManager.create(activity).getCredential(activity, request)
                val cred = result.credential
                if (cred is CustomCredential &&
                    cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    val idToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    FirebaseAuth.getInstance()
                        .signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))
                        .await()
                } else {
                    signInError = "Unexpected sign-in response. Please try again."
                }
            } catch (e: GetCredentialCancellationException) {
                // User closed the dialog; nothing to show.
            } catch (e: NoCredentialException) {
                signInError = "No Google account found on this phone."
            } catch (e: Exception) {
                signInError = e.message ?: "Sign-in failed. Please try again."
            } finally {
                signingIn = false
            }
        }
    }

    fun signOut(activity: Activity) {
        val app = getApplication<Application>()
        AlarmScheduler.cancelAll(app)
        com.masabomair.medicinereminder.alarm.PendingReminders.clearAll(app)
        user?.uid?.let { uid ->
            // Try one last upload, then forget this account's leftovers on the phone.
            HistoryLog.flush(app)
            HistoryLog.clearFor(app, uid)
        }
        closeHistory()
        history = emptyList()
        FirebaseAuth.getInstance().signOut()
        viewModelScope.launch {
            runCatching {
                CredentialManager.create(activity).clearCredentialState(ClearCredentialStateRequest())
            }
        }
    }

    fun openHistory(medId: String?) {
        val uid = user?.uid ?: return
        historyFilter = medId
        historyOpen = true
        editorOpen = false
        editing = null
        HistoryLog.flush(getApplication())
        historyListener?.remove()
        historyLoading = true
        historyListener = HistoryLog.collection(uid)
            .orderBy("at", Query.Direction.DESCENDING)
            .limit(1000)
            .addSnapshotListener { snap, e ->
                historyLoading = false
                if (e != null) {
                    historyError = e.message
                    return@addSnapshotListener
                }
                historyError = null
                history = snap?.documents?.map(HistoryEntry::fromDoc) ?: emptyList()
            }
    }

    fun closeHistory() {
        historyOpen = false
        historyListener?.remove()
        historyListener = null
    }

    fun openEditor(medicine: Medicine?) {
        editing = medicine
        editorOpen = true
    }

    fun closeEditor() {
        editorOpen = false
        editing = null
    }

    fun save(medicine: Medicine) {
        val uid = user?.uid ?: return
        MedicineRepository.save(uid, medicine)
    }

    fun delete(medicine: Medicine) {
        val uid = user?.uid ?: return
        MedicineRepository.delete(uid, medicine.id)
    }

    fun checkForUpdate(manual: Boolean) {
        viewModelScope.launch {
            val result = runCatching { Updater.check() }
            val release = result.getOrNull()
            when {
                release != null -> {
                    update = release
                    updateMessage = null
                    updateDialog = true
                }
                manual && result.isFailure -> {
                    updateMessage = "Couldn't check for updates. Check your internet and try again."
                    updateDialog = true
                }
                manual -> {
                    updateMessage = "You have the latest version (${Updater.currentVersion})."
                    updateDialog = true
                }
            }
        }
    }

    fun downloadUpdate() {
        val release = update ?: return
        val app = getApplication<Application>()
        val dir = app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: return
        val file = File(dir, "update.apk")
        file.delete()
        val dm = app.getSystemService(DownloadManager::class.java)
        val id = dm.enqueue(
            DownloadManager.Request(Uri.parse(release.apkUrl))
                .setTitle("Medicine Reminder ${release.version}")
                .setMimeType(Updater.APK_MIME)
                .setDestinationInExternalFilesDir(app, Environment.DIRECTORY_DOWNLOADS, "update.apk")
        )
        updateMessage = null
        updateProgress = 0f
        viewModelScope.launch {
            while (true) {
                delay(400)
                var status = -1
                var done = 0L
                var total = -1L
                dm.query(DownloadManager.Query().setFilterById(id))?.use { c ->
                    if (c.moveToFirst()) {
                        status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                        done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                        total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    }
                }
                when (status) {
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        updateProgress = null
                        updateFile = file
                        return@launch
                    }
                    DownloadManager.STATUS_FAILED, -1 -> {
                        updateProgress = null
                        updateMessage = "Download failed. Please try again."
                        return@launch
                    }
                    else -> if (total > 0) updateProgress = done.toFloat() / total
                }
            }
        }
    }

    fun installUpdate(activity: Activity) {
        val file = updateFile ?: return
        if (!Updater.install(activity, file)) {
            updateMessage = "Turn on \"Allow from this source\" for Medicine Reminder, " +
                "then come back and tap Install again."
        }
    }

    fun closeUpdateDialog() {
        updateDialog = false
        if (update == null) updateMessage = null
    }

    fun testReminder() {
        AlarmScheduler.scheduleTest(getApplication())
    }

    override fun onCleared() {
        listener?.remove()
        historyListener?.remove()
        if (firebaseReady) FirebaseAuth.getInstance().removeAuthStateListener(authListener)
    }
}
