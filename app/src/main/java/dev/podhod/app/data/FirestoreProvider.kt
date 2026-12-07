package dev.podhod.app.data

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.persistentCacheSettings

/**
 * Hands out the Firestore instance configured with an unlimited persistent cache. Sign-out terminates the
 * instance; [reset] then makes the next [get] configure a fresh one before its first use.
 */
class FirestoreProvider {

    private var instance: FirebaseFirestore? = null

    @Synchronized
    fun get(): FirebaseFirestore = instance ?: FirebaseFirestore.getInstance().also { firestore ->
        firestore.firestoreSettings = firestoreSettings {
            setLocalCacheSettings(
                persistentCacheSettings { setSizeBytes(FirebaseFirestoreSettings.CACHE_SIZE_UNLIMITED) },
            )
        }
        instance = firestore
    }

    @Synchronized
    fun reset() {
        instance = null
    }
}
