package com.masabomair.medicinereminder

import android.app.Activity
import android.app.Application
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
import com.masabomair.medicinereminder.alarm.AlarmScheduler
import com.masabomair.medicinereminder.data.Medicine
import com.masabomair.medicinereminder.data.MedicineRepository
import kotlinx.coroutines.launch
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

    private var listener: ListenerRegistration? = null
    private val authListener = FirebaseAuth.AuthStateListener { auth ->
        val u = auth.currentUser
        if (u?.uid != user?.uid) {
            user = u
            listen(u)
        }
    }

    init {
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
        AlarmScheduler.cancelAll(getApplication())
        FirebaseAuth.getInstance().signOut()
        viewModelScope.launch {
            runCatching {
                CredentialManager.create(activity).clearCredentialState(ClearCredentialStateRequest())
            }
        }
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

    override fun onCleared() {
        listener?.remove()
        if (firebaseReady) FirebaseAuth.getInstance().removeAuthStateListener(authListener)
    }
}
