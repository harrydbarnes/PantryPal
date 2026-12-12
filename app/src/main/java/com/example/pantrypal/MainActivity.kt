package com.example.pantrypal

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.pantrypal.ui.screens.CookingReviewDialog
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState

import com.example.pantrypal.ui.components.expressiveItem
import com.example.pantrypal.ui.components.expressiveItems
import com.example.pantrypal.ui.components.expressiveItemsIndexed
import android.os.Bundle
import android.Manifest
import android.content.Context
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.flow.collect
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Settings as SettingsIcon
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.pantrypal.ui.theme.PantryPalTheme
import com.example.pantrypal.viewmodel.MainViewModel
import com.example.pantrypal.viewmodel.MainViewModelFactory
import com.example.pantrypal.viewmodel.PantryFeaturesViewModel
import com.example.pantrypal.viewmodel.PantryFeaturesViewModelFactory
import com.example.pantrypal.viewmodel.InventoryUiModel
import com.example.pantrypal.data.entity.ConsumptionType
import com.example.pantrypal.ui.BarcodeScanner
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.pantrypal.data.entity.ItemEntity
import com.example.pantrypal.ui.screens.InventoryScreen
import com.example.pantrypal.ui.screens.InventoryItemRow
import com.example.pantrypal.ui.screens.ScanOutScreen
import com.example.pantrypal.ui.screens.SettingsScreen
import com.example.pantrypal.ui.screens.PastItemsScreen
import com.example.pantrypal.ui.screens.AddScreen
import com.example.pantrypal.ui.screens.ShoppingListScreen
import com.example.pantrypal.ui.screens.MealPlanScreen
import com.example.pantrypal.ui.screens.OnboardingScreen
import com.example.pantrypal.ui.screens.DataManagementScreen
import com.example.pantrypal.ui.screens.HouseholdCollaborationScreen
import com.example.pantrypal.ui.screens.ReceiptReviewScreen
import com.example.pantrypal.ui.screens.RecipeScreen
import com.example.pantrypal.ui.screens.ShoppingToolsScreen
import com.example.pantrypal.ui.components.ExpressiveHero
import com.example.pantrypal.ui.components.FriendlyEmptyState
import com.example.pantrypal.ui.components.PantryPalSpacing
import com.example.pantrypal.ui.components.SectionHeading
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.ExistingPeriodicWorkPolicy
import java.util.concurrent.TimeUnit
import com.example.pantrypal.util.ExpirationWorker
import com.example.pantrypal.util.AppSettings
import com.example.pantrypal.util.AppThemeMode
import com.example.pantrypal.util.ExpiryStatus
import com.example.pantrypal.util.InventorySort
import com.example.pantrypal.util.ShoppingLocation
import com.example.pantrypal.util.ShoppingLocationGeofenceManager
import com.example.pantrypal.util.ShoppingReminderScheduler
import com.example.pantrypal.util.ShoppingReminderWorker
import coil.compose.AsyncImage
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.google.android.gms.common.moduleinstall.InstallStatusListener
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.android.gms.common.moduleinstall.ModuleInstallStatusUpdate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

import androidx.annotation.StringRes

sealed class AppScreen(@StringRes val titleResId: Int) {
    data object Dashboard : AppScreen(R.string.dashboard_title)
    data object Inventory : AppScreen(R.string.inventory_title)
    data object ShoppingList : AppScreen(R.string.shopping_list_title)
    data object AddManual : AppScreen(R.string.add_item_title)
    data object ScanIn : AppScreen(R.string.scan_in_title)
    data object ScanOut : AppScreen(R.string.scan_out_title)
    data object Settings : AppScreen(R.string.settings_title)
    data object PastItems : AppScreen(R.string.past_items_title)
    data object MealPlan : AppScreen(R.string.meal_plan_title)
    data object Recipes : AppScreen(R.string.recipes_title)
    data object Receipt : AppScreen(R.string.receipt_title)
    data object ShoppingTools : AppScreen(R.string.shopping_tools_title)
    data object DataManagement : AppScreen(R.string.data_management_title)
    data object Household : AppScreen(R.string.household_title)
}

data class ShoppingIncomingRequest(val operationId: String, val text: String, val source: String)

class MainActivity : ComponentActivity() {
    private val incomingShopping = MutableStateFlow<ShoppingIncomingRequest?>(null)
    private var shoppingIntentId = java.util.UUID.randomUUID().toString()
    private var shoppingIntentHandled = false

    private val sharedRecipeUrl = MutableStateFlow<String?>(null)
    private val shoppingReminderAction = MutableStateFlow<String?>(null)

    override fun onStart() {
        super.onStart()
        (application as PantryPalApplication).householdSync.reconcile()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        shoppingIntentId = savedInstanceState?.getString("shopping_intent_id") ?: shoppingIntentId
        shoppingIntentHandled = savedInstanceState?.getBoolean("shopping_intent_handled") ?: false
        if (!shoppingIntentHandled) incomingShopping.value = extractShoppingIncoming(intent, shoppingIntentId)
        sharedRecipeUrl.value = extractSharedRecipeUrl(intent)
        shoppingReminderAction.value = extractShoppingReminderAction(intent)

        val app = application as PantryPalApplication
        val repository = app.repository
        val viewModelFactory = MainViewModelFactory(repository, app)
        val featuresViewModelFactory = PantryFeaturesViewModelFactory(app.featuresRepository, app.householdSync)

        setContent {
            val viewModel: MainViewModel = viewModel(factory = viewModelFactory)
            val featuresViewModel: PantryFeaturesViewModel =
                androidx.lifecycle.viewmodel.compose.viewModel(factory = featuresViewModelFactory)
            val appSettings by viewModel.appSettings.collectAsStateWithLifecycle()
            val shoppingLocations by viewModel.shoppingLocations.collectAsStateWithLifecycle()
            val systemDarkTheme = isSystemInDarkTheme()
            val darkTheme = when (appSettings.themeMode) {
                AppThemeMode.SYSTEM -> systemDarkTheme
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }

            LaunchedEffect(appSettings.expiryRemindersEnabled) {
                updateExpirationWork(this@MainActivity, appSettings.expiryRemindersEnabled)
            }
            LaunchedEffect(
                appSettings.shoppingRemindersEnabled,
                appSettings.shoppingDayOfWeek,
                appSettings.shoppingTimeMinutes,
                appSettings.shoppingReminderTiming
            ) {
                ShoppingReminderScheduler.update(this@MainActivity, appSettings)
            }
            PantryPalTheme(
                darkTheme = darkTheme,
                dynamicColor = appSettings.dynamicColorEnabled
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    KitchenApp(
                        viewModel = viewModel,
                        featuresViewModel = featuresViewModel,
                        appSettings = appSettings,
                        shoppingLocations = shoppingLocations,
                        incomingSharedRecipeUrl = sharedRecipeUrl,
                        onSharedRecipeUrlConsumed = { sharedRecipeUrl.value = null },
                        incomingShoppingReminderAction = shoppingReminderAction,
                        onShoppingReminderActionConsumed = { shoppingReminderAction.value = null },
                        incomingShopping = incomingShopping,
                        onShoppingIncomingConsumed = { incomingShopping.value = null; shoppingIntentHandled = true }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        shoppingIntentId = java.util.UUID.randomUUID().toString()
        shoppingIntentHandled = false
        incomingShopping.value = extractShoppingIncoming(intent, shoppingIntentId)
        sharedRecipeUrl.value = extractSharedRecipeUrl(intent)
        shoppingReminderAction.value = extractShoppingReminderAction(intent)
    }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("shopping_intent_id", shoppingIntentId)
        outState.putBoolean("shopping_intent_handled", shoppingIntentHandled)
        super.onSaveInstanceState(outState)
    }

}

@Suppress("DEPRECATION")
private fun extractShoppingIncoming(intent: Intent?, operationId: String): ShoppingIncomingRequest? {
    if (intent == null) return null
    if (intent.action == "com.example.pantrypal.OPEN_PANTRY") return ShoppingIncomingRequest(operationId, "", "PANTRY")
    if (intent.action == "com.example.pantrypal.OPEN_SHOPPING") return ShoppingIncomingRequest(operationId, "", "OPEN")
    if (intent.action == Intent.ACTION_INSERT) {
        val value = intent.extras?.get("voice_item_names")
        val text = when (value) {
            is String -> value
            is Array<*> -> value.filterIsInstance<String>().joinToString("\n")
            is ArrayList<*> -> value.filterIsInstance<String>().joinToString("\n")
            else -> ""
        }
        return ShoppingIncomingRequest(operationId, text, "VOICE")
    }
    if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
        val shared = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim()
        val text = if (!subject.isNullOrBlank() && shared.lineSequence().firstOrNull()?.trim() == subject)
            shared.substringAfter('\n', "") else shared
        if (Regex("https?://\\S+").containsMatchIn(text)) return null
        return ShoppingIncomingRequest(operationId, text, "KEEP_SHARE")
    }
    return null
}

private fun extractSharedRecipeUrl(intent: Intent?): String? {
    if (intent?.action != Intent.ACTION_SEND || intent.type != "text/plain") return null
    val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
    return Regex("""https?://\S+""").find(sharedText)?.value?.trimEnd('.', ',', ')')
}

private fun extractShoppingReminderAction(intent: Intent?): String? = when (intent?.action) {
    ShoppingReminderWorker.ACTION_REVIEW_LIST,
    ShoppingReminderWorker.ACTION_UPDATE_LIST,
    ShoppingReminderWorker.ACTION_OPEN_LIST -> intent.action
    else -> null
}

private const val MAX_IMPORT_FILE_CHARS = 10_000_000

private fun java.io.Reader.readTextBounded(maxChars: Int): String {
    val output = StringBuilder(minOf(maxChars, 16_384))
    val buffer = CharArray(8_192)
    while (true) {
        val read = read(buffer)
        if (read < 0) break
        require(output.length + read <= maxChars) { "The selected file is too large." }
        output.append(buffer, 0, read)
    }
    return output.toString()
}

private fun updateExpirationWork(context: Context, enabled: Boolean) {
    val workManager = WorkManager.getInstance(context)
    if (enabled) {
        val workRequest = PeriodicWorkRequestBuilder<ExpirationWorker>(1, TimeUnit.DAYS)
            .build()
        workManager.enqueueUniquePeriodicWork(
            ExpirationWorker.UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            workRequest
        )
    } else {
        workManager.cancelUniqueWork(ExpirationWorker.UNIQUE_WORK_NAME)
    }
}

@Composable
fun KitchenApp(
    viewModel: MainViewModel,
    featuresViewModel: PantryFeaturesViewModel,
    appSettings: AppSettings,
    shoppingLocations: List<ShoppingLocation>,
    incomingSharedRecipeUrl: StateFlow<String?>,
    onSharedRecipeUrlConsumed: () -> Unit,
    incomingShoppingReminderAction: StateFlow<String?>,
    onShoppingReminderActionConsumed: () -> Unit,
    incomingShopping: StateFlow<ShoppingIncomingRequest?> = MutableStateFlow(null),
    onShoppingIncomingConsumed: () -> Unit = {}
) {
    val launchPrefs = LocalContext.current.getSharedPreferences("launch", Context.MODE_PRIVATE)
    val hasCompletedOnboarding by viewModel.hasCompletedOnboarding.collectAsStateWithLifecycle()
    val hasSeenSettingsIntro by viewModel.hasSeenSettingsIntro.collectAsStateWithLifecycle()

    var currentScreen by rememberSaveable(stateSaver = androidx.compose.runtime.saveable.Saver<AppScreen, Int>(
        save = { it.titleResId }, restore = { id -> listOf(AppScreen.Dashboard, AppScreen.Inventory, AppScreen.ShoppingList, AppScreen.AddManual, AppScreen.ScanIn, AppScreen.ScanOut, AppScreen.Settings, AppScreen.PastItems, AppScreen.MealPlan, AppScreen.Recipes, AppScreen.Receipt, AppScreen.ShoppingTools, AppScreen.DataManagement, AppScreen.Household).firstOrNull { it.titleResId == id } ?: AppScreen.Dashboard }
    )) { mutableStateOf<AppScreen>(if (viewModel.shoppingBuildPreview.value != null) AppScreen.ShoppingList else when {
        !launchPrefs.getBoolean("resume", false) -> AppScreen.Dashboard
        else -> when (launchPrefs.getString("last", "")) {
            "shop" -> AppScreen.ShoppingList
            "plan" -> AppScreen.MealPlan
            "pantry" -> AppScreen.Inventory
            else -> AppScreen.Dashboard
        }
    }) }
    LaunchedEffect(currentScreen) {
        val destination = when (currentScreen) {
            AppScreen.Inventory -> "pantry"
            AppScreen.MealPlan -> "plan"
            AppScreen.ShoppingList -> "shop"
            AppScreen.Dashboard -> "home"
            else -> return@LaunchedEffect
        }
        launchPrefs.edit().putString("last", destination).apply()
    }
    var showOnboarding by rememberSaveable {
        mutableStateOf(!hasCompletedOnboarding)
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val locationClient = remember(context) {
        LocationServices.getFusedLocationProviderClient(context)
    }
    var hasLocationPermission by remember {
        mutableStateOf(ShoppingLocationGeofenceManager.hasForegroundPermission(context))
    }
    var hasBackgroundLocationPermission by remember {
        mutableStateOf(ShoppingLocationGeofenceManager.hasRequiredPermissions(context))
    }
    var pendingShoppingLocationName by rememberSaveable { mutableStateOf<String?>(null) }

    fun refreshLocationPermissions() {
        hasLocationPermission = ShoppingLocationGeofenceManager.hasForegroundPermission(context)
        hasBackgroundLocationPermission =
            ShoppingLocationGeofenceManager.hasRequiredPermissions(context)
    }

    LaunchedEffect(
        appSettings.nearbyShoppingRemindersEnabled,
        shoppingLocations,
        hasLocationPermission,
        hasBackgroundLocationPermission
    ) {
        ShoppingLocationGeofenceManager.update(
            context = context,
            enabled = appSettings.nearbyShoppingRemindersEnabled,
            locations = shoppingLocations
        )
    }

    fun captureCurrentLocation(name: String) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            refreshLocationPermissions()
            scope.launch {
                snackbarHostState.showSnackbar("Allow location access before saving a spot.")
            }
            return
        }

        runCatching {
            locationClient.getCurrentLocation(
                Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                CancellationTokenSource().token
            )
                .addOnSuccessListener { location ->
                    if (location == null) {
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                "I could not get a location yet. Try again in a moment."
                            )
                        }
                    } else {
                        viewModel.addShoppingLocation(
                            name = name,
                            latitude = location.latitude,
                            longitude = location.longitude
                        )
                        scope.launch {
                            snackbarHostState.showSnackbar("Saved $name as a shopping spot.")
                        }
                    }
                }
                .addOnFailureListener {
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            "I could not get your location. Try again in a moment."
                        )
                    }
                }
        }.onFailure {
            refreshLocationPermissions()
            scope.launch {
                snackbarHostState.showSnackbar("Location access is unavailable right now.")
            }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
        onResult = {
            refreshLocationPermissions()
            pendingShoppingLocationName?.let { name ->
                if (ShoppingLocationGeofenceManager.hasForegroundPermission(context)) {
                    pendingShoppingLocationName = null
                    captureCurrentLocation(name)
                }
            }
        }
    )
    val locationSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
        onResult = { refreshLocationPermissions() }
    )

    fun requestLocationPermission() {
        if (!ShoppingLocationGeofenceManager.hasForegroundPermission(context)) {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        } else {
            refreshLocationPermissions()
        }
    }

    fun openLocationSettings() {
        locationSettingsLauncher.launch(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        )
    }

    val shoppingResources = androidx.compose.ui.platform.LocalResources.current
    val shoppingIncoming by incomingShopping.collectAsStateWithLifecycle()
    LaunchedEffect(shoppingIncoming, hasCompletedOnboarding) {
        val request = shoppingIncoming ?: return@LaunchedEffect
        if (!hasCompletedOnboarding) return@LaunchedEffect
        if (request.source == "PANTRY") {
            currentScreen = AppScreen.Inventory
            onShoppingIncomingConsumed()
            return@LaunchedEffect
        }
        currentScreen = AppScreen.ShoppingList
        if (request.source == "OPEN") { onShoppingIncomingConsumed(); return@LaunchedEffect }
        try {
            val parsed = com.example.pantrypal.domain.shopping.ShoppingListIngestParser.parseKeepSharedText(request.text)
            val result = withContext(Dispatchers.IO) {
                (context.applicationContext as PantryPalApplication).database.shoppingListDao().importItems(
                    parsed, request.source, viewModel.shoppingWeek.value, request.operationId)
            }
            onShoppingIncomingConsumed()
            val resources = shoppingResources
            val feedback = listOf(
                resources.getQuantityString(R.plurals.shopping_import_added, result.added, result.added),
                resources.getQuantityString(R.plurals.shopping_import_increased, result.increased, result.increased),
                resources.getQuantityString(R.plurals.shopping_import_unchanged, result.unchanged, result.unchanged)
            ).joinToString("; ") + if (result.skipped > 0) "; " + resources.getQuantityString(R.plurals.shopping_import_skipped, result.skipped, result.skipped) else ""
            scope.launch { snackbarHostState.showSnackbar(if (result.replayed) shoppingResources.getString(R.string.shopping_import_replayed) else feedback) }
        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (error: Exception) {
            onShoppingIncomingConsumed()
            scope.launch { snackbarHostState.showSnackbar(error.message ?: "Shopping items could not be imported. Try sending the list again.") }
        }
    }

    val incomingRecipeUrl by incomingSharedRecipeUrl.collectAsStateWithLifecycle()
    LaunchedEffect(incomingRecipeUrl) {
        incomingRecipeUrl?.let { url ->
            currentScreen = AppScreen.Recipes
            featuresViewModel.importRecipeUrl(url)
            onSharedRecipeUrlConsumed()
        }
    }

    val incomingReminderAction by incomingShoppingReminderAction.collectAsStateWithLifecycle()
    LaunchedEffect(incomingReminderAction) {
        incomingReminderAction?.let { action ->
            currentScreen = AppScreen.ShoppingList
            onShoppingReminderActionConsumed()
        }
    }

    var showReceiptPasteDialog by rememberSaveable { mutableStateOf(false) }
    var pastedReceiptText by rememberSaveable { mutableStateOf("") }
    var pendingBackupRestore by remember { mutableStateOf<String?>(null) }
    var pendingHouseholdRestore by remember { mutableStateOf<String?>(null) }

    val textRecognizer = remember {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }
    DisposableEffect(textRecognizer) {
        onDispose { textRecognizer.close() }
    }
    val receiptImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            featuresViewModel.setReceiptProcessing(true)
            scope.launch {
            runCatching { withContext(Dispatchers.IO) { InputImage.fromFilePath(context, uri) } }
                .onSuccess { image ->
                    prepareReceiptTextRecognition(
                        context = context,
                        recognizer = textRecognizer,
                        onReady = {
                            textRecognizer.process(image)
                                .addOnSuccessListener { result ->
                                    featuresViewModel.parseReceiptText(result.text)
                                }
                                .addOnFailureListener(featuresViewModel::setReceiptError)
                        },
                        onFailure = {
                            featuresViewModel.setReceiptError(
                                "Receipt scanning needs Google Play services to finish downloading its text reader. Connect to the internet, then try again."
                            )
                        }
                    )
                }
                .onFailure(featuresViewModel::setReceiptError)
            }
        }
    }
    val backupCreateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                featuresViewModel.createBackupJson().onSuccess { json ->
                    runCatching {
                        withContext(Dispatchers.IO) {
                            context.contentResolver.openOutputStream(uri)?.bufferedWriter().use {
                                requireNotNull(it) { "The selected file could not be opened." }
                                    .write(json)
                            }
                        }
                    }.onSuccess { featuresViewModel.backupFileWritten() }
                     .onFailure { featuresViewModel.backupFileWritten(it) }
                }
            }
        }
    }
    val backupOpenLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader().use {
                            requireNotNull(it) { "The selected file could not be opened." }
                                .readTextBounded(MAX_IMPORT_FILE_CHARS)
                        }
                    }
                }.onSuccess {
                    pendingBackupRestore = it
                }.onFailure {
                    snackbarHostState.showSnackbar("Backup file could not be read.")
                }
            }
        }
    }
    val householdOpenLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader().use {
                            requireNotNull(it) { "The selected file could not be opened." }
                                .readTextBounded(MAX_IMPORT_FILE_CHARS)
                        }
                    }
                }.onSuccess {
                    pendingHouseholdRestore = it
                }.onFailure {
                    snackbarHostState.showSnackbar("Household file could not be read.")
                }
            }
        }
    }

    // Permission handling
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    var pendingPermissionAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            hasCameraPermission = granted
            if (granted) {
                pendingPermissionAction?.invoke()
                pendingPermissionAction = null
            }
        }
    )

    fun checkCameraPermission(onGranted: () -> Unit) {
        if (hasCameraPermission) {
            onGranted()
        } else {
            pendingPermissionAction = onGranted
            launcher.launch(Manifest.permission.CAMERA)
        }
    }

    // Notification Permission (Android 13+)
    var hasNotificationPermission by remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            mutableStateOf(
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            )
        } else {
            mutableStateOf(true) // Always true for older versions
        }
    }
    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            hasNotificationPermission = granted
        }
    )
    val notificationSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
        onResult = {
            hasNotificationPermission =
                Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
        }
    )

    fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    if (showOnboarding) {
        OnboardingScreen(
            householdContent = {
                val household by featuresViewModel.householdState.collectAsStateWithLifecycle()
                Column(Modifier.fillMaxSize()) {
                    if (household.liveHouseholdId != null && household.lastSyncedAt != null &&
                        !household.liveWorking && !household.liveSyncing && !household.livePending && !household.liveFailed) {
                        Button(onClick = {
                            viewModel.completeOnboarding()
                            showOnboarding = false
                            currentScreen = AppScreen.ShoppingList
                        }, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                            Text(stringResource(R.string.household_open_joined_list))
                        }
                    }
                    HouseholdCollaborationScreen(
                        state = household, onShareSnapshot = {}, onImportSnapshot = {}, joiningOnly = true,
                        onGoogleSignIn = { featuresViewModel.signInToHousehold(context as ComponentActivity) },
                        onJoinLiveHousehold = featuresViewModel::joinLiveHousehold,
                        onRetry = featuresViewModel::retryHousehold,
                        onDisconnect = featuresViewModel::disconnectHousehold,
                        onSignOut = featuresViewModel::signOutHousehold
                    )
                }
            },
            isReplay = hasCompletedOnboarding,
            initialShoppingDay = appSettings.shoppingDayOfWeek,
            initialShoppingTimeMinutes = appSettings.shoppingTimeMinutes,
            initialShoppingReminderTiming = appSettings.shoppingReminderTiming,
            onSaveShoppingRoutine = { day, time, timing, remindersEnabled ->
                viewModel.setShoppingReminderDay(day)
                viewModel.setShoppingReminderTime(time)
                viewModel.setShoppingReminderTiming(timing)
                viewModel.setShoppingRemindersEnabled(remindersEnabled)
            },
            onSaveKitchen = viewModel::saveOnboardingKitchen,
            initialShoppingRemindersEnabled = appSettings.shoppingRemindersEnabled,
            saving = viewModel.saving.collectAsStateWithLifecycle().value,
            error = viewModel.actionError.collectAsStateWithLifecycle().value,
            onCompleteToMealPlan = { requestNotificationPermission ->
                if (requestNotificationPermission || appSettings.expiryRemindersEnabled) requestNotificationPermissionIfNeeded()
                viewModel.completeOnboarding()
                showOnboarding = false
                if (!hasCompletedOnboarding) {
                    currentScreen = AppScreen.MealPlan
                }
            },
            onSkip = {
                viewModel.completeOnboarding()
                showOnboarding = false
            }
        )
        return
    }

    val configuration = LocalConfiguration.current
    val isWideScreen = configuration.screenWidthDp >= 600
    val primaryScreens = PrimaryNavigationDestinations.map { it.screen }.toSet()

    var backProgress by remember { mutableStateOf(0f) }
    PredictiveBackHandler(enabled = currentScreen !in primaryScreens) { events ->
        val start = currentScreen
        try {
            events.collect { backProgress = it.progress }
            if (start == currentScreen) currentScreen = parentScreenFor(start)
        } finally {
            backProgress = 0f
        }
    }
    var changes by rememberSaveable {
        mutableStateOf(!BuildConfig.DEBUG && launchPrefs.getInt("seen", 0) != BuildConfig.VERSION_CODE)
    }
    if (changes && currentScreen == AppScreen.Dashboard) {
        fun dismissChanges() {
            launchPrefs.edit().putInt("seen", BuildConfig.VERSION_CODE).apply()
            changes = false
        }
        AlertDialog(
            onDismissRequest = { dismissChanges() },
            title = { Text("What’s new in ${BuildConfig.VERSION_NAME}") },
            text = { Text("Tap Start shop to move through aisles and estimate your trolley. Long-press PantryPal for Voice add. Find updates and privacy controls in Settings.") },
            confirmButton = { TextButton(onClick = { dismissChanges() }) { Text("Got it") } }
        )
    }

    fun selectScreen(screen: AppScreen) {
        when (screen) {
            AppScreen.ScanIn -> checkCameraPermission { currentScreen = AppScreen.ScanIn }
            AppScreen.ScanOut -> checkCameraPermission { currentScreen = AppScreen.ScanOut }
            else -> currentScreen = screen
        }
    }

    Scaffold(
        topBar = {
            @OptIn(ExperimentalMaterial3Api::class)
            CenterAlignedTopAppBar(
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                navigationIcon = {
                    if (currentScreen !in primaryScreens) {
                        IconButton(
                            onClick = { currentScreen = parentScreenFor(currentScreen) }
                        ) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Go back")
                        }
                    }
                },
                title = {
                    Text(
                        stringResource(currentScreen.titleResId),
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                actions = {
                    if (currentScreen == AppScreen.Inventory) {
                        IconButton(onClick = { currentScreen = AppScreen.PastItems }) {
                            Icon(
                                Icons.Default.History,
                                contentDescription = "Open past items log"
                            )
                        }
                    }
                    IconButton(onClick = { currentScreen = AppScreen.Settings }) {
                        Icon(
                            Icons.Default.SettingsIcon,
                            contentDescription = "Open settings"
                        )
                    }
                }
            )
        },
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState)
        },
        bottomBar = {
            if (!isWideScreen && currentScreen in primaryScreens) {
                KitchenNavigationBar(
                    currentScreen = currentScreen,
                    onSelect = ::selectScreen
                )
            }
        },
        floatingActionButton = {
            if (currentScreen == AppScreen.Inventory) {
                ExtendedFloatingActionButton(
                    onClick = { currentScreen = AppScreen.AddManual },
                    icon = { Icon(Icons.Default.Add, contentDescription = "Add item") },
                    text = { Text("Add item") }
                )
            }
        }
    ) { padding ->
        Row(modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            if (isWideScreen && currentScreen in primaryScreens) {
                KitchenNavigationRail(
                    currentScreen = currentScreen,
                    onSelect = ::selectScreen
                )
            }
            Box(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(modifier = Modifier.fillMaxHeight().widthIn(max = 1200.dp).fillMaxWidth().graphicsLayer {
                    scaleX = 1f - 0.04f * backProgress
                    scaleY = scaleX
                }) {
                    if (com.example.pantrypal.ui.screens.privateScreenLocked(
                            currentScreen == AppScreen.Settings || currentScreen == AppScreen.DataManagement ||
                                currentScreen == AppScreen.Household
                        )) return@Column
                    val loading by viewModel.loading.collectAsStateWithLifecycle()
                    val loadErrors by viewModel.loadErrors.collectAsStateWithLifecycle()
                    val actionError by viewModel.actionError.collectAsStateWithLifecycle()
                    val dataKey = when (currentScreen) {
                        AppScreen.Inventory, AppScreen.Dashboard -> "inventory"
                        AppScreen.MealPlan -> "meals"
                        AppScreen.PastItems -> "history"
                        else -> ""
                    }
                    com.example.pantrypal.ui.components.DataStatus(dataKey in loading,
                        loadErrors[dataKey], viewModel::retryLoads, actionError, viewModel::dismissActionError)
                    when (currentScreen) {
                        AppScreen.ScanIn -> {
                            ScanInScreen(
                                onDismiss = { currentScreen = AppScreen.Inventory },
                                viewModel = viewModel
                            )
                        }
                        AppScreen.ScanOut -> {
                             ScanOutScreen(
                                onDismiss = { currentScreen = AppScreen.Inventory },
                                onShowSnackbar = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                },
                                viewModel = viewModel
                            )
                        }
                        AppScreen.Dashboard -> {
                            DashboardScreen(
                                viewModel.expiringItemsState.collectAsStateWithLifecycle().value,
                                viewModel.restockSuggestionsState.collectAsStateWithLifecycle().value,
                                inventory = viewModel.inventoryState.collectAsStateWithLifecycle().value,
                                onOpenInventory = { currentScreen = AppScreen.Inventory },
                                onAddRestock = viewModel::addRestockToShopping
                            )
                        }
                        AppScreen.Inventory -> {
                            InventoryScreen(
                                items = viewModel.inventoryState.collectAsStateWithLifecycle().value,
                                onScanIn = { selectScreen(AppScreen.ScanIn) },
                                onScanOut = { selectScreen(AppScreen.ScanOut) },
                                onConsume = { item, amount, type, saved ->
                                    viewModel.consumeItem(item.inventoryId, item.itemId, amount, type, onSaved = saved)
                                },
                                onAdjustQuantity = viewModel::adjustInventoryQuantity,
                                onToggleOpened = viewModel::toggleInventoryOpened,
                                onSaveDetails = viewModel::updateInventoryDetails,
                                onMarkEmpty = viewModel::markEmptyAndAdd,
                                onUndoEmpty = viewModel::undoEmpty,
                                saving = viewModel.saving.collectAsStateWithLifecycle().value,
                                error = viewModel.actionError.collectAsStateWithLifecycle().value
                            )
                        }
                        AppScreen.ShoppingList -> ShoppingListScreen(
                            viewModel = viewModel,
                            onScanReceipt = { currentScreen = AppScreen.Receipt },
                            onOpenShoppingTools = {
                                currentScreen = AppScreen.ShoppingTools
                            },
                            onOpenHousehold = { currentScreen = AppScreen.Household },
                            household = featuresViewModel.householdState.collectAsStateWithLifecycle().value
                        )
                        AppScreen.MealPlan -> MealPlanScreen(
                            viewModel = viewModel,
                            onCookMeal = featuresViewModel::prepareMealCooking,
                            onOpenRecipes = { currentScreen = AppScreen.Recipes }
                        )
                        AppScreen.AddManual -> {
                            val addItemDefaults by viewModel.addItemDefaults.collectAsStateWithLifecycle()
                            AddScreen(
                                defaults = addItemDefaults,
                                saving = viewModel.saving.collectAsStateWithLifecycle().value,
                                error = viewModel.actionError.collectAsStateWithLifecycle().value,
                                onAdd = { name, qty, unit, cat, veg, gf, exp, usual, threshold, location, opened, saved ->
                                    viewModel.addItem(
                                        name,
                                        qty,
                                        unit,
                                        cat,
                                        veg,
                                        gf,
                                        expirationDate = exp,
                                        isUsual = usual,
                                        lowStockThreshold = threshold,
                                        storageLocation = location,
                                        isOpened = opened,
                                        onSaved = saved
                                    )
                                },
                                onCancel = { currentScreen = AppScreen.Inventory }
                            )
                        }
                        AppScreen.Settings -> SettingsScreen(
                            settings = appSettings,
                            householdConnected = featuresViewModel.householdState.collectAsStateWithLifecycle().value.liveHouseholdId != null,
                            hasSeenSettingsIntro = hasSeenSettingsIntro,
                            onSettingsIntroSeen = viewModel::markSettingsIntroSeen,
                            notificationPermissionGranted = hasNotificationPermission,
                            notificationPermissionRequired =
                                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
                            onThemeModeChange = viewModel::setThemeMode,
                            onDynamicColorChange = viewModel::setDynamicColorEnabled,
                            onExpiryRemindersChange = { enabled ->
                                viewModel.setExpiryRemindersEnabled(enabled)
                                if (enabled) requestNotificationPermissionIfNeeded()
                            },
                            onShoppingRemindersChange = { enabled ->
                                viewModel.setShoppingRemindersEnabled(enabled)
                                if (enabled) requestNotificationPermissionIfNeeded()
                            },
                            onShoppingDayChange = viewModel::setShoppingReminderDay,
                            onShoppingTimeChange = viewModel::setShoppingReminderTime,
                            onShoppingReminderTimingChange = viewModel::setShoppingReminderTiming,
                            onNearbyShoppingRemindersChange = { enabled ->
                                viewModel.setNearbyShoppingRemindersEnabled(enabled)
                                if (enabled) {
                                    requestLocationPermission()
                                }
                            },
                            shoppingLocations = shoppingLocations,
                            locationPermissionGranted = hasLocationPermission,
                            backgroundLocationPermissionGranted =
                                hasBackgroundLocationPermission,
                            onRequestLocationPermission = ::requestLocationPermission,
                            onOpenLocationSettings = ::openLocationSettings,
                            onAddShoppingLocation = { name ->
                                pendingShoppingLocationName = name
                                if (ShoppingLocationGeofenceManager.hasForegroundPermission(context)) {
                                    pendingShoppingLocationName = null
                                    captureCurrentLocation(name)
                                } else {
                                    requestLocationPermission()
                                }
                            },
                            onDeleteShoppingLocation = viewModel::deleteShoppingLocation,
                            onOpenNotificationSettings = {
                                notificationSettingsLauncher.launch(
                                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                    }
                                )
                            },
                            onLaunchOnboarding = { showOnboarding = true },
                            onOpenDataManagement = {
                                currentScreen = AppScreen.DataManagement
                            }
                        )
                        AppScreen.Recipes -> {
                            val state by featuresViewModel.recipeState.collectAsStateWithLifecycle()
                            val currentWeek by viewModel.currentWeek.collectAsStateWithLifecycle()
                            RecipeScreen(
                                state = state,
                                onSearchQueryChange = featuresViewModel::setRecipeQuery,
                                onExternalSearch = featuresViewModel::searchRecipesOnline,
                                onImportUrl = featuresViewModel::importRecipeUrl,
                                onRecipeSelected = featuresViewModel::selectRecipe,
                                onRecipeDismissed = featuresViewModel::dismissRecipe,
                                onImportPreviewDismissed =
                                    featuresViewModel::dismissImportPreview,
                                onSaveRecipe = featuresViewModel::saveRecipe,
                                onToggleFavourite = featuresViewModel::setFavourite,
                                onRateRecipe = featuresViewModel::rateRecipe,
                                onMarkCooked = { featuresViewModel.prepareRecipeCooking(it, currentWeek) },
                                onOpenSource = { url ->
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                        )
                                    }.onFailure {
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                "No app could open this recipe source."
                                            )
                                        }
                                    }
                                },
                                onAddToPlan = {
                                    featuresViewModel.addRecipeToPlan(it, currentWeek)
                                },
                                onAddMissingToShopping = { recipe, ingredients ->
                                    featuresViewModel.addMissingToShopping(
                                        recipe,
                                        ingredients,
                                        currentWeek
                                    )
                                }
                            )
                        }
                        AppScreen.Receipt -> {
                            val result by featuresViewModel.receiptResult.collectAsStateWithLifecycle()
                            val isProcessing by
                                featuresViewModel.receiptProcessing.collectAsStateWithLifecycle()
                            val receiptError by featuresViewModel.receiptError.collectAsStateWithLifecycle()
                            val purchaseOptions by featuresViewModel.receiptPurchaseOptions.collectAsStateWithLifecycle()
                            ReceiptReviewScreen(
                                result = result,
                                purchaseOptions = purchaseOptions,
                                onUseAsDifferentReceipt = featuresViewModel::useAsDifferentReceipt,
                                isProcessing = isProcessing,
                                errorMessage = receiptError,
                                onCaptureReceipt = {
                                    receiptImageLauncher.launch("image/*")
                                },
                                onPasteReceiptText = {
                                    showReceiptPasteDialog = true
                                },
                                onCandidateChange =
                                    featuresViewModel::updateReceiptCandidate,
                                onImportSelected = { candidates ->
                                    featuresViewModel.importReceipt(candidates) { currentScreen = AppScreen.ShoppingTools }
                                }
                            )
                        }
                        AppScreen.ShoppingTools -> {
                            val state by
                                featuresViewModel.shoppingToolsState.collectAsStateWithLifecycle()
                            ShoppingToolsScreen(
                                state = state,
                                onSetBudgetMinor = featuresViewModel::setWeeklyBudget,
                                onScanReceipt = { currentScreen = AppScreen.Receipt }
                            )
                        }
                        AppScreen.DataManagement -> {
                            val state by featuresViewModel.dataState.collectAsStateWithLifecycle()
                            DataManagementScreen(
                                state = state,
                                householdConnected = featuresViewModel.householdState.collectAsStateWithLifecycle().value.liveHouseholdId != null,
                                onExportBackup = {
                                    backupCreateLauncher.launch(
                                        "PantryPal-backup-${java.time.LocalDate.now()}.json"
                                    )
                                },
                                onImportBackup = {
                                    backupOpenLauncher.launch(
                                        arrayOf("application/json", "text/plain")
                                    )
                                },
                                onOpenHousehold = {
                                    currentScreen = AppScreen.Household
                                }
                            )
                        }
                        AppScreen.Household -> {
                            val state by featuresViewModel.householdState.collectAsStateWithLifecycle()
                            HouseholdCollaborationScreen(
                                state = state,
                                onShareSnapshot = {
                                    scope.launch {
                                        featuresViewModel.createHouseholdJson().onSuccess { json ->
                                            runCatching {
                                                val snapshotUri = withContext(Dispatchers.IO) {
                                                    writeHouseholdSnapshot(context, json)
                                                }
                                                shareHouseholdSnapshot(context, snapshotUri)
                                            }
                                                .onFailure { snackbarHostState.showSnackbar("Household copy could not be shared.") }
                                        }
                                    }
                                },
                                onImportSnapshot = {
                                    householdOpenLauncher.launch(
                                        arrayOf("application/json", "text/plain")
                                    )
                                },
                                onGoogleSignIn = { featuresViewModel.signInToHousehold(context as ComponentActivity) },
                                onCreateLiveHousehold = featuresViewModel::createLiveHousehold,
                                onJoinLiveHousehold = featuresViewModel::joinLiveHousehold,
                                onRetry = featuresViewModel::retryHousehold,
                                onDisconnect = featuresViewModel::disconnectHousehold,
                                onSignOut = featuresViewModel::signOutHousehold,
                                onExportSafetyBackup = {
                                    scope.launch {
                                        val json = withContext(Dispatchers.IO) {
                                            java.io.File(context.filesDir, "before-household-join.json").takeIf { it.exists() }?.readText()
                                        }
                                        if (json == null) snackbarHostState.showSnackbar("No pre-join backup is saved on this device.")
                                        else {
                                            val uri = withContext(Dispatchers.IO) { writeHouseholdSnapshot(context, json) }
                                            shareHouseholdSnapshot(context, uri)
                                        }
                                    }
                                }
                            )
                        }
                        AppScreen.PastItems -> PastItemsScreen(viewModel)
                    }
                }
            }
        }
    }

    if (showReceiptPasteDialog) {
        AlertDialog(
            onDismissRequest = { showReceiptPasteDialog = false },
            title = { Text("Paste receipt text") },
            text = {
                OutlinedTextField(
                    value = pastedReceiptText,
                    onValueChange = { pastedReceiptText = it },
                    label = { Text("Receipt text") },
                    minLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        featuresViewModel.parseReceiptText(pastedReceiptText)
                        pastedReceiptText = ""
                        showReceiptPasteDialog = false
                        currentScreen = AppScreen.Receipt
                    },
                    enabled = pastedReceiptText.isNotBlank()
                ) {
                    Text("Review items")
                }
            },
            dismissButton = {
                TextButton(onClick = { showReceiptPasteDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    val cookingReview by featuresViewModel.cookingReview.collectAsStateWithLifecycle()
    cookingReview?.let { review ->
        CookingReviewDialog(review, featuresViewModel.cookingWorking.collectAsStateWithLifecycle().value,
            featuresViewModel.cookingError.collectAsStateWithLifecycle().value, featuresViewModel::dismissCooking, featuresViewModel::confirmCooking)
    }

    val manualChoice by viewModel.manualProductChoice.collectAsStateWithLifecycle()
    manualChoice?.let { choice ->
        val saving by viewModel.saving.collectAsStateWithLifecycle()
        val error by viewModel.actionError.collectAsStateWithLifecycle()
        AlertDialog(onDismissRequest = { if (!saving) viewModel.cancelManualProductChoice() },
            title = { Text("Add another batch of ${choice.name}?") },
            text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Reuse an existing product to keep its stock totals and restock settings together, or keep this as a distinct product.")
                choice.products.forEach { product ->
                    OutlinedButton(enabled = !saving, onClick = { choice.choose(product.itemId) }, modifier = Modifier.fillMaxWidth()) {
                        Text("${product.name} · ${product.defaultUnit} · ${product.category}${product.barcode?.let { " · $it" }.orEmpty()}")
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            } },
            confirmButton = { TextButton(enabled = !saving, onClick = { choice.choose(null) }) { Text("Create distinct product") } },
            dismissButton = { TextButton(enabled = !saving, onClick = viewModel::cancelManualProductChoice) { Text("Cancel") } })
    }

    pendingBackupRestore?.let { json ->
        AlertDialog(
            onDismissRequest = { pendingBackupRestore = null },
            title = { Text("Replace this kitchen?") },
            text = {
                Text(
                    "PantryPal will validate the backup, then replace pantry, shopping, plans, recipes and settings on this device."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        featuresViewModel.restoreBackupJson(json) { viewModel.reloadRestoredPreferences() }
                        pendingBackupRestore = null
                    }
                ) {
                    Text("Restore backup")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingBackupRestore = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    pendingHouseholdRestore?.let { json ->
        AlertDialog(
            onDismissRequest = { pendingHouseholdRestore = null },
            title = { Text("Import household snapshot?") },
            text = {
                Text(
                    "This checks the snapshot for damage, then replaces local kitchen data with the shared household copy."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        featuresViewModel.restoreHouseholdJson(json) { viewModel.reloadRestoredPreferences() }
                        pendingHouseholdRestore = null
                    }
                ) {
                    Text("Import snapshot")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingHouseholdRestore = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

private fun writeHouseholdSnapshot(context: Context, json: String): Uri {
    val shareDirectory = File(context.cacheDir, "household-shares").apply { mkdirs() }
    val snapshotFile = File(shareDirectory, "PantryPal-household-${java.time.LocalDate.now()}.json")
    snapshotFile.writeText(json)
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", snapshotFile)
}

private fun shareHouseholdSnapshot(context: Context, snapshotUri: Uri) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/json"
        putExtra(Intent.EXTRA_STREAM, snapshotUri)
        putExtra(Intent.EXTRA_TITLE, "PantryPal setup copy")
        clipData = ClipData.newRawUri("PantryPal setup copy", snapshotUri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Send PantryPal setup copy"))
}

private fun prepareReceiptTextRecognition(
    context: Context,
    recognizer: TextRecognizer,
    onReady: () -> Unit,
    onFailure: (Throwable) -> Unit
) {
    val installClient = ModuleInstall.getClient(context)
    installClient.areModulesAvailable(recognizer)
        .addOnSuccessListener { availability ->
            if (availability.areModulesAvailable()) {
                onReady()
                return@addOnSuccessListener
            }

            lateinit var listener: InstallStatusListener
            listener = InstallStatusListener { update ->
                when (update.installState) {
                    ModuleInstallStatusUpdate.InstallState.STATE_COMPLETED -> {
                        installClient.unregisterListener(listener)
                        onReady()
                    }
                    ModuleInstallStatusUpdate.InstallState.STATE_CANCELED,
                    ModuleInstallStatusUpdate.InstallState.STATE_FAILED -> {
                        installClient.unregisterListener(listener)
                        onFailure(IllegalStateException("Receipt text reader download did not complete."))
                    }
                }
            }
            val request = ModuleInstallRequest.newBuilder()
                .addApi(recognizer)
                .setListener(listener)
                .build()
            installClient.installModules(request)
                .addOnFailureListener { error ->
                    installClient.unregisterListener(listener)
                    onFailure(error)
                }
        }
        .addOnFailureListener(onFailure)
}

internal data class PantryNavigationDestination(
    val screen: AppScreen,
    val label: String,
    val icon: ImageVector
)

internal val PrimaryNavigationDestinations = listOf(
    PantryNavigationDestination(AppScreen.Dashboard, "Home", Icons.Default.Home),
    PantryNavigationDestination(AppScreen.Inventory, "Pantry", Icons.Default.Inventory2),
    PantryNavigationDestination(AppScreen.MealPlan, "Plan", Icons.Default.DateRange),
    PantryNavigationDestination(AppScreen.ShoppingList, "Shop", Icons.Default.ShoppingCart)
)

internal fun parentScreenFor(screen: AppScreen): AppScreen = when (screen) {
    AppScreen.AddManual,
    AppScreen.ScanIn,
    AppScreen.ScanOut -> AppScreen.Inventory
    AppScreen.Recipes -> AppScreen.MealPlan
    AppScreen.Receipt,
    AppScreen.ShoppingTools -> AppScreen.ShoppingList
    AppScreen.DataManagement,
    AppScreen.Household -> AppScreen.Settings
    AppScreen.PastItems -> AppScreen.Inventory
    else -> AppScreen.Dashboard
}

@Composable
private fun KitchenNavigationBar(
    currentScreen: AppScreen,
    onSelect: (AppScreen) -> Unit
) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        PrimaryNavigationDestinations.forEach { destination ->
            NavigationBarItem(
                icon = { Icon(destination.icon, contentDescription = null) },
                label = { Text(destination.label) },
                selected = currentScreen == destination.screen,
                onClick = { onSelect(destination.screen) },
                colors = NavigationBarItemDefaults.colors(
                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                    selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    selectedTextColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    }
}

@Composable
private fun KitchenNavigationRail(
    currentScreen: AppScreen,
    onSelect: (AppScreen) -> Unit
) {
    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        header = {
            Text(
                "PantryPal",
                modifier = Modifier.padding(vertical = 16.dp),
                style = MaterialTheme.typography.labelLarge
            )
        }
    ) {
        PrimaryNavigationDestinations.forEach { destination ->
            NavigationRailItem(
                icon = { Icon(destination.icon, contentDescription = null) },
                label = { Text(destination.label) },
                selected = currentScreen == destination.screen,
                onClick = { onSelect(destination.screen) },
                colors = NavigationRailItemDefaults.colors(
                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                    selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    expiringItems: List<InventoryUiModel>,
    restockSuggestions: List<ItemEntity>,
    onOpenInventory: () -> Unit,
    onAddRestock: (ItemEntity) -> Unit,
    inventory: List<InventoryUiModel> = emptyList()
) {
    LazyColumn(
        contentPadding = PaddingValues(
            start = PantryPalSpacing.sm,
            end = PantryPalSpacing.sm,
            top = PantryPalSpacing.xs,
            bottom = 104.dp
        ),
        verticalArrangement = Arrangement.spacedBy(PantryPalSpacing.sm)
    ) {
        expressiveItem {
            com.example.pantrypal.ui.components.MarketBoard(
                stock = inventory.size,
                due = expiringItems.size,
                low = restockSuggestions.size,
                onOpenInventory = onOpenInventory
            )
        }

        expressiveItem {
            SectionHeading(
                title = "Use these next",
                supportingText = "A small nudge to keep good food out of the bin."
            )
        }

        if (expiringItems.isEmpty()) {
            expressiveItem {
                FriendlyEmptyState(
                    title = if (inventory.isEmpty()) "Start with your first pantry item" else "No dated stock due soon",
                    supportingText = when {
                        inventory.isEmpty() -> "Add or scan something you have at home, with an expiry date if you know it."
                        inventory.all { it.expirationDate == null } -> "Your stock has no expiry dates yet. Add dates in Pantry to get useful reminders."
                        inventory.any { it.expirationDate == null } -> "Nothing with a recorded date is due soon. Some pantry items still have no date."
                        else -> "Your recorded expiry dates are more than a week away."
                    },
                    icon = Icons.Default.CheckCircle
                )
            }
        } else {
            expressiveItem {
                 FlowRow(
                     modifier = Modifier.fillMaxWidth(),
                     horizontalArrangement = Arrangement.spacedBy(8.dp),
                     verticalArrangement = Arrangement.spacedBy(8.dp)
                 ) {
                    expiringItems.forEach { item ->
                         Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer
                            ),
                            shape = MaterialTheme.shapes.large,
                            modifier = Modifier.width(176.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Default.WarningAmber,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(text = item.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${item.quantity} left",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = item.expiryLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }
                 }
            }
        }

        expressiveItem {
            SectionHeading(
                title = "Restock radar",
                supportingText = "Things you usually keep around but may have run out of."
            )
        }

        if (restockSuggestions.isEmpty()) {
            expressiveItem {
                FriendlyEmptyState(
                    title = "No gaps spotted yet",
                    supportingText = "PantryPal will learn what you reach for as you use the app.",
                    icon = Icons.Default.AutoAwesome
                )
            }
        } else {
            expressiveItems(restockSuggestions) { item ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                        ) {
                            Icon(
                                Icons.Default.Replay,
                                contentDescription = null,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = item.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Looks like this one has run out",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(onClick = { onAddRestock(item) }) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Add")
                        }
                    }
                }
            }
        }

        expressiveItem {
            Button(
                onClick = onOpenInventory,
                modifier = Modifier.fillMaxWidth().height(72.dp),
                shape = MaterialTheme.shapes.large
            ) {
                Icon(Icons.Default.Inventory2, contentDescription = null, modifier = Modifier.size(26.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Text("Open the pantry", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.weight(1f))
                Icon(Icons.Default.ArrowForward, contentDescription = null)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanInScreen(onDismiss: () -> Unit, viewModel: MainViewModel) {
    var detectedBarcode by remember { mutableStateOf<String?>(null) }
    var showAddSheet by remember { mutableStateOf(false) }
    var foundItem by remember { mutableStateOf<ItemEntity?>(null) }
    var showManualAdd by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    val addItemDefaults by viewModel.addItemDefaults.collectAsStateWithLifecycle()

    // Logic to handle detection
    LaunchedEffect(detectedBarcode) {
        detectedBarcode?.let { code ->
            isLoading = true
            val item = viewModel.getItemByBarcode(code)
            isLoading = false
            if (item != null) {
                foundItem = item
                showAddSheet = true
            } else {
                showManualAdd = true
            }
        }
    }

    if (isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
    } else if (showManualAdd && detectedBarcode != null) {
        // Navigate to add screen pre-filled
        AddScreen(
            defaults = addItemDefaults,
                                saving = viewModel.saving.collectAsStateWithLifecycle().value,
                                error = viewModel.actionError.collectAsStateWithLifecycle().value,
            barcode = detectedBarcode,
            onAdd = { name, qty, unit, cat, veg, gf, exp, usual, threshold, location, opened, saved ->
                viewModel.addItem(
                    name,
                    qty,
                    unit,
                    cat,
                    veg,
                    gf,
                    barcode = detectedBarcode,
                    expirationDate = exp,
                    isUsual = usual,
                    lowStockThreshold = threshold,
                    storageLocation = location,
                    isOpened = opened,
                                        onSaved = saved
                )
            },
            onCancel = {
                 // Reset state to go back to the scanner view
                 showManualAdd = false
                 detectedBarcode = null
            }
        )
    } else if (showAddSheet) {
        // Check if it is a temporary item from API (itemId == 0)
        val isTempItem = foundItem?.itemId == ItemEntity.TEMP_ID

        if (isTempItem) {
             // Redirect to AddScreen with pre-filled data
             AddScreen(
                defaults = addItemDefaults,
                                saving = viewModel.saving.collectAsStateWithLifecycle().value,
                                error = viewModel.actionError.collectAsStateWithLifecycle().value,
                barcode = detectedBarcode,
                onAdd = { name, qty, unit, cat, veg, gf, exp, usual, threshold, location, opened, saved ->
                    viewModel.addItem(
                        name,
                        qty,
                        unit,
                        cat,
                        veg,
                        gf,
                        barcode = detectedBarcode,
                        expirationDate = exp,
                        imageUrl = foundItem?.imageUrl,
                        isUsual = usual,
                        lowStockThreshold = threshold,
                        storageLocation = location,
                        isOpened = opened,
                                        onSaved = saved
                    )
                },
                onCancel = {
                     showAddSheet = false
                     detectedBarcode = null
                },
                preFillItem = foundItem
            )
        } else {
            ModalBottomSheet(onDismissRequest = {
                showAddSheet = false
                detectedBarcode = null // Reset scanning
            }) {
                Column(modifier = Modifier.padding(16.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    val item = foundItem
                    Text("Found: ${item?.name ?: "Unknown"}", style = MaterialTheme.typography.headlineSmall)
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(onClick = {
                        // Add +1 quantity using item defaults
                        if (item != null) {
                             viewModel.addItem(
                                 item.name,
                                 1.0,
                                 item.defaultUnit,
                                 item.category,
                                 item.isVegetarian,
                                 item.isGlutenFree,
                                 barcode = detectedBarcode,
                                 imageUrl = item.imageUrl,
                                 onSaved = { showAddSheet = false; onDismiss() }
                             )
                        }
                    }, enabled = !viewModel.saving.collectAsStateWithLifecycle().value) {
                        Text("Add 1")
                    }
                }
            }
        }
    } else {
        Box(modifier = Modifier.fillMaxSize()) {
            BarcodeScanner(onBarcodeDetected = { code ->
                if (detectedBarcode == null) {
                    detectedBarcode = code
                }
            })
            Surface(
                modifier = Modifier.align(Alignment.TopCenter).padding(16.dp),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.QrCodeScanner, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Line up a barcode to scan it in", style = MaterialTheme.typography.labelLarge)
                }
            }
            FilledTonalButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.BottomCenter).padding(32.dp)
            ) {
                Text("Cancel")
            }
        }
    }
}
