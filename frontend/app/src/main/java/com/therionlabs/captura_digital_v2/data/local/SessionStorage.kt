package com.therionlabs.captura_digital_v2.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.therionlabs.captura_digital_v2.data.model.AppMode
import com.therionlabs.captura_digital_v2.data.model.User
import com.therionlabs.captura_digital_v2.data.model.UserRole
import com.therionlabs.captura_digital_v2.util.KioscoPinUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.IOException

private val Context.capturaSessionDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "captura_digital_session"
)

/**
 * Estado persistido de sesión, modo operativo y configuración del Modo Kiosco.
 */
data class PersistedSession(
    val user: User? = null,
    val token: String? = null,
    val appMode: AppMode = AppMode.LOCAL_DEMO,
    val activeEventId: String? = null,
    val isKioscoLocked: Boolean = false,
    val kioscoPinHash: String? = null,
    val kioscoCountdownSeconds: Int = KioscoPinUtils.DEFAULT_COUNTDOWN_SECONDS,
    val kioscoInactivitySeconds: Int = KioscoPinUtils.DEFAULT_INACTIVITY_SECONDS
)

/**
 * Abstracción de almacenamiento de sesión para permitir DataStore real en Android
 * e implementación en memoria determinista en pruebas unitarias.
 */
interface SessionStorage {
    val sessionState: StateFlow<PersistedSession>
    val isLoaded: StateFlow<Boolean>

    val currentAppMode: AppMode
        get() = sessionState.value.appMode

    val currentUserOrNull: User?
        get() = sessionState.value.user

    val currentToken: String?
        get() = sessionState.value.token

    val currentActiveEventId: String?
        get() = sessionState.value.activeEventId

    val isKioscoLocked: Boolean
        get() = sessionState.value.isKioscoLocked

    val currentKioscoPinHash: String?
        get() = sessionState.value.kioscoPinHash

    val currentKioscoCountdownSeconds: Int
        get() = sessionState.value.kioscoCountdownSeconds

    val currentKioscoInactivitySeconds: Int
        get() = sessionState.value.kioscoInactivitySeconds

    suspend fun saveUserSession(user: User, token: String?)
    suspend fun clearUserSession()
    suspend fun setAppMode(mode: AppMode)
    suspend fun setActiveEventId(eventId: String?)
    suspend fun enableKioscoLock(
        pinHash: String,
        countdownSeconds: Int = currentKioscoCountdownSeconds,
        inactivitySeconds: Int = currentKioscoInactivitySeconds
    )
    suspend fun disableKioscoLock()
    suspend fun updateKioscoTiming(countdownSeconds: Int, inactivitySeconds: Int)
}

/**
 * Implementación en memoria para pruebas unitarias o fallback sin Context.
 */
class InMemorySessionStorage(
    defaultAppMode: AppMode = AppMode.LOCAL_DEMO,
    initialUser: User? = null,
    initialToken: String? = null,
    initialActiveEventId: String? = null,
    initialKioscoLocked: Boolean = false,
    initialKioscoPinHash: String? = null,
    initialKioscoCountdownSeconds: Int = KioscoPinUtils.DEFAULT_COUNTDOWN_SECONDS,
    initialKioscoInactivitySeconds: Int = KioscoPinUtils.DEFAULT_INACTIVITY_SECONDS
) : SessionStorage {

    private val _sessionState = MutableStateFlow(
        PersistedSession(
            user = initialUser,
            token = initialToken,
            appMode = defaultAppMode,
            activeEventId = initialActiveEventId,
            isKioscoLocked = initialKioscoLocked,
            kioscoPinHash = initialKioscoPinHash,
            kioscoCountdownSeconds = KioscoPinUtils.normalizeCountdownSeconds(initialKioscoCountdownSeconds),
            kioscoInactivitySeconds = KioscoPinUtils.normalizeInactivitySeconds(initialKioscoInactivitySeconds)
        )
    )
    override val sessionState: StateFlow<PersistedSession> = _sessionState.asStateFlow()

    private val _isLoaded = MutableStateFlow(true)
    override val isLoaded: StateFlow<Boolean> = _isLoaded.asStateFlow()

    override suspend fun saveUserSession(user: User, token: String?) {
        _sessionState.value = _sessionState.value.copy(user = user, token = token)
    }

    override suspend fun clearUserSession() {
        _sessionState.value = _sessionState.value.copy(
            user = null,
            token = null,
            isKioscoLocked = false,
            kioscoPinHash = null
        )
    }

    override suspend fun setAppMode(mode: AppMode) {
        _sessionState.value = _sessionState.value.copy(appMode = mode)
    }

    override suspend fun setActiveEventId(eventId: String?) {
        _sessionState.value = _sessionState.value.copy(activeEventId = eventId)
    }

    override suspend fun enableKioscoLock(
        pinHash: String,
        countdownSeconds: Int,
        inactivitySeconds: Int
    ) {
        _sessionState.value = _sessionState.value.copy(
            isKioscoLocked = true,
            kioscoPinHash = pinHash,
            kioscoCountdownSeconds = KioscoPinUtils.normalizeCountdownSeconds(countdownSeconds),
            kioscoInactivitySeconds = KioscoPinUtils.normalizeInactivitySeconds(inactivitySeconds)
        )
    }

    override suspend fun disableKioscoLock() {
        _sessionState.value = _sessionState.value.copy(
            isKioscoLocked = false,
            kioscoPinHash = null
        )
    }

    override suspend fun updateKioscoTiming(countdownSeconds: Int, inactivitySeconds: Int) {
        _sessionState.value = _sessionState.value.copy(
            kioscoCountdownSeconds = KioscoPinUtils.normalizeCountdownSeconds(countdownSeconds),
            kioscoInactivitySeconds = KioscoPinUtils.normalizeInactivitySeconds(inactivitySeconds)
        )
    }
}

/**
 * Implementación persistente basada en Preferences DataStore.
 * Mantiene en memoria un StateFlow sincronizado para lecturas reactivas y síncronas.
 */
class DataStoreSessionStorage(
    private val dataStore: DataStore<Preferences>,
    private val defaultAppMode: AppMode = AppMode.LOCAL_DEMO,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) : SessionStorage {

    private val _sessionState = MutableStateFlow(PersistedSession(appMode = defaultAppMode))
    override val sessionState: StateFlow<PersistedSession> = _sessionState.asStateFlow()

    private val _isLoaded = MutableStateFlow(false)
    override val isLoaded: StateFlow<Boolean> = _isLoaded.asStateFlow()

    init {
        scope.launch {
            dataStore.data
                .catch { ex ->
                    if (ex is IOException) emit(emptyPreferences()) else throw ex
                }
                .collect { prefs ->
                    _sessionState.value = prefs.toPersistedSession(defaultAppMode)
                    _isLoaded.value = true
                }
        }
    }

    /**
     * Espera hasta que el estado inicial haya sido cargado desde disco.
     */
    suspend fun awaitInitialLoad(): PersistedSession {
        if (!_isLoaded.value) {
            val prefs = dataStore.data
                .catch { ex ->
                    if (ex is IOException) emit(emptyPreferences()) else throw ex
                }
                .first()
            _sessionState.value = prefs.toPersistedSession(defaultAppMode)
            _isLoaded.value = true
        }
        return _sessionState.value
    }

    override suspend fun saveUserSession(user: User, token: String?) {
        _sessionState.value = _sessionState.value.copy(user = user, token = token)
        dataStore.edit { prefs ->
            prefs[KEY_USER_ID] = user.id
            prefs[KEY_USER_NAME] = user.name
            prefs[KEY_USER_EMAIL] = user.email
            prefs[KEY_USER_ROLE] = user.role.name
            if (token != null) {
                prefs[KEY_TOKEN] = token
            } else {
                prefs.remove(KEY_TOKEN)
            }
        }
    }

    override suspend fun clearUserSession() {
        _sessionState.value = _sessionState.value.copy(
            user = null,
            token = null,
            isKioscoLocked = false,
            kioscoPinHash = null
        )
        dataStore.edit { prefs ->
            prefs.remove(KEY_USER_ID)
            prefs.remove(KEY_USER_NAME)
            prefs.remove(KEY_USER_EMAIL)
            prefs.remove(KEY_USER_ROLE)
            prefs.remove(KEY_TOKEN)
            prefs.remove(KEY_KIOSCO_LOCKED)
            prefs.remove(KEY_KIOSCO_PIN_HASH)
        }
    }

    override suspend fun setAppMode(mode: AppMode) {
        _sessionState.value = _sessionState.value.copy(appMode = mode)
        dataStore.edit { prefs ->
            prefs[KEY_APP_MODE] = mode.name
        }
    }

    override suspend fun setActiveEventId(eventId: String?) {
        _sessionState.value = _sessionState.value.copy(activeEventId = eventId)
        dataStore.edit { prefs ->
            if (eventId.isNullOrBlank()) {
                prefs.remove(KEY_ACTIVE_EVENT_ID)
            } else {
                prefs[KEY_ACTIVE_EVENT_ID] = eventId
            }
        }
    }

    override suspend fun enableKioscoLock(
        pinHash: String,
        countdownSeconds: Int,
        inactivitySeconds: Int
    ) {
        val normalizedCountdown = KioscoPinUtils.normalizeCountdownSeconds(countdownSeconds)
        val normalizedInactivity = KioscoPinUtils.normalizeInactivitySeconds(inactivitySeconds)
        _sessionState.value = _sessionState.value.copy(
            isKioscoLocked = true,
            kioscoPinHash = pinHash,
            kioscoCountdownSeconds = normalizedCountdown,
            kioscoInactivitySeconds = normalizedInactivity
        )
        dataStore.edit { prefs ->
            prefs[KEY_KIOSCO_LOCKED] = true
            prefs[KEY_KIOSCO_PIN_HASH] = pinHash
            prefs[KEY_KIOSCO_COUNTDOWN] = normalizedCountdown
            prefs[KEY_KIOSCO_INACTIVITY] = normalizedInactivity
        }
    }

    override suspend fun disableKioscoLock() {
        _sessionState.value = _sessionState.value.copy(
            isKioscoLocked = false,
            kioscoPinHash = null
        )
        dataStore.edit { prefs ->
            prefs[KEY_KIOSCO_LOCKED] = false
            prefs.remove(KEY_KIOSCO_PIN_HASH)
        }
    }

    override suspend fun updateKioscoTiming(countdownSeconds: Int, inactivitySeconds: Int) {
        val normalizedCountdown = KioscoPinUtils.normalizeCountdownSeconds(countdownSeconds)
        val normalizedInactivity = KioscoPinUtils.normalizeInactivitySeconds(inactivitySeconds)
        _sessionState.value = _sessionState.value.copy(
            kioscoCountdownSeconds = normalizedCountdown,
            kioscoInactivitySeconds = normalizedInactivity
        )
        dataStore.edit { prefs ->
            prefs[KEY_KIOSCO_COUNTDOWN] = normalizedCountdown
            prefs[KEY_KIOSCO_INACTIVITY] = normalizedInactivity
        }
    }

    private fun Preferences.toPersistedSession(fallbackMode: AppMode): PersistedSession {
        val mode = this[KEY_APP_MODE]
            ?.let { raw -> runCatching { AppMode.valueOf(raw) }.getOrNull() }
            ?: fallbackMode

        val userId = this[KEY_USER_ID]
        val userName = this[KEY_USER_NAME]
        val userEmail = this[KEY_USER_EMAIL]
        val userRole = this[KEY_USER_ROLE]?.let { raw ->
            runCatching { UserRole.valueOf(raw) }.getOrNull()
        }

        val user = if (userId != null && userName != null && userEmail != null && userRole != null) {
            User(id = userId, name = userName, email = userEmail, role = userRole)
        } else {
            null
        }

        val token = if (user != null) this[KEY_TOKEN] else null
        val activeEventId = this[KEY_ACTIVE_EVENT_ID]
        val isKioscoLocked = if (user != null) (this[KEY_KIOSCO_LOCKED] ?: false) else false
        val kioscoPinHash = if (user != null) this[KEY_KIOSCO_PIN_HASH] else null
        val countdownSeconds = KioscoPinUtils.normalizeCountdownSeconds(
            this[KEY_KIOSCO_COUNTDOWN] ?: KioscoPinUtils.DEFAULT_COUNTDOWN_SECONDS
        )
        val inactivitySeconds = KioscoPinUtils.normalizeInactivitySeconds(
            this[KEY_KIOSCO_INACTIVITY] ?: KioscoPinUtils.DEFAULT_INACTIVITY_SECONDS
        )
        return PersistedSession(
            user = user,
            token = token,
            appMode = mode,
            activeEventId = activeEventId,
            isKioscoLocked = isKioscoLocked,
            kioscoPinHash = kioscoPinHash,
            kioscoCountdownSeconds = countdownSeconds,
            kioscoInactivitySeconds = inactivitySeconds
        )
    }

    companion object {
        private val KEY_USER_ID = intPreferencesKey("session_user_id")
        private val KEY_USER_NAME = stringPreferencesKey("session_user_name")
        private val KEY_USER_EMAIL = stringPreferencesKey("session_user_email")
        private val KEY_USER_ROLE = stringPreferencesKey("session_user_role")
        private val KEY_TOKEN = stringPreferencesKey("session_token")
        private val KEY_APP_MODE = stringPreferencesKey("app_mode")
        private val KEY_ACTIVE_EVENT_ID = stringPreferencesKey("active_event_id")
        private val KEY_KIOSCO_LOCKED = booleanPreferencesKey("kiosco_locked")
        private val KEY_KIOSCO_PIN_HASH = stringPreferencesKey("kiosco_pin_hash")
        private val KEY_KIOSCO_COUNTDOWN = intPreferencesKey("kiosco_countdown_seconds")
        private val KEY_KIOSCO_INACTIVITY = intPreferencesKey("kiosco_inactivity_seconds")

        fun create(
            context: Context,
            defaultAppMode: AppMode = AppMode.LOCAL_DEMO
        ): DataStoreSessionStorage {
            return DataStoreSessionStorage(
                dataStore = context.applicationContext.capturaSessionDataStore,
                defaultAppMode = defaultAppMode
            )
        }
    }
}
