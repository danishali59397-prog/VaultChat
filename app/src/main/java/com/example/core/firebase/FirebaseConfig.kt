package com.example.core.firebase

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Manual Firebase initialization using exact project credentials so GitHub Actions builds
 * never require a `google-services.json` file on disk.
 *
 * RTDB disk persistence is intentionally disabled: Room (encrypted via AndroidKeyStore AES-256-GCM)
 * is the sole on-device source of truth, preventing unencrypted metadata caching by Firebase.
 */
object FirebaseConfig {
  const val PROJECT_ID = "vaultchat-f2eef"
  const val APPLICATION_ID = "1:179570057700:android:1cd570c9f068abc1d727f1"
  const val API_KEY = "AIzaSyAA7G6wZbAET2LepugwECmrPg9RnY8bU7k"
  const val DATABASE_URL = "https://vaultchat-f2eef-default-rtdb.asia-southeast1.firebasedatabase.app/"

  private const val APP_NAME = "vaultchat_rtdb"

  @Volatile
  private var cachedApp: FirebaseApp? = null

  @Volatile
  private var persistenceDisabled = false

  @Synchronized
  fun getOrInitApp(context: Context): FirebaseApp? {
    cachedApp?.let { return it }
    return runCatching {
      val appContext = context.applicationContext
      val existing = FirebaseApp.getApps(appContext).firstOrNull { it.name == APP_NAME }
        ?: FirebaseApp.getApps(appContext).firstOrNull { it.options.projectId == PROJECT_ID }
      if (existing != null) {
        cachedApp = existing
        return@runCatching existing
      }
      val options = FirebaseOptions.Builder()
        .setProjectId(PROJECT_ID)
        .setApplicationId(APPLICATION_ID)
        .setApiKey(API_KEY)
        .setDatabaseUrl(DATABASE_URL)
        .build()
      val created = FirebaseApp.initializeApp(appContext, options, APP_NAME)
      cachedApp = created
      created
    }.getOrNull()
  }

  fun getAuth(context: Context): FirebaseAuth? = runCatching {
    val app = getOrInitApp(context) ?: return@runCatching null
    FirebaseAuth.getInstance(app)
  }.getOrNull()

  fun getDatabase(context: Context): FirebaseDatabase? = runCatching {
    val app = getOrInitApp(context) ?: return@runCatching null
    val db = FirebaseDatabase.getInstance(app, DATABASE_URL)
    if (!persistenceDisabled) {
      synchronized(this) {
        if (!persistenceDisabled) {
          runCatching { db.setPersistenceEnabled(false) }
          persistenceDisabled = true
        }
      }
    }
    db
  }.getOrNull()
}

/**
 * Minimal coroutine adapter for GMS [Task] so we do not pull in `kotlinx-coroutines-play-services`.
 */
suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
  addOnCompleteListener { task ->
    if (task.isCanceled) {
      cont.cancel()
    } else {
      val ex = task.exception
      if (ex != null) {
        cont.resumeWithException(ex)
      } else {
        @Suppress("UNCHECKED_CAST")
        cont.resume(task.result as T)
      }
    }
  }
}
