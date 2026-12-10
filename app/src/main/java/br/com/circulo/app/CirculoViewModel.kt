package br.com.circulo.app

import android.Manifest
import android.app.ActivityManager
import android.app.Application
import android.app.role.RoleManager
import android.content.pm.PackageManager
import android.os.PowerManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import br.com.circulo.app.data.BlockedCall
import br.com.circulo.app.data.ScreeningEvent
import br.com.circulo.app.domain.CallDirection
import br.com.circulo.app.domain.ContactMatchResult
import br.com.circulo.app.domain.PhoneNumberMatcher
import br.com.circulo.app.domain.ProtectionSettings
import br.com.circulo.app.domain.ScreeningInput
import br.com.circulo.app.domain.ScreeningPolicy
import br.com.circulo.app.domain.ScreeningResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ShieldHealth(
    val roleAvailable: Boolean = false,
    val roleHeld: Boolean = false,
    val contactsGranted: Boolean = false,
    val batteryUnrestricted: Boolean = false,
    val backgroundRestricted: Boolean = false,
    val fallbackPermissionsGranted: Boolean = false,
    val indexedContactsCount: Int = 0,
) {
    val activeLayersCount: Int
        get() = listOf(
            roleHeld,
            contactsGranted,
            batteryUnrestricted && !backgroundRestricted,
            fallbackPermissionsGranted,
        ).count { it }

    val totalLayersCount: Int get() = 4
    val isFullShield: Boolean get() = activeLayersCount == totalLayersCount
}

data class SimulationOutput(
    val query: String,
    val result: ScreeningResult,
    val usedStrictContacts: Boolean,
)

data class CirculoState(
    val settings: ProtectionSettings = ProtectionSettings(),
    val health: ShieldHealth = ShieldHealth(),
    val calls: List<BlockedCall> = emptyList(),
    val events: List<ScreeningEvent> = emptyList(),
    val historyLoading: Boolean = true,
    val historyError: Boolean = false,
    val busy: Boolean = false,
    val simulation: SimulationOutput? = null,
) {
    val roleAvailable: Boolean get() = health.roleAvailable
    val roleHeld: Boolean get() = health.roleHeld
}

class CirculoViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as CirculoApplication
    private val mutableState = MutableStateFlow(CirculoState(settings = app.preferences.current()))
    val state = mutableState.asStateFlow()
    private val messageChannel = Channel<String>(Channel.BUFFERED)
    val messages = messageChannel.receiveAsFlow()

    init {
        viewModelScope.launch {
            app.preferences.settings.collect { settings ->
                mutableState.update { it.copy(settings = settings) }
            }
        }
        viewModelScope.launch {
            app.history.revision.drop(1).collect { refresh() }
        }
        refresh()
    }

    fun refresh() {
        val roleManager = app.getSystemService(RoleManager::class.java)
        val powerManager = app.getSystemService(PowerManager::class.java)
        val activityManager = app.getSystemService(ActivityManager::class.java)

        val roleAvailable = roleManager?.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) == true
        val roleHeld = roleManager?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
        val contactsGranted = hasPermission(Manifest.permission.READ_CONTACTS)
        val batteryUnrestricted = powerManager?.isIgnoringBatteryOptimizations(app.packageName) == true
        val backgroundRestricted = activityManager?.isBackgroundRestricted == true
        val fallbackPermissionsGranted = contactsGranted &&
            hasPermission(Manifest.permission.READ_PHONE_STATE) &&
            hasPermission(Manifest.permission.READ_CALL_LOG) &&
            hasPermission(Manifest.permission.ANSWER_PHONE_CALLS)

        mutableState.update {
            it.copy(
                health = it.health.copy(
                    roleAvailable = roleAvailable,
                    roleHeld = roleHeld,
                    contactsGranted = contactsGranted,
                    batteryUnrestricted = batteryUnrestricted,
                    backgroundRestricted = backgroundRestricted,
                    fallbackPermissionsGranted = fallbackPermissionsGranted,
                ),
            )
        }

        viewModelScope.launch {
            val contactCount = withContext(Dispatchers.IO) {
                if (contactsGranted) app.contacts.contactEntryCount() else 0
            }
            mutableState.update { it.copy(health = it.health.copy(indexedContactsCount = contactCount)) }
        }

        viewModelScope.launch {
            try {
                val (calls, events) = withContext(app.historyDispatcher) {
                    app.history.recent(System.currentTimeMillis()) to app.history.recentEvents()
                }
                mutableState.update {
                    it.copy(calls = calls, events = events, historyLoading = false, historyError = false)
                }
            } catch (_: RuntimeException) {
                mutableState.update { it.copy(historyLoading = false, historyError = true) }
            }
        }
    }

    fun onRoleResult() {
        val manager = app.getSystemService(RoleManager::class.java)
        if (manager?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true) {
            changeSettings("Proteção ativada. Seu círculo está pronto.") {
                it.copy(enabled = true, pauseUntilMillis = 0)
            }
        } else {
            message("A permissão não foi concedida. Você pode tentar novamente.")
        }
        refresh()
    }

    fun onContactsPermissionResult(granted: Boolean) {
        app.contacts.invalidate()
        if (granted) {
            message("Verificação estrita da agenda ativada localmente.")
        } else {
            message("Sem acesso à agenda, o filtro depende apenas da correspondência padrão do Android.")
        }
        refresh()
    }

    fun onFallbackPermissionsResult(granted: Boolean) {
        app.contacts.invalidate()
        if (granted) {
            changeSettings("Escudo reforçado ativado para números ocultos e chamadas fora da agenda.") {
                it.copy(fallbackShieldEnabled = true)
            }
        } else {
            message("Algumas permissões do escudo reforçado não foram concedidas.")
        }
        refresh()
    }

    fun enable() = changeSettings("Proteção ativada.") { it.copy(enabled = true, pauseUntilMillis = 0) }

    fun disable() = changeSettings("Proteção desativada. Todas as chamadas podem tocar.") {
        it.copy(enabled = false, pauseUntilMillis = 0)
    }

    fun pause(minutes: Int) = changeSettings("Pausa iniciada. A proteção volta automaticamente.") {
        it.copy(enabled = true, pauseUntilMillis = System.currentTimeMillis() + minutes * 60_000L)
    }

    fun simulateNumber(rawInput: String) {
        viewModelScope.launch {
            val trimmed = rawInput.trim()
            val currentSettings = app.preferences.current()
            val now = System.currentTimeMillis()
            val isHidden = trimmed.isEmpty() || trimmed.equals("oculto", ignoreCase = true) ||
                trimmed.equals("privado", ignoreCase = true)
            val dialable = if (isHidden) "" else PhoneNumberMatcher.extractDialable(trimmed)
            val contactMatch = withContext(Dispatchers.IO) {
                if (!isHidden && dialable.isNotEmpty()) app.contacts.matchIfPermitted(trimmed) else null
            }
            val result = ScreeningPolicy.evaluate(
                ScreeningInput(
                    settings = currentSettings,
                    nowMillis = now,
                    direction = CallDirection.INCOMING,
                    scheme = if (isHidden) null else "tel",
                    rawNumber = if (isHidden) null else trimmed,
                    presentationAllowed = !isHidden,
                    isEmergency = false,
                    strictContactsChecked = contactMatch != null,
                    contactMatch = contactMatch ?: ContactMatchResult(matched = false),
                    fromFallbackLayer = false,
                ),
            )
            mutableState.update {
                it.copy(
                    simulation = SimulationOutput(
                        query = if (isHidden) "Número oculto / restrito" else trimmed,
                        result = result,
                        usedStrictContacts = contactMatch != null,
                    ),
                )
            }
        }
    }

    fun clearSimulation() {
        mutableState.update { it.copy(simulation = null) }
    }

    fun changeSettings(success: String? = null, transform: (ProtectionSettings) -> ProtectionSettings) {
        if (mutableState.value.busy) return
        mutableState.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { app.preferences.update(transform) }
                success?.let { messageChannel.send(it) }
            } catch (_: RuntimeException) {
                messageChannel.send("Não foi possível salvar. Tente novamente.")
            } finally {
                mutableState.update { it.copy(busy = false) }
            }
        }
    }

    fun clearHistory() {
        if (mutableState.value.busy) return
        mutableState.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                withContext(app.historyDispatcher) { app.history.clear() }
                mutableState.update { it.copy(calls = emptyList(), events = emptyList(), historyError = false) }
                messageChannel.send("Histórico apagado deste aparelho.")
            } catch (_: RuntimeException) {
                messageChannel.send("Não foi possível apagar o histórico. Tente novamente.")
            } finally {
                mutableState.update { it.copy(busy = false) }
            }
        }
    }

    fun message(text: String) {
        viewModelScope.launch { messageChannel.send(text) }
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(app, permission) == PackageManager.PERMISSION_GRANTED
}
