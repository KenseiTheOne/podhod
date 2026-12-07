package dev.podhod.app.data

import android.app.Activity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppUser(
    val uid: String,
    val displayName: String?,
    val email: String?,
)

interface AuthRepository {

    /** The signed-in user, or `null`. */
    val currentUser: StateFlow<AppUser?>

    /** Interactive Google sign-in; shows the account picker over [activity]. */
    suspend fun signIn(activity: Activity): Result<Unit>

    /** Signs out and wipes the local copy of the user's data. */
    suspend fun signOut()
}

/** Sign-in without Firebase: any [signIn] succeeds as a fixed test user. Nothing is persisted. */
class FakeAuthRepository : AuthRepository {

    private val user = MutableStateFlow<AppUser?>(null)

    override val currentUser: StateFlow<AppUser?> = user.asStateFlow()

    override suspend fun signIn(activity: Activity): Result<Unit> {
        user.value = AppUser(uid = "fake-user", displayName = "Тестовый пользователь", email = null)
        return Result.success(Unit)
    }

    override suspend fun signOut() {
        user.value = null
    }
}
