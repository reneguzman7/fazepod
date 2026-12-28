package dev.fazepod.app

import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.fazepod.bluetooth.*
import dev.fazepod.dashboard.Dashboard
import dev.fazepod.design.FazePodTheme
import dev.fazepod.design.PodsColors
import dev.fazepod.design.SwitchRow
import dev.fazepod.design.isDark
import dev.fazepod.design.noiseModes
import dev.fazepod.diagnostics.DiagnosticsScreen
import dev.fazepod.model.*
import dev.fazepod.onboarding.OnboardingScreen
import dev.fazepod.onboarding.OnboardingStep
import dev.fazepod.popup.*
import dev.fazepod.settings.*
import dev.fazepod.tools.findRisk
import dev.fazepod.design.R as Shared

/** A connected session knows best, then the saved profile. A nearby advertisement may belong to someone else. */
internal fun modelOf(state: AirPodsState, profile: DeviceProfile?, simulated: Boolean): AppleAudioModel? {
    val own = state.model.takeIf { simulated || state.phase == ConnectionPhase.CONNECTED }
    return listOfNotNull(own, profile?.model, state.model).let { models ->
        models.firstOrNull { it != AppleAudioModel.UNKNOWN } ?: models.firstOrNull()
    }
}

private enum class Tab(val label: Int, val icon: Int) {
    HOME(R.string.tab_home, Shared.drawable.ic_tab_home),
    POPUP(R.string.tab_popup, Shared.drawable.ic_tab_popup),
    SETTINGS(R.string.tab_settings, Shared.drawable.ic_tab_settings),
}

private enum class Page { MAIN, FINDER, DIAGNOSTICS, ABOUT, LICENSES, GUIDE }

private const val INSTALLED = "installed"

class MainActivity : ComponentActivity() {
    private val app get() = application as PodsApplication
    private val pods get() = app.pods
    private val popups get() = app.popups
    private val presence get() = app.presence
    private val consent = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { refresh() }
    private val overlaySettings = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        popups.configure(popups.options.copy(overlay = Settings.canDrawOverlays(this)))
    }
    private val notificationAccess = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        refresh()
        // Android shows nothing after a second refusal, so only its settings are left.
        val mayAskAgain = Permissions.notifications.any { shouldShowRequestPermissionRationale(it) }
        if (!granted && !mayAskAgain) openNotificationSettings()
    }
    private var allowed by mutableStateOf(false)
    private var notifications by mutableStateOf(false)
    private var associated by mutableStateOf(false)
    private var presenceFailed by mutableStateOf(false)
    private var batteryExempt by mutableStateOf(false)
    private var cycle by mutableStateOf(emptyList<NoiseControlMode>())
    private var devices by mutableStateOf(emptyList<Pair<String, String>>())
    /** Changes with every update of the app. */
    private val installed by lazy { packageManager.getPackageInfo(packageName, 0).lastUpdateTime }

    private fun refresh() {
        allowed = Permissions.radio.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
        devices = if (allowed) pods.devices() else emptyList()
        pods.enable(allowed)
        pods.address.value?.takeIf { allowed }?.let {
            presence.observe(it, keep = pods.profiles.value.map { profile -> profile.address })
            associated = presence.associated(it)
        }
        notifications = getSystemService(NotificationManager::class.java).areNotificationsEnabled()
        batteryExempt = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
        popups.refresh()
    }

    private fun allowNotifications() {
        val permission = Permissions.notifications.firstOrNull()
        if (permission != null && checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
            notificationAccess.launch(permission)
        } else {
            openNotificationSettings()
        }
    }

    private fun openNotificationSettings() = startActivity(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
    )

    private fun associate(address: String) {
        presenceFailed = false
        presence.associate(address, launch = { consent.launch(IntentSenderRequest.Builder(it).build()) }) { created ->
            associated = created
            presenceFailed = !created
        }
    }

    override fun onStart() {
        super.onStart()
        pods.visible(true)
        popups.visible(true)
        app.updateWidgets() // The language may have changed.
    }

    override fun onStop() {
        popups.visible(false)
        pods.visible(false)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        refresh() // Enables the session, which recover needs.
        pods.recover()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(INSTALLED, installed)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        // Another version may have saved a tab or a page that no longer exists, and reading it would crash.
        super.onCreate(savedInstanceState?.takeIf { it.getLong(INSTALLED) == installed })
        cycle = app.preferences.tileCycle
        // Whoever already chose their AirPods does not need the guide.
        val first = if (app.preferences.onboarded || pods.address.value != null) Page.MAIN else Page.GUIDE
        setContent {
            var page by rememberSaveable { mutableStateOf(first) }
            // Kept here, so that closing a page returns to the tab that opened it.
            var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
            val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
                refresh()
            }
            val dark = app.appearance.isDark()
            LaunchedEffect(dark) {
                val clear = android.graphics.Color.TRANSPARENT
                val bars = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
                enableEdgeToEdge(bars, bars)
            }
            FazePodTheme(app.appearance) {
                Box(Modifier.fillMaxSize()) {
                    if (page == Page.MAIN) {
                        Main(tab, { tab = it }, { requestAccess(request) }) { page = it }
                    } else {
                        Surface(Modifier.fillMaxSize()) {
                            Box(Modifier.safeDrawingPadding()) {
                                when (page) {
                                    Page.FINDER -> Finder { page = Page.MAIN }
                                    Page.DIAGNOSTICS -> DiagnosticsPage { page = Page.MAIN }
                                    Page.ABOUT -> About({ page = Page.LICENSES }) { page = Page.MAIN }
                                    Page.LICENSES -> {
                                        BackHandler { page = Page.ABOUT }
                                        LicensesScreen { page = Page.ABOUT }
                                    }
                                    else -> Guide({ requestAccess(request) }) {
                                        app.preferences.onboarded = true
                                        page = Page.MAIN
                                    }
                                }
                            }
                        }
                    }
                    BackHandler(popups.card != null) { popups.dismiss() }
                    if (popups.card != null) {
                        Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = .52f))
                            .clickable { popups.dismiss() })
                    }
                    Box(Modifier.align(Alignment.BottomCenter).safeDrawingPadding().imePadding()) {
                        BatteryPopup(popups.card, popups.options.animate) { popups.dismiss() }
                    }
                }
            }
        }
    }

    @Composable
    private fun Main(tab: Tab, select: (Tab) -> Unit, ask: () -> Unit, open: (Page) -> Unit) {
        val fake by pods.fake.collectAsStateWithLifecycle()
        val state by pods.state.collectAsStateWithLifecycle()
        val pause by pods.pause.collectAsStateWithLifecycle()
        val resume by pods.resume.collectAsStateWithLifecycle()
        val address by pods.address.collectAsStateWithLifecycle()
        val commands by pods.commands.collectAsStateWithLifecycle()
        val profile by pods.activeProfile.collectAsStateWithLifecycle()
        val capabilities by pods.capabilities.collectAsStateWithLifecycle()
        val alert by app.alerts.threshold.collectAsStateWithLifecycle()
        val needsReconnect by pods.needsReconnect.collectAsStateWithLifecycle()
        val model = modelOf(state, profile, fake)
        BackHandler(tab != Tab.HOME) { select(Tab.HOME) }
        // Scaffold leaves out display cutouts by default.
        val bars = WindowInsets.systemBars.union(WindowInsets.displayCutout)
        Scaffold(bottomBar = { Tabs(tab, bars, select) }, contentWindowInsets = bars) { padding ->
            Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
                when (tab) {
                    Tab.HOME -> Dashboard(
                        state, commands, model, capabilities, if (fake) null else deviceName(profile, address),
                        pods::noise, pods::awareness,
                        onFind = { open(Page.FINDER) },
                        onReconnect = if (needsReconnect) pods::reconnect else null,
                        simulated = fake,
                        setup = { if (!fake) HomeSetup(address, ask) },
                        footer = { DebugFooter(pods) },
                    )
                    Tab.POPUP -> Popups(fake, address)
                    Tab.SETTINGS -> SettingsScreen(
                        SettingsState(
                            pause = pause, resume = resume, simulated = fake, cycle = cycle,
                            modes = if (model == null || model == AppleAudioModel.UNKNOWN) NoiseControlMode.entries
                            else noiseModes(model, state.noise),
                            alert = alert, notifications = notifications, appearance = app.appearance,
                        ),
                        actions(select, open),
                    ) {
                        if (allowed) {
                            DevicePicker(address)
                            PresenceSetup(address)
                            Pairs(address)
                        } else {
                            AccessRequest(ask)
                        }
                    }
                }
            }
        }
    }

    private fun deviceName(profile: DeviceProfile?, address: String?) =
        profile?.name ?: devices.find { it.second == address }?.first

    @Composable
    private fun DiagnosticsPage(close: () -> Unit) {
        val address by pods.address.collectAsStateWithLifecycle()
        val profile by pods.activeProfile.collectAsStateWithLifecycle()
        BackHandler(onBack = close)
        DiagnosticsScreen(pods, deviceName(profile, address), onClose = close, tools = { DebugTools(pods) })
    }

    @Composable
    private fun Guide(ask: () -> Unit, finish: () -> Unit) {
        var step by rememberSaveable { mutableStateOf(OnboardingStep.BLUETOOTH) }
        val address by pods.address.collectAsStateWithLifecycle()
        val next: () -> Unit = {
            val following = OnboardingStep.entries.getOrNull(step.ordinal + 1)
            if (following == null) {
                finish()
            } else {
                step = following
            }
        }
        BackHandler(step != OnboardingStep.BLUETOOTH) { step = OnboardingStep.entries[step.ordinal - 1] }
        OnboardingScreen(
            step = step,
            bluetoothGranted = allowed,
            associated = associated,
            associationSupported = presence.supported,
            batteryExempt = batteryExempt,
            onGrantBluetooth = ask,
            onAssociate = {
                refresh() // The earbuds may have been paired a moment ago.
                val device = address ?: pods.address.value
                if (device != null) associate(device)
                else Toast.makeText(this, R.string.no_devices, Toast.LENGTH_LONG).show()
            },
            onBatterySettings = {
                try {
                    startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                } catch (_: android.content.ActivityNotFoundException) {
                    startActivity(Intent(Settings.ACTION_SETTINGS))
                }
            },
            onNext = next,
            onSkip = next,
        )
    }

    private fun actions(select: (Tab) -> Unit, open: (Page) -> Unit) = object : SettingsActions {
        override fun pause(value: Boolean) = pods.autoPause(value)
        override fun resume(value: Boolean) = pods.autoResume(value)
        override fun cycle(value: List<NoiseControlMode>) {
            app.preferences.tileCycle = value
            this@MainActivity.cycle = app.preferences.tileCycle
        }
        override fun alert(value: Int?) {
            app.alerts.setThreshold(value)
            if (value != null && !notifications) this@MainActivity.allowNotifications()
        }
        override fun allowNotifications() = this@MainActivity.allowNotifications()
        override fun appearance(value: Appearance) { app.appearance = value }
        override fun find() = open(Page.FINDER)
        override fun reconnect() {
            pods.reconnect()
            select(Tab.HOME) // Shows how it goes.
        }
        override fun guide() = open(Page.GUIDE)
        override fun diagnostics() = open(Page.DIAGNOSTICS)
        override fun about() = open(Page.ABOUT)
    }

    @Composable
    private fun Finder(close: () -> Unit) {
        // The real session, also while simulating, because the tone sounds in real ears.
        val session by pods.session.collectAsStateWithLifecycle()
        val profile by pods.activeProfile.collectAsStateWithLifecycle()
        val playing by app.finder.playing.collectAsStateWithLifecycle()
        BackHandler(onBack = close)
        FinderScreen(
            session, modelOf(session, profile, false), playing,
            risk = { findRisk(pods.session.value, it) },
            onStart = app.finder::start,
            onStop = app.finder::stop,
            onClose = close,
            volume = app.finder::volumeFraction,
        )
    }

    @Composable
    private fun About(licenses: () -> Unit, close: () -> Unit) {
        val version = remember { packageManager.getPackageInfo(packageName, 0).versionName.orEmpty() }
        BackHandler(onBack = close)
        AboutScreen(
            version, stringResource(R.string.source_url), stringResource(R.string.privacy_url), licenses, close,
        )
    }

    /** Only with several known pairs. */
    @Composable
    private fun Pairs(address: String?) {
        val profiles by pods.profiles.collectAsStateWithLifecycle()
        val follow by pods.followsOtherPairs.collectAsStateWithLifecycle()
        if (profiles.size < 2) return
        SwitchRow(stringResource(R.string.follow_pairs), follow, onChange = pods::followOtherPairs)
        if (address != null) TextButton(onClick = { pods.forget(address); refresh() }) { Text(stringResource(R.string.forget_pair)) }
    }

    private fun requestAccess(launcher: ActivityResultLauncher<Array<String>>) =
        launcher.launch((Permissions.radio + Permissions.notifications).toTypedArray())

    @Composable
    private fun Tabs(current: Tab, bars: WindowInsets, select: (Tab) -> Unit) {
        NavigationBar(
            containerColor = PodsColors.card,
            windowInsets = bars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
        ) {
            Tab.entries.forEach { tab ->
                NavigationBarItem(
                    selected = tab == current,
                    onClick = { select(tab) },
                    icon = { Icon(painterResource(tab.icon), contentDescription = null, Modifier.size(24.dp)) },
                    label = { Text(stringResource(tab.label)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = PodsColors.onAccent, selectedTextColor = PodsColors.accent,
                        indicatorColor = PodsColors.accent,
                        unselectedIconColor = PodsColors.muted, unselectedTextColor = PodsColors.muted,
                    ),
                )
            }
        }
    }

    /** Only what still blocks the home screen. Everything else lives in the settings tab. */
    @Composable
    private fun HomeSetup(address: String?, request: () -> Unit) {
        if (!allowed) AccessRequest(request) else if (address == null) DevicePicker(null)
    }

    @Composable
    private fun AccessRequest(request: () -> Unit) {
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.permission_reason))
        Button(onClick = request) { Text(stringResource(R.string.request_permissions)) }
    }

    @Composable
    private fun Popups(fake: Boolean, address: String?) {
        val message = when (val error = popups.error) {
            PopupError.BluetoothUnavailable -> stringResource(R.string.bluetooth_unavailable)
            is PopupError.ScanFailed -> stringResource(R.string.scan_failed, error.code)
            null -> when {
                fake -> stringResource(R.string.popup_simulator)
                !allowed || address == null -> stringResource(R.string.popup_setup)
                else -> null
            }
        }
        PopupSettings(
            popups.options, popups.canOverlay, message,
            change = popups::configure,
            grant = {
                val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                try {
                    overlaySettings.launch(intent)
                } catch (_: android.content.ActivityNotFoundException) {
                    Toast.makeText(this, R.string.overlay_not_found, Toast.LENGTH_LONG).show()
                }
            },
            preview = popups::preview,
        )
    }

    @Composable
    private fun PresenceSetup(address: String?) {
        if (address == null || !presence.supported) return
        if (associated) {
            Text(stringResource(R.string.presence_on), color = PodsColors.muted, style = MaterialTheme.typography.bodySmall)
            return
        }
        Text(stringResource(if (presenceFailed) R.string.presence_failed else R.string.presence_hint),
            color = PodsColors.muted, style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = { associate(address) }) { Text(stringResource(R.string.presence_enable)) }
    }

    @Composable
    private fun DevicePicker(address: String?) {
        var expanded by remember { mutableStateOf(false) }
        val selected = devices.find { it.second == address }
        if (devices.isEmpty()) Text(stringResource(R.string.no_devices))
        Box {
            TextButton(onClick = { refresh(); expanded = devices.isNotEmpty() }) {
                Text(if (selected == null) stringResource(R.string.choose_device)
                else stringResource(R.string.change_device, selected.first))
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                devices.forEach { (name, mac) ->
                    DropdownMenuItem(text = { Text("$name  ·  $mac") }, onClick = {
                        pods.choose(mac)
                        presenceFailed = false
                        refresh()
                        expanded = false
                    })
                }
            }
        }
    }
}
