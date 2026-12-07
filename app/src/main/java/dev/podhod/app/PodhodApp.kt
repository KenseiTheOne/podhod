package dev.podhod.app

import android.app.Application

class PodhodApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Configure Firestore's unlimited persistent cache before anything touches the instance.
        container.firestoreProvider?.get()
    }
}
