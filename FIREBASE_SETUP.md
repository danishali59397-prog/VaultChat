# VaultChat — Free Firebase Firestore (Spark Tier) Backend Setup Guide

VaultChat runs completely offline with **zero metadata** right out of the box and honestly displays **`LOCAL ONLY (Connect Firebase)`** in the header until a real Firebase project is connected.

To allow **two separate Android phones** to exchange AES-256-GCM encrypted messages and 24-hour encrypted statuses over the internet using the **free Spark tier**:

## 1. Create a Free Firebase Project
1. Go to the [Firebase Console](https://console.firebase.google.com/) and create a project (Spark / free plan).
2. Add an Android app with package name:
   ```
   com.aistudio.vaultchat.vxkpmq
   ```
3. Download **`google-services.json`** and place it inside:
   ```
   app/google-services.json
   ```
4. Enable **Cloud Firestore** in Production Mode (choose the region closest to your users).

## 2. Enable the Firestore Dependency
In `app/build.gradle.kts`, uncomment:
```kotlin
implementation(libs.firebase.firestore)
```
Then add your `FirestoreRealTimeTransport` implementing `RealTimeTransport` (`data/transport/RealTimeTransport.kt`) targeting these ciphertext-only collections defined in `FirestoreRelaySchema`:

- `relay_packets/{packetId}` — stores **only** `ciphertextEnvelope`, `senderVaultId`, `recipientVaultId`, `messageType`, and `createdAt`. Delete the document immediately inside `acknowledgeDelivery(packetId)` so no relay history lingers.
- `encrypted_statuses/{statusId}` — stores **only** the per-status AES-256-GCM ciphertext, Keystore-wrapped key envelope, encrypted alias, encrypted audience IDs, and `expiresAtMs` (24-hour TTL).
- `invite_directory/{inviteCode}` — optional lookup mapping `VCI-XXXX-XXXX` invite codes to public `VC-XXXX-XXXX` Vault IDs without phone numbers or emails.

## 3. Recommended Zero-Metadata Firestore Security Rules
```js
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    // Reject any presence, last-seen, typing, or read-receipt fields
    match /relay_packets/{packetId} {
      allow create: if request.resource.data.keys().hasOnly([
        'packetId', 'senderVaultId', 'recipientVaultId',
        'ciphertextEnvelope', 'messageType', 'createdAt'
      ]) && request.resource.data.ciphertextEnvelope is string;
      allow read, delete: if request.auth != null;
    }

    match /encrypted_statuses/{statusId} {
      allow create: if request.resource.data.keys().hasOnly([
        'statusId', 'authorVaultId', 'wrappedKeyEnvelope',
        'encryptedAlias', 'encryptedText', 'accentKey',
        'privacyMode', 'encryptedAudienceIds', 'expiresAtMs'
      ]);
      allow read, delete: if request.auth != null;
    }
  }
}
```
> **Note:** For production multi-user deployment, authenticate devices using Firebase Auth (or custom signed anonymous tokens) before opening rules beyond authenticated sessions. All plaintext messages, drafts, media, and status updates are strictly encrypted with AES-256-GCM on-device **before** touching Firestore.

## 4. Enable `FLAG_SECURE` Before Final Release
Search for `TODO: Re-enable FLAG_SECURE only at final release` in `app/src/main/java/com/example/MainActivity.kt` and uncomment `window.setFlags(FLAG_SECURE, FLAG_SECURE)` before shipping your final production APK.
