package br.com.circulo.app.ui

import android.animation.ValueAnimator
import android.telephony.PhoneNumberUtils
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.com.circulo.app.CirculoState
import br.com.circulo.app.CirculoViewModel
import br.com.circulo.app.R
import br.com.circulo.app.ShieldHealth
import br.com.circulo.app.data.BlockedCall
import br.com.circulo.app.data.ScreeningEvent
import br.com.circulo.app.domain.Appearance
import br.com.circulo.app.domain.CallBlockReason
import br.com.circulo.app.domain.CallDecision
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class Destination(val label: String, val icon: ImageVector) {
    HOME("Proteção", CirculoIcons.Shield),
    HISTORY("Histórico", CirculoIcons.History),
    SETTINGS("Ajustes", CirculoIcons.Settings),
}

private enum class Sheet { SETUP, SHIELD, PAUSE, LIMITS, APPEARANCE, PRIVACY, TEST_NUMBER, DIAGNOSTICS }

private enum class ProtectionStatus(val label: String) {
    ACTIVE("Ativa"),
    PAUSED("Pausada"),
    OFF("Desativada"),
    NEEDS_ROLE("Configurar"),
    UNSUPPORTED("Indisponível"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CirculoApp(
    state: CirculoState,
    model: CirculoViewModel,
    requestRole: () -> Unit,
    requestContacts: () -> Unit,
    requestFallbackShield: () -> Unit,
    requestBatteryUnrestricted: () -> Unit,
    openAppSettings: () -> Unit,
    saveContact: (BlockedCall) -> Unit,
    copyNumber: (String) -> Unit,
) {
    var destination by rememberSaveable { mutableStateOf(Destination.HOME) }
    var sheet by rememberSaveable { mutableStateOf<Sheet?>(null) }
    var clearDialog by rememberSaveable { mutableStateOf(false) }
    var selectedCallId by rememberSaveable { mutableStateOf<Long?>(null) }
    val selectedCall = state.calls.firstOrNull { it.id == selectedCallId }
    val savedDestinations = rememberSaveableStateHolder()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val snackbar = remember { SnackbarHostState() }
    val haptic = LocalHapticFeedback.current
    val wide = LocalConfiguration.current.screenWidthDp >= 600

    LaunchedEffect(model) { model.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(state.settings.pauseUntilMillis) {
        while (true) {
            now = System.currentTimeMillis()
            delay(if (state.settings.pauseUntilMillis > now) 1_000 else 60_000)
        }
    }
    LaunchedEffect(destination) {
        if (destination == Destination.HISTORY || destination == Destination.HOME) model.refresh()
    }
    BackHandler(enabled = destination != Destination.HOME && sheet == null && selectedCall == null && !clearDialog) {
        destination = Destination.HOME
    }

    val status = when {
        !state.roleAvailable -> ProtectionStatus.UNSUPPORTED
        !state.roleHeld -> ProtectionStatus.NEEDS_ROLE
        !state.settings.enabled -> ProtectionStatus.OFF
        state.settings.isPausedAt(now) -> ProtectionStatus.PAUSED
        else -> ProtectionStatus.ACTIVE
    }
    val feedback: (() -> Unit) -> Unit = { action ->
        if (state.settings.haptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        action()
    }
    val activate = {
        feedback {
            if (state.roleHeld) model.enable()
            else sheet = if (state.roleAvailable) Sheet.SETUP else Sheet.LIMITS
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BrandMark(Modifier.size(29.dp))
                        Text("círculo", style = MaterialTheme.typography.headlineMedium)
                    }
                },
                actions = {
                    IconButton(
                        onClick = { model.clearSimulation(); sheet = Sheet.TEST_NUMBER },
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainer),
                    ) {
                        Icon(CirculoIcons.SearchCheck, "Testar um número", Modifier.size(21.dp))
                    }
                    IconButton(
                        onClick = { sheet = Sheet.LIMITS },
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainer),
                    ) {
                        Icon(CirculoIcons.Info, "Como o bloqueio funciona", Modifier.size(21.dp))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (!wide) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .7f))
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                        Destination.entries.forEach { item ->
                            val iconScale by animateFloatAsState(
                                if (destination == item) 1.06f else 1f,
                                tween(220),
                                label = "Destino selecionado",
                            )
                            NavigationBarItem(
                                selected = destination == item,
                                onClick = { destination = item },
                                icon = {
                                    Icon(
                                        item.icon,
                                        null,
                                        Modifier.size(23.dp).graphicsLayer { scaleX = iconScale; scaleY = iconScale },
                                    )
                                },
                                label = { Text(item.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                ),
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
        Row(Modifier.fillMaxSize().padding(padding)) {
            if (wide) {
                NavigationRail(containerColor = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxHeight()) {
                    Spacer(Modifier.height(32.dp))
                    Destination.entries.forEach { item ->
                        NavigationRailItem(
                            selected = destination == item,
                            onClick = { destination = item },
                            icon = { Icon(item.icon, null) },
                            label = { Text(item.label) },
                        )
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                AnimatedContent(
                    targetState = destination,
                    modifier = Modifier.widthIn(max = 680.dp).fillMaxSize(),
                    transitionSpec = {
                        val direction = if (targetState.ordinal > initialState.ordinal) 1 else -1
                        (fadeIn(tween(240, 40)) + slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { direction * it / 20 }) togetherWith
                            (fadeOut(tween(120)) + slideOutHorizontally(tween(180)) { -direction * it / 28 })
                    },
                    label = "Navegação",
                ) { current ->
                    savedDestinations.SaveableStateProvider(current.name) {
                        when (current) {
                            Destination.HOME -> HomeScreen(
                                state = state,
                                status = status,
                                now = now,
                                activate = activate,
                                pause = { feedback { sheet = Sheet.PAUSE } },
                                openShield = { sheet = Sheet.SHIELD },
                                openTestNumber = { model.clearSimulation(); sheet = Sheet.TEST_NUMBER },
                                history = { destination = Destination.HISTORY },
                                limits = { sheet = Sheet.LIMITS },
                                detail = { selectedCallId = it.id },
                                retry = model::refresh,
                            )
                            Destination.HISTORY -> HistoryScreen(
                                state = state,
                                now = now,
                                detail = { selectedCallId = it.id },
                                clear = { clearDialog = true },
                                openDiagnostics = { sheet = Sheet.DIAGNOSTICS },
                                retry = model::refresh,
                            )
                            Destination.SETTINGS -> SettingsScreen(
                                state = state,
                                status = status,
                                activate = activate,
                                pause = { sheet = Sheet.PAUSE },
                                openShield = { sheet = Sheet.SHIELD },
                                openTestNumber = { model.clearSimulation(); sheet = Sheet.TEST_NUMBER },
                                openDiagnostics = { sheet = Sheet.DIAGNOSTICS },
                                toggleBlockHidden = { value -> model.changeSettings { it.copy(blockHiddenNumbers = value) } },
                                toggleFallbackShield = { value ->
                                    if (value && !state.health.fallbackPermissionsGranted) {
                                        requestFallbackShield()
                                    } else {
                                        model.changeSettings { it.copy(fallbackShieldEnabled = value) }
                                    }
                                },
                                appearance = { sheet = Sheet.APPEARANCE },
                                haptics = { value -> model.changeSettings { it.copy(haptics = value) } },
                                keepHistory = { value -> model.changeSettings { it.copy(keepHistory = value) } },
                                clear = { clearDialog = true },
                                privacy = { sheet = Sheet.PRIVACY },
                                limits = { sheet = Sheet.LIMITS },
                            )
                        }
                    }
                }
            }
        }
    }

    sheet?.let { current ->
        ModalBottomSheet(
            onDismissRequest = { sheet = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            dragHandle = { BottomSheetDefaults.DragHandle() },
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = (LocalConfiguration.current.screenHeightDp * .88f).dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                when (current) {
                    Sheet.SETUP -> SetupSheetContent(
                        busy = state.busy,
                        onAllowRole = { sheet = null; requestRole() },
                    )
                    Sheet.SHIELD -> ShieldSheetContent(
                        health = state.health,
                        requestRole = { sheet = null; requestRole() },
                        requestContacts = { requestContacts() },
                        requestBattery = { requestBatteryUnrestricted() },
                        requestFallback = { requestFallbackShield() },
                        openAppSettings = { openAppSettings() },
                        openTestNumber = { model.clearSimulation(); sheet = Sheet.TEST_NUMBER },
                        onDone = { sheet = null },
                    )
                    Sheet.PAUSE -> {
                        SheetTitle("Precisa deixar\no telefone tocar?")
                        Text(
                            "Durante a pausa, números fora da agenda também podem ligar. Depois, a proteção volta sozinha.",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        listOf(
                            15 to "Pausar por 15 minutos",
                            60 to "Pausar por 1 hora",
                            480 to "Pausar por 8 horas",
                        ).forEach { (minutes, title) ->
                            OutlinedButton(
                                onClick = { sheet = null; feedback { model.pause(minutes) } },
                                enabled = !state.busy,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Text(title, modifier = Modifier.weight(1f))
                                Icon(CirculoIcons.Pause, null, Modifier.size(18.dp))
                            }
                        }
                        TextButton(
                            onClick = { sheet = null; model.disable() },
                            enabled = !state.busy,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            Text("Desativar até eu ligar de novo", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Sheet.LIMITS -> {
                        EditorialArtworkBanner(
                            drawableRes = R.drawable.illustration_shield_setup,
                            description = "Cúpula translúcida representando o escudo de chamadas do Círculo",
                        )
                        SheetTitle("Como o Círculo\nprotege suas ligações.")
                        ExplanationRow(
                            CirculoIcons.Shield,
                            "1ª camada · Filtro nativo do Android",
                            "Rejeita chamadas fora da agenda antes de o telefone tocar, inclusive após reiniciar o aparelho.",
                        )
                        ExplanationRow(
                            CirculoIcons.Contacts,
                            "Verificação estrita da agenda (DDD)",
                            "Ao liberar Contatos localmente, o Círculo valida o DDD completo, códigos de operadora (015, 021) e 9º dígito, fechando brechas de 7 dígitos do Android.",
                        )
                        ExplanationRow(
                            CirculoIcons.Layers,
                            "2ª camada · Escudo reforçado",
                            "Captura números ocultos/restritos e chamadas em Dual-SIM ou operadoras VoLTE que o filtro padrão do fabricante deixar passar.",
                        )
                        Notice(
                            "Dica para Samsung, Xiaomi e Motorola: mantenha a bateria do Círculo como \"Sem restrições\" e desative filtros de spam concorrentes no app Telefone nativo. Chamadas de WhatsApp ficam fora do filtro telefônico.",
                        )
                        if (!state.roleAvailable) {
                            Notice("O filtro de chamadas não está disponível neste aparelho. É necessário Android 10 ou superior.")
                        }
                        PrimaryAction("Entendi", CirculoIcons.Check, false) { sheet = null }
                    }
                    Sheet.APPEARANCE -> {
                        SheetTitle("A luz do seu jeito.")
                        Appearance.entries.forEach { appearance ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .selectable(
                                        selected = state.settings.appearance == appearance,
                                        role = Role.RadioButton,
                                        enabled = !state.busy,
                                        onClick = { model.changeSettings { it.copy(appearance = appearance) }; sheet = null },
                                    )
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(selected = state.settings.appearance == appearance, onClick = null)
                                Text(
                                    appearance.label(),
                                    modifier = Modifier.padding(start = 12.dp),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                            }
                        }
                    }
                    Sheet.PRIVACY -> {
                        EditorialArtworkBanner(
                            drawableRes = R.drawable.illustration_calm_silence,
                            description = "Pedra de basalto sobre água serena em vidro escuro simbolizando privacidade local",
                        )
                        SheetTitle("100% no seu aparelho.")
                        Text(
                            "O Círculo não declara permissão de internet, não tem conta e nunca envia seus contatos ou histórico para fora do celular.",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            "As permissões opcionais de Contatos e Telefone servem exclusivamente para conferir o DDD exato localmente na memória e rejeitar chamadas ocultas ou fora da agenda quando o sistema nativo falhar.",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            "O histórico guarda até 200 bloqueios dos últimos 30 dias em banco local sem backup automático. Você pode apagar tudo quando quiser.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        PrimaryAction("Entendi", CirculoIcons.Check, false) { sheet = null }
                    }
                    Sheet.TEST_NUMBER -> NumberSimulatorSheetContent(
                        state = state,
                        onSimulate = model::simulateNumber,
                        onOpenShield = { sheet = Sheet.SHIELD },
                    )
                    Sheet.DIAGNOSTICS -> DiagnosticsSheetContent(
                        events = state.events,
                        health = state.health,
                        onOpenShield = { sheet = Sheet.SHIELD },
                        onDone = { sheet = null },
                    )
                }
            }
        }
    }

    selectedCall?.let { call ->
        ModalBottomSheet(
            onDismissRequest = { selectedCallId = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = (LocalConfiguration.current.screenHeightDp * .85f).dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(CirculoIcons.PhoneOff, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(22.dp))
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Text(
                            call.reason.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
                SelectionContainer {
                    Text(formatNumber(call.number), style = MaterialTheme.typography.headlineMedium)
                }
                Text(fullDate(call.timestamp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    if (call.number.isBlank()) {
                        "Esta ligação chegou com identificação oculta ou restrita pela operadora e foi bloqueada."
                    } else {
                        "Bloqueada porque este número não constava na sua agenda no momento da ligação."
                    },
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (call.number.isNotBlank()) {
                    Text(
                        "Se você conhece este número, salve-o na agenda para liberar as próximas ligações.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    PrimaryAction("Salvar na agenda", CirculoIcons.Contacts, false) {
                        selectedCallId = null
                        saveContact(call)
                    }
                    OutlinedButton(
                        onClick = { copyNumber(call.number) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(CirculoIcons.Copy, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("Copiar número")
                    }
                } else {
                    PrimaryAction("Fechar", CirculoIcons.Check, false) { selectedCallId = null }
                }
            }
        }
    }

    if (clearDialog) {
        AlertDialog(
            onDismissRequest = { clearDialog = false },
            title = { Text("Apagar o histórico?") },
            text = { Text("Os bloqueios e o diagnóstico local do Círculo serão apagados deste aparelho. O histórico do app Telefone permanece separado.") },
            confirmButton = {
                TextButton(onClick = { clearDialog = false; model.clearHistory() }, enabled = !state.busy) {
                    Text("Apagar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { clearDialog = false }) { Text("Manter") }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeScreen(
    state: CirculoState,
    status: ProtectionStatus,
    now: Long,
    activate: () -> Unit,
    pause: () -> Unit,
    openShield: () -> Unit,
    openTestNumber: () -> Unit,
    history: () -> Unit,
    limits: () -> Unit,
    detail: (BlockedCall) -> Unit,
    retry: () -> Unit,
) {
    val active = status == ProtectionStatus.ACTIVE
    val paused = status == ProtectionStatus.PAUSED
    val today = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
    val blockedLast7Days = remember(state.calls, today) {
        val cutoff = today.minusDays(6)
        state.calls.count { !Instant.ofEpochMilli(it.timestamp).atZone(ZoneId.systemDefault()).toLocalDate().isBefore(cutoff) }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 10.dp, bottom = 28.dp),
    ) {
        item {
            Text(
                when (status) {
                    ProtectionStatus.ACTIVE -> "Seu tempo,\nde volta."
                    ProtectionStatus.PAUSED -> "A pausa\nfaz parte."
                    else -> "Sua paz\nvem primeiro."
                },
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Só quem está na sua agenda faz o telefone tocar.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))
        }

        // Atmospheric Obsidian Hero Card with Nano Banana 3 glass artwork backdrop
        item {
            HeroProtectionCard(
                state = state,
                status = status,
                now = now,
                onPrimaryClick = if (active) pause else if (status == ProtectionStatus.UNSUPPORTED) limits else activate,
                onShieldBadgeClick = openShield,
            )
            Spacer(Modifier.height(16.dp))
        }

        // Blindagem Readiness Card — surfaces why calls might slip through + 1-tap fix!
        item {
            ShieldHealthBannerCard(
                health = state.health,
                onOpenShield = openShield,
                onTestNumber = openTestNumber,
            )
            Spacer(Modifier.height(16.dp))
        }

        // Compact scannable stats strip
        item {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MetricTile(
                    value = blockedLast7Days.toString(),
                    label = if (blockedLast7Days == 1) "bloqueio em 7 dias" else "bloqueios em 7 dias",
                    accent = if (blockedLast7Days > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    onClick = history,
                )
                MetricTile(
                    value = if (state.health.contactsGranted) state.health.indexedContactsCount.toString() else "Android",
                    label = if (state.health.contactsGranted) {
                        if (state.health.indexedContactsCount == 1) "número na agenda" else "números na agenda"
                    } else {
                        "filtro padrão do sistema"
                    },
                    accent = if (state.health.contactsGranted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f),
                    onClick = openShield,
                )
            }
            Spacer(Modifier.height(22.dp))
        }

        item {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    "Últimos bloqueios",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 12.dp).semantics { heading() },
                )
                TextButton(onClick = history, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Ver todos")
                    Spacer(Modifier.width(6.dp))
                    Icon(CirculoIcons.Arrow, null, Modifier.size(16.dp))
                }
            }
            if (!state.settings.keepHistory) {
                Text(
                    "Histórico pausado. Novos bloqueios não são guardados.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        when {
            state.historyLoading -> item { HistoryLoading() }
            state.historyError -> item { HistoryError(retry) }
            state.calls.isEmpty() -> item { EmptyHistory(compact = true) }
            else -> items(state.calls.take(3), key = { it.id }) { call ->
                CallRow(call, Modifier.animateItem()) { detail(call) }
            }
        }

        item {
            Spacer(Modifier.height(22.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(CirculoIcons.Lock, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    "100% local · Sem internet · Sempre no seu controle.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun HeroProtectionCard(
    state: CirculoState,
    status: ProtectionStatus,
    now: Long,
    onPrimaryClick: () -> Unit,
    onShieldBadgeClick: () -> Unit,
) {
    val active = status == ProtectionStatus.ACTIVE
    val paused = status == ProtectionStatus.PAUSED
    val borderColor by animateColorAsState(
        targetValue = when (status) {
            ProtectionStatus.ACTIVE -> CirculoPalette.AuraJade.copy(alpha = 0.34f)
            ProtectionStatus.PAUSED -> CirculoPalette.AuraAmber.copy(alpha = 0.38f)
            else -> CirculoPalette.HeroObsidianBorder
        },
        animationSpec = tween(420),
        label = "Borda do cartão",
    )

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = CirculoPalette.HeroObsidian,
        contentColor = CirculoPalette.HeroTextPrimary,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth().animateContentSize(),
    ) {
        Box(Modifier.fillMaxWidth()) {
            // Atmospheric Nano Banana 3 backdrop smoothly crossfading between active jade & paused amber
            Crossfade(
                targetState = active,
                animationSpec = tween(520),
                label = "Fundo atmosférico",
                modifier = Modifier.matchParentSize(),
            ) { isActive ->
                Image(
                    painter = painterResource(
                        if (isActive) R.drawable.hero_shield_active else R.drawable.hero_shield_paused,
                    ),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alpha = if (isActive) 0.42f else 0.34f,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Carefully calibrated obsidian scrim guaranteeing >11:1 text contrast everywhere
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to CirculoPalette.HeroObsidian.copy(alpha = 0.56f),
                            0.42f to CirculoPalette.HeroObsidian.copy(alpha = 0.68f),
                            0.74f to CirculoPalette.HeroObsidian.copy(alpha = 0.90f),
                            1.0f to CirculoPalette.HeroObsidian.copy(alpha = 0.96f),
                        ),
                    ),
            )

            Column(
                Modifier.fillMaxWidth().padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HeroStatusPill(status)
                    Surface(
                        onClick = onShieldBadgeClick,
                        shape = RoundedCornerShape(50),
                        color = if (state.health.isFullShield) {
                            CirculoPalette.HeroPillActiveBg.copy(alpha = 0.92f)
                        } else {
                            CirculoPalette.HeroPillPausedBg.copy(alpha = 0.92f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (state.health.isFullShield) {
                                CirculoPalette.AuraJade.copy(alpha = 0.35f)
                            } else {
                                CirculoPalette.AuraAmber.copy(alpha = 0.4f)
                            },
                        ),
                    ) {
                        Row(
                            Modifier.heightIn(min = 38.dp).padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                if (state.health.isFullShield) CirculoIcons.Shield else CirculoIcons.ShieldAlert,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = if (state.health.isFullShield) CirculoPalette.HeroPillActiveText else CirculoPalette.HeroPillPausedText,
                            )
                            Text(
                                "Blindagem ${state.health.activeLayersCount}/${state.health.totalLayersCount}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (state.health.isFullShield) CirculoPalette.HeroPillActiveText else CirculoPalette.HeroPillPausedText,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
                ProtectionDial(status)

                Text(
                    when (status) {
                        ProtectionStatus.ACTIVE -> "Seu círculo está ativo."
                        ProtectionStatus.PAUSED -> "Uma pausa, com retorno."
                        ProtectionStatus.UNSUPPORTED -> "Filtro indisponível."
                        ProtectionStatus.OFF -> "Proteção desligada."
                        ProtectionStatus.NEEDS_ROLE -> "Ative seu escudo."
                    },
                    style = MaterialTheme.typography.titleLarge,
                    color = CirculoPalette.HeroTextPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    when (status) {
                        ProtectionStatus.ACTIVE -> if (state.health.contactsGranted) {
                            "Verificação estrita de DDD ativa. Apenas contatos da agenda tocam."
                        } else {
                            "Filtro nativo ativo. Ative a Blindagem completa para fechar falhas de DDD."
                        }
                        ProtectionStatus.PAUSED -> {
                            val minutes = ((state.settings.pauseUntilMillis - now).coerceAtLeast(0) + 59_999) / 60_000
                            "Todas as chamadas podem tocar. Volta em ${if (minutes >= 60) "${minutes / 60}h ${minutes % 60}min" else "${minutes}min"}."
                        }
                        ProtectionStatus.UNSUPPORTED -> "Este aparelho não oferece o filtro de chamadas necessário."
                        else -> "Ative para rejeitar ligações de números fora da sua agenda."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = CirculoPalette.HeroTextMuted,
                )
                Spacer(Modifier.height(20.dp))

                HeroPrimaryAction(
                    text = when {
                        active -> "Pausar proteção"
                        paused -> "Retomar proteção"
                        status == ProtectionStatus.UNSUPPORTED -> "Entender os limites"
                        state.settings.enabled && !state.roleHeld -> "Restaurar proteção"
                        else -> "Ativar meu círculo"
                    },
                    icon = if (active) CirculoIcons.Pause else CirculoIcons.Arrow,
                    status = status,
                    busy = state.busy,
                    onClick = onPrimaryClick,
                )
            }
        }
    }
}

@Composable
private fun HeroStatusPill(status: ProtectionStatus) {
    val (bg, fg) = when (status) {
        ProtectionStatus.ACTIVE -> CirculoPalette.HeroPillActiveBg to CirculoPalette.HeroPillActiveText
        ProtectionStatus.PAUSED -> CirculoPalette.HeroPillPausedBg to CirculoPalette.HeroPillPausedText
        else -> CirculoPalette.HeroPillAlertBg to CirculoPalette.HeroPillAlertText
    }
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(bg.copy(alpha = 0.92f))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (status == ProtectionStatus.ACTIVE) {
            Icon(CirculoIcons.Check, null, Modifier.size(13.dp), tint = fg)
        } else {
            Box(Modifier.size(6.dp).clip(CircleShape).background(fg))
        }
        Text(status.label, style = MaterialTheme.typography.labelMedium, color = fg)
    }
}

@Composable
private fun ProtectionDial(status: ProtectionStatus) {
    val active = status == ProtectionStatus.ACTIVE
    val paused = status == ProtectionStatus.PAUSED
    val animatorsEnabled = remember { ValueAnimator.areAnimatorsEnabled() }
    val progress by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(620, easing = FastOutSlowInEasing),
        label = "Fechar círculo",
    )

    // Subtle living aura breath ONLY while active and when system animators are enabled.
    val breathScale = if (active && animatorsEnabled) {
        val infinite = rememberInfiniteTransition(label = "Respiração do círculo")
        infinite.animateFloat(
            initialValue = 0.97f,
            targetValue = 1.03f,
            animationSpec = infiniteRepeatable(
                animation = tween(3600, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "Pulso suave",
        ).value
    } else {
        1f
    }

    val ringPrimary by animateColorAsState(
        targetValue = when {
            active -> CirculoPalette.AuraJade
            paused -> CirculoPalette.AuraAmber
            else -> CirculoPalette.HeroTextMuted
        },
        animationSpec = tween(420),
        label = "Cor do anel",
    )
    val ringSecondary by animateColorAsState(
        targetValue = when {
            active -> CirculoPalette.AuraTeal
            paused -> CirculoPalette.AuraAmber.copy(alpha = 0.65f)
            else -> CirculoPalette.AuraCoral.copy(alpha = 0.75f)
        },
        animationSpec = tween(420),
        label = "Cor secundária do anel",
    )

    Box(
        Modifier
            .fillMaxWidth()
            .height(172.dp)
            .clearAndSetSemantics {
                contentDescription = "Proteção ${status.label.lowercase(Locale.getDefault())}"
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(154.dp)) {
            val radius = size.minDimension / 2
            val center = Offset(size.width / 2, size.height / 2)

            // Soft additive radial aura glow (hue-shifted jade/teal when active)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ringPrimary.copy(alpha = if (active) 0.24f else 0.12f),
                        ringSecondary.copy(alpha = if (active) 0.08f else 0.03f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = radius * breathScale,
                ),
                radius = radius * breathScale,
                center = center,
            )

            // Outer architectural glass hair-ring
            drawCircle(
                color = CirculoPalette.HeroTextPrimary.copy(alpha = 0.14f),
                radius = radius - 2.dp.toPx(),
                style = Stroke(1.dp.toPx()),
            )

            // Inner obsidian core circle
            drawCircle(
                color = CirculoPalette.HeroObsidian.copy(alpha = 0.72f),
                radius = radius - 24.dp.toPx(),
            )
            drawCircle(
                color = ringPrimary.copy(alpha = if (active) 0.28f else 0.14f),
                radius = radius - 24.dp.toPx(),
                style = Stroke(1.dp.toPx()),
            )

            // Main morphing protective arc (hue-shifted gradient sweep)
            val inset = 14.dp.toPx()
            val arcBrush = Brush.linearGradient(
                colors = listOf(ringPrimary, ringSecondary, ringPrimary),
                start = Offset(0f, 0f),
                end = Offset(size.width, size.height),
            )
            drawArc(
                brush = arcBrush,
                startAngle = -58f - progress * 32f,
                sweepAngle = 278f + 82f * progress,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(size.width - inset * 2, size.height - inset * 2),
                style = Stroke(3.dp.toPx(), cap = StrokeCap.Round),
            )

            // Signature orbital node dots
            drawCircle(ringPrimary, 3.6.dp.toPx(), Offset(size.width * .79f, size.height * .20f))
            drawCircle(
                CirculoPalette.HeroTextPrimary.copy(alpha = 0.35f),
                2.dp.toPx(),
                Offset(size.width * .08f, size.height * .72f),
            )
        }

        Icon(
            imageVector = when {
                active -> CirculoIcons.Check
                paused -> CirculoIcons.Pause
                else -> CirculoIcons.Power
            },
            contentDescription = null,
            modifier = Modifier
                .size(38.dp)
                .graphicsLayer { scaleX = 1f + progress * 0.12f; scaleY = scaleX },
            tint = if (active) CirculoPalette.AuraJade else CirculoPalette.HeroTextPrimary,
        )
    }
}

@Composable
private fun HeroPrimaryAction(
    text: String,
    icon: ImageVector,
    status: ProtectionStatus,
    busy: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        if (pressed) .98f else 1f,
        tween(140, easing = FastOutSlowInEasing),
        label = "Resposta ao pressionar",
    )

    val (container, content) = when (status) {
        ProtectionStatus.ACTIVE -> Color(0xFF222E27) to CirculoPalette.HeroTextPrimary
        ProtectionStatus.PAUSED -> CirculoPalette.HeroCtaPausedBg to CirculoPalette.HeroCtaPausedFg
        else -> CirculoPalette.HeroCtaActiveBg to CirculoPalette.HeroCtaActiveFg
    }

    Button(
        onClick = onClick,
        enabled = !busy,
        shape = RoundedCornerShape(16.dp),
        interactionSource = interaction,
        border = if (status == ProtectionStatus.ACTIVE) {
            BorderStroke(1.dp, CirculoPalette.AuraJade.copy(alpha = 0.35f))
        } else {
            null
        },
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = container.copy(alpha = 0.45f),
            disabledContentColor = content.copy(alpha = 0.6f),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .graphicsLayer { scaleX = pressScale; scaleY = pressScale },
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 15.dp),
    ) {
        Text(if (busy) "Salvando…" else text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        if (busy) {
            CircularProgressIndicator(Modifier.size(19.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
        } else {
            Icon(icon, null, Modifier.size(20.dp))
        }
    }
}

@Composable
private fun ShieldHealthBannerCard(
    health: ShieldHealth,
    onOpenShield: () -> Unit,
    onTestNumber: () -> Unit,
) {
    val isComplete = health.isFullShield
    val accent = if (isComplete) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
    val container = if (isComplete) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainer

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = container,
        border = BorderStroke(
            1.dp,
            if (isComplete) MaterialTheme.colorScheme.outlineVariant else accent.copy(alpha = 0.45f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (isComplete) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.tertiaryContainer,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (isComplete) CirculoIcons.Shield else CirculoIcons.ShieldAlert,
                        contentDescription = null,
                        modifier = Modifier.size(21.dp),
                        tint = if (isComplete) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        if (isComplete) "Blindagem completa" else "Evite chamadas furando o bloqueio",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        if (isComplete) {
                            "Filtro nativo, DDD estrito, bateria livre e escudo reserva ativos."
                        } else {
                            val missing = health.totalLayersCount - health.activeLayersCount
                            "$missing ${if (missing == 1) "ajuste recomendado" else "ajustes recomendados"} para bloquear números fora da agenda e ocultos."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Segmented 4-layer readiness bar
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val statuses = listOf(
                    health.roleHeld,
                    health.contactsGranted,
                    health.batteryUnrestricted && !health.backgroundRestricted,
                    health.fallbackPermissionsGranted,
                )
                statuses.forEach { ok ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                    )
                }
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (isComplete) {
                    OutlinedButton(
                        onClick = onOpenShield,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Text("Ver camadas", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    Button(
                        onClick = onOpenShield,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Text("Blindar agora", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                OutlinedButton(
                    onClick = onTestNumber,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Icon(CirculoIcons.SearchCheck, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Testar", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    value: String,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)),
        modifier = modifier.heightIn(min = 82.dp),
    ) {
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(value, style = MaterialTheme.typography.titleLarge, color = accent, maxLines = 1)
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
            )
        }
    }
}

@Composable
private fun SetupSheetContent(
    busy: Boolean,
    onAllowRole: () -> Unit,
) {
    EditorialArtworkBanner(
        drawableRes = R.drawable.illustration_shield_setup,
        description = "Cúpula translúcida representando a proteção do Círculo",
    )
    SheetTitle("Seu círculo,\nsuas regras.")
    Text(
        "Escolha o Círculo como app de identificação e bloqueio na próxima tela do Android.",
        style = MaterialTheme.typography.bodyLarge,
    )
    ExplanationRow(
        CirculoIcons.Contacts,
        "Na sua agenda? Pode tocar.",
        "Seus contatos continuam ligando normalmente, com validação estrita de DDD.",
    )
    ExplanationRow(
        CirculoIcons.PhoneOff,
        "Fora dela? Fica em silêncio.",
        "Números desconhecidos e ocultos são rejeitados sem interromper seu dia.",
    )
    PrimaryAction("Permitir no Android", CirculoIcons.Arrow, busy, onClick = onAllowRole)
    Text(
        "Sem internet. Sem cadastro. Tudo no seu aparelho.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun ShieldSheetContent(
    health: ShieldHealth,
    requestRole: () -> Unit,
    requestContacts: () -> Unit,
    requestBattery: () -> Unit,
    requestFallback: () -> Unit,
    openAppSettings: () -> Unit,
    openTestNumber: () -> Unit,
    onDone: () -> Unit,
) {
    EditorialArtworkBanner(
        drawableRes = R.drawable.illustration_shield_setup,
        description = "Escudo de vidro esmeralda filtrando chamadas externas",
    )
    SheetTitle("Blindagem do\nseu aparelho.")
    Text(
        "Complete as 4 camadas para impedir que números fora da agenda ou ocultos furem o bloqueio em qualquer fabricante.",
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    ShieldLayerCard(
        icon = CirculoIcons.Shield,
        title = "1. Filtro de chamadas do Android",
        description = if (health.roleHeld) {
            "Círculo definido como app oficial de bloqueio."
        } else {
            "Obrigatório: autorize o Círculo a filtrar chamadas antes de tocar."
        },
        ok = health.roleHeld,
        actionLabel = "Ativar filtro",
        onAction = requestRole,
    )

    ShieldLayerCard(
        icon = CirculoIcons.Contacts,
        title = "2. Agenda estrita (Brasil e DDD)",
        description = if (health.contactsGranted) {
            val countLabel = if (health.indexedContactsCount == 1) "1 número indexado" else "${health.indexedContactsCount} números indexados"
            "Ativa localmente ($countLabel). Fecha a brecha de 7 dígitos do Android."
        } else {
            "Recomendado: evita que spam de outro DDD com final parecido fure o bloqueio. Leitura 100% offline."
        },
        ok = health.contactsGranted,
        actionLabel = "Ativar agenda estrita",
        onAction = requestContacts,
    )

    val batteryOk = health.batteryUnrestricted && !health.backgroundRestricted
    ShieldLayerCard(
        icon = CirculoIcons.Battery,
        title = "3. Bateria sem restrições",
        description = if (batteryOk) {
            "O sistema não vai adormecer o Círculo em segundo plano."
        } else if (health.backgroundRestricted) {
            "Restrição de segundo plano ativa! Abra Ajustes do app > Bateria > Sem restrições."
        } else {
            "Impede Samsung, Xiaomi e Motorola de atrasar ou matar o bloqueador quando o telefone está em repouso."
        },
        ok = batteryOk,
        actionLabel = if (health.backgroundRestricted) "Abrir ajustes do app" else "Liberar bateria",
        onAction = if (health.backgroundRestricted) openAppSettings else requestBattery,
    )

    ShieldLayerCard(
        icon = CirculoIcons.Layers,
        title = "4. Escudo reforçado (2ª camada)",
        description = if (health.fallbackPermissionsGranted) {
            "Ativo: rejeita números ocultos/privados e chamadas que escaparem em Dual-SIM ou VoLTE."
        } else {
            "Recomendado: fecha a brecha de chamadas com número oculto e falhas de Dual-SIM/operadora."
        },
        ok = health.fallbackPermissionsGranted,
        actionLabel = "Ativar 2ª camada",
        onAction = requestFallback,
    )

    Notice("Se usar Samsung (Smart Call) ou Google Telefone, desative o bloqueio de spam integrado deles para não competir com o Círculo.")

    OutlinedButton(
        onClick = openTestNumber,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        shape = RoundedCornerShape(14.dp),
    ) {
        Icon(CirculoIcons.SearchCheck, null, Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text("Testar se um número seria bloqueado")
    }
    PrimaryAction("Concluir", CirculoIcons.Check, false, onClick = onDone)
}

@Composable
private fun ShieldLayerCard(
    icon: ImageVector,
    title: String,
    description: String,
    ok: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (ok) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (ok) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        icon,
                        null,
                        Modifier.size(19.dp),
                        tint = if (ok) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (ok) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer,
                ) {
                    Text(
                        if (ok) "Ativa" else "Pendente",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (ok) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!ok) {
                Button(
                    onClick = onAction,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NumberSimulatorSheetContent(
    state: CirculoState,
    onSimulate: (String) -> Unit,
    onOpenShield: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }

    SheetTitle("Testar um número.")
    Text(
        "Digite um número que ligou para você e veja agora se o Círculo bloquearia ou permitiria — usando as regras reais do aparelho.",
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        label = { Text("Número de telefone") },
        placeholder = { Text("Ex.: (11) 99999-0000 ou 0303 123 4567") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onSimulate(query) }),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    )

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("0303 123 4567", "(21) 98765-4321", "Oculto").forEach { sample ->
            AssistChip(
                onClick = { query = sample; onSimulate(sample) },
                label = { Text(sample) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }

    PrimaryAction("Simular chamada", CirculoIcons.SearchCheck, false) {
        onSimulate(query)
    }

    state.simulation?.let { sim ->
        val wouldBlock = sim.result.decision == CallDecision.BLOCK
        val bg = if (wouldBlock) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer
        val fg = if (wouldBlock) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onTertiaryContainer

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = bg,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (wouldBlock) "BLOQUEARIA ESTA CHAMADA" else "PERMITIRIA ESTA CHAMADA",
                    style = MaterialTheme.typography.labelLarge,
                    color = fg,
                )
                Text(
                    sim.query,
                    style = MaterialTheme.typography.titleMedium,
                    color = fg,
                )
                Text(
                    when {
                        wouldBlock -> sim.result.blockReason?.label ?: "Fora da agenda"
                        sim.result.matchedContactName?.isNotBlank() == true ->
                            "Encontrado na agenda: ${sim.result.matchedContactName}"
                        else -> sim.result.allowReason?.label ?: "Permitida"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = fg.copy(alpha = 0.88f),
                )
                if (!sim.usedStrictContacts && !state.health.contactsGranted) {
                    Text(
                        "Obs.: sem a permissão local de Contatos, a simulação não consegue consultar sua agenda.",
                        style = MaterialTheme.typography.labelMedium,
                        color = fg.copy(alpha = 0.8f),
                    )
                }
            }
        }
    }

    if (!state.health.isFullShield) {
        TextButton(onClick = onOpenShield, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text("Conferir blindagem do aparelho (${state.health.activeLayersCount}/${state.health.totalLayersCount})")
        }
    }
}

@Composable
private fun DiagnosticsSheetContent(
    events: List<ScreeningEvent>,
    health: ShieldHealth,
    onOpenShield: () -> Unit,
    onDone: () -> Unit,
) {
    SheetTitle("Diagnóstico local.")
    Text(
        "Mostra as últimas chamadas que realmente chegaram ao Círculo. Se um spam tocou e não aparece aqui, o fabricante ou a bateria impediu o serviço de responder.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    if (!health.isFullShield) {
        Notice("Blindagem atual: ${health.activeLayersCount} de ${health.totalLayersCount} camadas ativas.")
        OutlinedButton(
            onClick = onOpenShield,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shape = RoundedCornerShape(12.dp),
        ) {
            Text("Completar blindagem")
        }
    }

    if (events.isEmpty()) {
        Notice("Nenhuma chamada recebida pelo Círculo ainda. Faça uma ligação de outro número para testar.")
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            events.take(15).forEach { ev ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(
                                    if (ev.blocked) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.tertiary,
                                ),
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(formatNumber(ev.number), style = MaterialTheme.typography.titleMedium)
                            Text(
                                ev.detail,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            shortDate(ev.timestamp).replace(" · ", "\n"),
                            style = MaterialTheme.typography.labelMedium,
                            textAlign = TextAlign.End,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    PrimaryAction("Fechar", CirculoIcons.Check, false, onClick = onDone)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HistoryScreen(
    state: CirculoState,
    now: Long,
    detail: (BlockedCall) -> Unit,
    clear: () -> Unit,
    openDiagnostics: () -> Unit,
    retry: () -> Unit,
) {
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val today = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
    val visibleCalls = state.calls.filter { call ->
        val date = Instant.ofEpochMilli(call.timestamp).atZone(ZoneId.systemDefault()).toLocalDate()
        when (filter) {
            1 -> date == today
            2 -> !date.isBefore(today.minusDays(6))
            3 -> call.reason == CallBlockReason.HIDDEN_NUMBER ||
                call.reason == CallBlockReason.FALLBACK_HIDDEN_NUMBER ||
                call.number.isBlank()
            else -> true
        }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 24.dp, vertical = 18.dp)) {
        item {
            Text("Histórico", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(8.dp))
            Text(
                "Um registro do que ficou em silêncio.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Todas", "Hoje", "7 dias", "Ocultos").forEachIndexed { index, label ->
                    FilterChip(
                        selected = filter == index,
                        onClick = { filter = index },
                        label = { Text(label) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            if (!state.settings.keepHistory) {
                Notice("O histórico está pausado. Os bloqueios continuam, mas os próximos não serão guardados.")
            }
        }

        when {
            state.historyLoading -> item { HistoryLoading() }
            state.historyError -> item { HistoryError(retry) }
            visibleCalls.isEmpty() -> item { EmptyHistory(compact = false, filtered = filter != 0) }
            else -> {
                val grouped = visibleCalls.groupBy { Instant.ofEpochMilli(it.timestamp).atZone(ZoneId.systemDefault()).toLocalDate() }
                grouped.forEach { (date, calls) ->
                    item(key = date.toString()) {
                        Text(
                            dayLabel(date, today),
                            modifier = Modifier.padding(top = 20.dp, bottom = 8.dp).semantics { heading() },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    items(calls, key = { it.id }) { call -> CallRow(call, Modifier.animateItem()) { detail(call) } }
                }
            }
        }

        item {
            Spacer(Modifier.height(22.dp))
            Text(
                "Até 200 registros dos últimos 30 dias. O histórico do Android é independente.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(onClick = openDiagnostics, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(CirculoIcons.SearchCheck, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Diagnóstico")
                }
                if (state.calls.isNotEmpty()) {
                    TextButton(onClick = clear, enabled = !state.busy, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(CirculoIcons.Trash, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Apagar histórico")
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    state: CirculoState,
    status: ProtectionStatus,
    activate: () -> Unit,
    pause: () -> Unit,
    openShield: () -> Unit,
    openTestNumber: () -> Unit,
    openDiagnostics: () -> Unit,
    toggleBlockHidden: (Boolean) -> Unit,
    toggleFallbackShield: (Boolean) -> Unit,
    appearance: () -> Unit,
    haptics: (Boolean) -> Unit,
    keepHistory: (Boolean) -> Unit,
    clear: () -> Unit,
    privacy: () -> Unit,
    limits: () -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 24.dp, vertical = 18.dp)) {
        item {
            Text("Do seu jeito.", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(8.dp))
            Text("Ajuste o Círculo ao seu ritmo.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(22.dp))

            SettingsGroup("Proteção e blindagem") {
                SettingsRow(
                    CirculoIcons.Shield,
                    "Filtro de chamadas",
                    status.label,
                    onClick = if (status == ProtectionStatus.ACTIVE) pause else activate,
                )
                SettingsRow(
                    if (state.health.isFullShield) CirculoIcons.Layers else CirculoIcons.ShieldAlert,
                    "Blindagem do aparelho",
                    "${state.health.activeLayersCount} de ${state.health.totalLayersCount} camadas ativas",
                    onClick = openShield,
                )
                SettingsToggle(
                    CirculoIcons.PhoneOff,
                    "Bloquear números ocultos",
                    "Rejeitar chamadas com identificador privado ou restrito.",
                    state.settings.blockHiddenNumbers,
                    !state.busy,
                    toggleBlockHidden,
                )
                SettingsToggle(
                    CirculoIcons.Battery,
                    "Escudo reforçado (2ª camada)",
                    if (state.health.fallbackPermissionsGranted) {
                        "Proteção reserva ativa para números ocultos e Dual-SIM."
                    } else {
                        "Toque para conceder permissões locais da 2ª camada."
                    },
                    state.settings.fallbackShieldEnabled && state.health.fallbackPermissionsGranted,
                    !state.busy,
                    toggleFallbackShield,
                )
                SettingsRow(
                    CirculoIcons.SearchCheck,
                    "Testar um número",
                    "Simule se uma ligação seria bloqueada agora.",
                    onClick = openTestNumber,
                )
                SettingsRow(
                    CirculoIcons.Info,
                    "Como funciona",
                    "Conheça as camadas e dicas para Samsung/Xiaomi.",
                    showDivider = false,
                    onClick = limits,
                )
            }

            Spacer(Modifier.height(20.dp))
            SettingsGroup("Experiência") {
                SettingsRow(CirculoIcons.Moon, "Aparência", state.settings.appearance.label(), onClick = appearance)
                SettingsToggle(
                    CirculoIcons.Touch,
                    "Resposta ao toque",
                    "Confirmações suaves nas ações principais.",
                    state.settings.haptics,
                    !state.busy,
                    haptics,
                    showDivider = false,
                )
            }

            Spacer(Modifier.height(20.dp))
            SettingsGroup("Privacidade e dados") {
                SettingsToggle(
                    CirculoIcons.History,
                    "Guardar histórico",
                    "Até 200 bloqueios dos últimos 30 dias neste aparelho.",
                    state.settings.keepHistory,
                    !state.busy,
                    keepHistory,
                )
                SettingsRow(
                    CirculoIcons.SearchCheck,
                    "Registro de diagnóstico",
                    "Ver últimas chamadas recebidas pelo filtro.",
                    onClick = openDiagnostics,
                )
                SettingsRow(
                    CirculoIcons.Trash,
                    "Apagar histórico",
                    "Remover os registros locais do Círculo.",
                    enabled = (state.calls.isNotEmpty() || state.events.isNotEmpty()) && !state.busy,
                    onClick = clear,
                )
                SettingsRow(
                    CirculoIcons.Lock,
                    "Seus dados",
                    "100% no aparelho, sem permissão de internet.",
                    showDivider = false,
                    onClick = privacy,
                )
            }

            Spacer(Modifier.height(28.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BrandMark(Modifier.size(20.dp))
                Text("Círculo 1.2.0", style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.height(6.dp))
            Text("Menos interrupções. Mais presença.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun EditorialArtworkBanner(
    drawableRes: Int,
    description: String,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(148.dp)
            .clip(RoundedCornerShape(18.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
    ) {
        Image(
            painter = painterResource(drawableRes),
            contentDescription = description,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.72f to Color.Transparent,
                        1.0f to CirculoPalette.HeroObsidian.copy(alpha = 0.45f),
                    ),
                ),
        )
    }
}

@Composable
private fun BrandMark(modifier: Modifier = Modifier) {
    val ringColor = MaterialTheme.colorScheme.onSurface
    val dotColor = MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        drawArc(
            color = ringColor,
            startAngle = -62f,
            sweepAngle = 304f,
            useCenter = false,
            topLeft = Offset(2.dp.toPx(), 2.dp.toPx()),
            size = Size(size.width - 4.dp.toPx(), size.height - 4.dp.toPx()),
            style = Stroke(2.1.dp.toPx(), cap = StrokeCap.Round),
        )
        drawCircle(dotColor, 2.3.dp.toPx(), Offset(size.width * .75f, size.height * .21f))
    }
}

@Composable
private fun PrimaryAction(
    text: String,
    icon: ImageVector,
    busy: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        if (pressed) .98f else 1f,
        tween(140, easing = FastOutSlowInEasing),
        label = "Resposta ao pressionar",
    )
    Button(
        onClick = onClick,
        enabled = enabled && !busy,
        shape = RoundedCornerShape(16.dp),
        interactionSource = interaction,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .graphicsLayer { scaleX = pressScale; scaleY = pressScale },
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 15.dp),
    ) {
        Text(if (busy) "Salvando…" else text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        if (busy) CircularProgressIndicator(Modifier.size(19.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
        else Icon(icon, null, Modifier.size(20.dp))
    }
}

@Composable
private fun SheetTitle(text: String) =
    Text(text, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })

@Composable
private fun ExplanationRow(icon: ImageVector, title: String, body: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(icon, null, Modifier.padding(top = 3.dp).size(22.dp), tint = MaterialTheme.colorScheme.primary)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Notice(text: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
    ) {
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(CirculoIcons.Info, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CallRow(call: BlockedCall, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 68.dp)
                .clickable(role = Role.Button, onClickLabel = "Ver detalhes do bloqueio", onClick = onClick)
                .padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(CirculoIcons.PhoneOff, null, Modifier.size(19.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(formatNumber(call.number), style = MaterialTheme.typography.titleMedium)
                Text(call.reason.label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                shortDate(call.timestamp).replace(" · ", "\n"),
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.End,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    }
}

@Composable
private fun EmptyHistory(compact: Boolean, filtered: Boolean = false) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = if (compact) 16.dp else 28.dp),
        horizontalAlignment = if (compact) Alignment.Start else Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!compact) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp)),
            ) {
                Image(
                    painter = painterResource(R.drawable.illustration_calm_silence),
                    contentDescription = "Superfície calma de água em recipiente de vidro escuro",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(Modifier.height(4.dp))
        }
        Text(
            if (filtered) "Nada neste período." else "Tudo em silêncio por enquanto.",
            style = MaterialTheme.typography.titleMedium,
            textAlign = if (compact) TextAlign.Start else TextAlign.Center,
        )
        Text(
            if (filtered) "Tente outro período para ver seus registros." else "Quando uma chamada fora da agenda for rejeitada, ela aparece aqui.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = if (compact) TextAlign.Start else TextAlign.Center,
        )
    }
}

@Composable
private fun HistoryLoading() {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        Text("Lendo o histórico deste aparelho…", style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun HistoryError(retry: () -> Unit) {
    Column(Modifier.padding(vertical = 16.dp)) {
        Text("Não foi possível ler o histórico. O filtro de chamadas continua independente dele.", style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = retry, modifier = Modifier.heightIn(min = 48.dp)) { Text("Tentar novamente") }
    }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(
        title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 2.dp, bottom = 10.dp).semantics { heading() },
    )
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
    ) {
        Column(Modifier.padding(horizontal = 16.dp), content = content)
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean = true,
    showDivider: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, Modifier.size(21.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else .5f))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else .5f))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(CirculoIcons.Chevron, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (showDivider) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .6f))
}

@Composable
private fun SettingsToggle(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onChecked: (Boolean) -> Unit,
    showDivider: Boolean = true,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 68.dp).padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, Modifier.size(21.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChecked,
            enabled = enabled,
            modifier = Modifier.semantics { contentDescription = title },
        )
    }
    if (showDivider) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .6f))
}

private fun Appearance.label() = when (this) {
    Appearance.SYSTEM -> "Acompanhar o sistema"
    Appearance.LIGHT -> "Claro"
    Appearance.DARK -> "Escuro"
}

private fun formatNumber(number: String): String {
    if (number.isBlank()) return "Número oculto ou restrito"
    val country = Locale.getDefault().country.ifBlank { "BR" }
    val primary = PhoneNumberUtils.formatNumber(number, country)
    if (!primary.isNullOrBlank() && primary != number) return primary
    return PhoneNumberUtils.formatNumber(number, "BR") ?: number
}

private fun shortDate(timestamp: Long): String =
    DateTimeFormatter.ofPattern("dd/MM · HH:mm", Locale.getDefault())
        .format(Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()))

private fun fullDate(timestamp: Long): String =
    DateTimeFormatter.ofPattern("d 'de' MMMM 'de' uuuu, HH:mm", Locale.forLanguageTag("pt-BR"))
        .format(Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()))

private fun dayLabel(date: LocalDate, today: LocalDate): String = when (date) {
    today -> "Hoje"
    today.minusDays(1) -> "Ontem"
    else -> date.format(DateTimeFormatter.ofPattern("d 'de' MMMM", Locale.forLanguageTag("pt-BR")))
}
