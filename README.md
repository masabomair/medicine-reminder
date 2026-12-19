# Medicine Reminder

A simple Android app that reminds you to take your medicines.

- Add medicines with a name, dosage, optional note and one or more daily times
- Notification at each time with **Taken** and **Snooze 10 min** buttons
- Medicines are saved in the cloud (Firebase Firestore) under your Google account
- Reminders keep working offline and after a phone restart

## Install

Open the [latest release](../../releases/latest), download the `.apk` on your phone and open it.
Allow "Install unknown apps" if Android asks.

## How builds work

Every push to `main` builds an APK (download it from the Actions run).
Pushing a tag like `v1.0.1` builds the APK and publishes it as a GitHub release with that version.

```
git tag v1.0.1
git push origin v1.0.1
```

Repository secrets used by the build:

| Secret | What it is |
| --- | --- |
| `GOOGLE_SERVICES_JSON` | Contents of `google-services.json` from the Firebase console |
| `KEYSTORE_BASE64` | Base64 of the signing key (`release.p12`) |
| `KEYSTORE_PASSWORD` | Password for the signing key |

## Firebase setup

1. In the Firebase console, add an Android app with package name `com.masabomair.medicinereminder`
   and add the SHA-1 and SHA-256 fingerprints of the signing key.
2. Authentication → Sign-in method → enable **Google**.
3. Firestore Database → create a database, then paste the rules from [`firestore.rules`](firestore.rules).
4. Download `google-services.json` and save its contents as the `GOOGLE_SERVICES_JSON` secret.
