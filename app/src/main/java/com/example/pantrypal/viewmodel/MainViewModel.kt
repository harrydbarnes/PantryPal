package com.example.pantrypal.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.pantrypal.data.dao.ConsumptionWithItem
import com.example.pantrypal.data.dao.InventoryWithItemMap
import com.example.pantrypal.data.entity.ConsumptionEntity
import com.example.pantrypal.data.entity.ConsumptionType
import com.example.pantrypal.data.entity.InventoryEntity
import com.example.pantrypal.data.entity.ItemEntity
import com.example.pantrypal.data.entity.ShoppingArchiveEntity
import com.example.pantrypal.data.entity.ShoppingItemEntity
import com.example.pantrypal.data.entity.MealEntity
import com.example.pantrypal.data.entity.MealWeekEntity
import com.example.pantrypal.data.entity.ShoppingHistoryEntity
import com.example.pantrypal.data.entity.ShoppingSectionEntity
import com.example.pantrypal.data.repository.KitchenRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import com.example.pantrypal.util.mealsForShopping
import com.example.pantrypal.util.normalizedIngredients
import com.example.pantrypal.util.rotatingWeek
import com.example.pantrypal.util.startOfWeek
import com.example.pantrypal.util.AppPreferences
import com.example.pantrypal.util.AddItemDefaults
import com.example.pantrypal.util.AppSettings
import com.example.pantrypal.util.AppThemeMode
import com.example.pantrypal.util.ExpiryStatus
import com.example.pantrypal.util.ShoppingNeedStatus
import com.example.pantrypal.util.ShoppingReconciliationLine
import com.example.pantrypal.util.ShoppingLocation
import com.example.pantrypal.util.normalizeShoppingName
import com.example.pantrypal.util.ShoppingLocationStore
import com.example.pantrypal.util.ShoppingReminderTiming
import com.example.pantrypal.util.classifyExpiry
import com.example.pantrypal.util.expiryLabel
import com.example.pantrypal.util.expiringCutoffMillis
import com.example.pantrypal.util.reconcileShoppingIngredients
import com.example.pantrypal.util.ShoppingMetadata
import com.example.pantrypal.util.ShoppingChangeKind
import com.example.pantrypal.util.planShoppingUpdate

// Helper flow for periodic updates
fun tickerFlow(period: Long, initialDelay: Long = 0) = flow {
    delay(initialDelay)
    while (true) {
        emit(Unit)
        delay(period)
    }
}

class MainViewModel(private val repository: KitchenRepository, application: Application) : AndroidViewModel(application) {

    companion object {
        const val STYLE_RANDOM = "RANDOM"
        const val STYLE_WEEK_AHEAD = "WEEK_AHEAD"
        const val STYLE_TWO_WEEKS = "TWO_WEEKS"
    }

    private val prefs = application.getSharedPreferences(AppPreferences.FILE_NAME, Context.MODE_PRIVATE)
    private val savedWeek = prefs.getString("current_week", MealEntity.WEEK_A) ?: MealEntity.WEEK_A
    private val savedAnchorMonday = if (prefs.contains("meal_week_anchor")) {
        prefs.getLong("meal_week_anchor", startOfWeek(LocalDate.now()).toEpochDay())
    } else {
        startOfWeek(LocalDate.now()).toEpochDay().also { anchor ->
            prefs.edit().putString("current_week", savedWeek).putLong("meal_week_anchor", anchor).apply()
        }
    }
    private val _currentWeek = MutableStateFlow(
        rotatingWeek(savedWeek, savedAnchorMonday, LocalDate.now())
    )
    val currentWeek: StateFlow<String> = _currentWeek.asStateFlow()
    private val _shoppingWeek = MutableStateFlow(prefs.getString("active_shopping_week", null) ?: _currentWeek.value).also {
        prefs.edit().putString("active_shopping_week", it.value).apply()
    }
    val shoppingWeek: StateFlow<String> = _shoppingWeek.asStateFlow()

    private val _mealPlanStyle = MutableStateFlow(prefs.getString("meal_plan_style", null))
    val mealPlanStyle: StateFlow<String?> = _mealPlanStyle.asStateFlow()

    private val _hasCompletedOnboarding = MutableStateFlow(
        prefs.getBoolean(AppPreferences.KEY_ONBOARDING_COMPLETE, false)
    )
    val hasCompletedOnboarding: StateFlow<Boolean> = _hasCompletedOnboarding.asStateFlow()

    private val _hasSeenMealPlanIntro = MutableStateFlow(
        prefs.getBoolean(AppPreferences.KEY_MEAL_PLAN_INTRO_SEEN, false)
    )
    val hasSeenMealPlanIntro: StateFlow<Boolean> = _hasSeenMealPlanIntro.asStateFlow()

    private val _hasSeenSettingsIntro = MutableStateFlow(
        prefs.getBoolean(AppPreferences.KEY_SETTINGS_INTRO_SEEN, false)
    )
    val hasSeenSettingsIntro: StateFlow<Boolean> = _hasSeenSettingsIntro.asStateFlow()

    private val _appSettings = MutableStateFlow(AppPreferences.readSettings(application))
    val appSettings: StateFlow<AppSettings> = _appSettings.asStateFlow()

    private val _addItemDefaults = MutableStateFlow(AppPreferences.readAddItemDefaults(application))
    val addItemDefaults: StateFlow<AddItemDefaults> = _addItemDefaults.asStateFlow()

    private val _shoppingLocations = MutableStateFlow(ShoppingLocationStore.read(application))
    val shoppingLocations: StateFlow<List<ShoppingLocation>> = _shoppingLocations.asStateFlow()

    private val _shoppingLastChangedAt = MutableStateFlow<Long?>(
        prefs.getLong(AppPreferences.KEY_LAST_SHOPPING_CHANGE, 0L).takeIf { it > 0L }
    )
    val shoppingLastChangedAt: StateFlow<Long?> = _shoppingLastChangedAt.asStateFlow()

    private fun markShoppingChanged() {
        val changedAt = System.currentTimeMillis()
        _shoppingLastChangedAt.value = changedAt
        prefs.edit().putLong(AppPreferences.KEY_LAST_SHOPPING_CHANGE, changedAt).apply()
    }

    fun reloadRestoredPreferences() {
        val context = getApplication<Application>()
        _appSettings.value = AppPreferences.readSettings(context)
        _addItemDefaults.value = AppPreferences.readAddItemDefaults(context)
        _shoppingLocations.value = ShoppingLocationStore.read(context)
        _hasCompletedOnboarding.value = prefs.getBoolean(AppPreferences.KEY_ONBOARDING_COMPLETE, false)
        _hasSeenMealPlanIntro.value = prefs.getBoolean(AppPreferences.KEY_MEAL_PLAN_INTRO_SEEN, false)
        _hasSeenSettingsIntro.value = prefs.getBoolean(AppPreferences.KEY_SETTINGS_INTRO_SEEN, false)
        _mealPlanStyle.value = prefs.getString("meal_plan_style", null)
        setCurrentWeek(prefs.getString("current_week", MealEntity.WEEK_A) ?: MealEntity.WEEK_A)
        setShoppingWeek(_currentWeek.value)
        dismissShoppingBuildPreview()
        _manualProductChoice.value = null
        markShoppingChanged()
    }

    fun setCurrentWeek(week: String) {
        _currentWeek.value = week
        prefs.edit()
            .putString("current_week", week)
            .putLong("meal_week_anchor", startOfWeek(LocalDate.now()).toEpochDay())
            .apply()
    }

    fun setMealPlanStyle(style: String) {
        _mealPlanStyle.value = style
        prefs.edit().putString("meal_plan_style", style).apply()
    }

    fun setShoppingWeek(week: String) {
        _shoppingWeek.value = week
        prefs.edit().putString("active_shopping_week", week).apply()
        com.example.pantrypal.widget.PantryPalWidgetProvider.updateWidgets(getApplication<Application>())
    }

    fun completeOnboarding() {
        _hasCompletedOnboarding.value = true
        prefs.edit()
            .putBoolean(AppPreferences.KEY_ONBOARDING_COMPLETE, true)
            .apply()
    }

    fun markMealPlanIntroSeen() {
        if (_hasSeenMealPlanIntro.value) return
        _hasSeenMealPlanIntro.value = true
        prefs.edit().putBoolean(AppPreferences.KEY_MEAL_PLAN_INTRO_SEEN, true).apply()
    }

    fun markSettingsIntroSeen() {
        if (_hasSeenSettingsIntro.value) return
        _hasSeenSettingsIntro.value = true
        prefs.edit().putBoolean(AppPreferences.KEY_SETTINGS_INTRO_SEEN, true).apply()
    }

    fun setThemeMode(themeMode: AppThemeMode) {
        _appSettings.value = _appSettings.value.copy(themeMode = themeMode)
        prefs.edit().putString(AppPreferences.KEY_THEME_MODE, themeMode.name).apply()
    }

    fun setDynamicColorEnabled(enabled: Boolean) {
        _appSettings.value = _appSettings.value.copy(dynamicColorEnabled = enabled)
        prefs.edit().putBoolean(AppPreferences.KEY_DYNAMIC_COLOR, enabled).apply()
    }

    fun setExpiryRemindersEnabled(enabled: Boolean) {
        _appSettings.value = _appSettings.value.copy(expiryRemindersEnabled = enabled)
        prefs.edit().putBoolean(AppPreferences.KEY_EXPIRY_REMINDERS, enabled).apply()
    }

    fun setShoppingRemindersEnabled(enabled: Boolean) {
        _appSettings.value = _appSettings.value.copy(shoppingRemindersEnabled = enabled)
        prefs.edit().putBoolean(AppPreferences.KEY_SHOPPING_REMINDERS, enabled).apply()
    }

    fun setShoppingReminderDay(dayOfWeek: Int) {
        val safeDay = dayOfWeek.coerceIn(1, 7)
        _appSettings.value = _appSettings.value.copy(shoppingDayOfWeek = safeDay)
        prefs.edit().putInt(AppPreferences.KEY_SHOPPING_DAY, safeDay).apply()
    }

    fun setShoppingReminderTime(minutesSinceMidnight: Int) {
        val safeTime = minutesSinceMidnight.coerceIn(0, 23 * 60 + 59)
        _appSettings.value = _appSettings.value.copy(shoppingTimeMinutes = safeTime)
        prefs.edit().putInt(AppPreferences.KEY_SHOPPING_TIME, safeTime).apply()
    }

    fun setShoppingReminderTiming(timing: ShoppingReminderTiming) {
        _appSettings.value = _appSettings.value.copy(shoppingReminderTiming = timing)
        prefs.edit().putString(AppPreferences.KEY_SHOPPING_REMINDER_TIMING, timing.name).apply()
    }

    fun setNearbyShoppingRemindersEnabled(enabled: Boolean) {
        _appSettings.value = _appSettings.value.copy(nearbyShoppingRemindersEnabled = enabled)
        prefs.edit().putBoolean(AppPreferences.KEY_NEARBY_SHOPPING_REMINDERS, enabled).apply()
    }

    fun addShoppingLocation(name: String, latitude: Double, longitude: Double) {
        val location = ShoppingLocation(
            name = name.trim(),
            latitude = latitude,
            longitude = longitude
        )
        if (!location.isValid()) return
        val updated = (_shoppingLocations.value + location)
            .take(ShoppingLocationStore.MAX_LOCATIONS)
        _shoppingLocations.value = updated
        ShoppingLocationStore.write(getApplication(), updated)
    }

    fun deleteShoppingLocation(location: ShoppingLocation) {
        val updated = _shoppingLocations.value.filterNot { it.id == location.id }
        _shoppingLocations.value = updated
        ShoppingLocationStore.write(getApplication(), updated)
    }

    val shoppingLayoutState = repository.shoppingLayout.map { rows -> rows.associate { it.layoutKey to it.value } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val shoppingProfile = MutableStateFlow(prefs.getString("shopping_profile", com.example.pantrypal.util.ShoppingAisles.DEFAULT_PROFILE) ?: com.example.pantrypal.util.ShoppingAisles.DEFAULT_PROFILE)
    fun selectShoppingProfile(id: String) {
        shoppingProfile.value = id
        prefs.edit().putString("shopping_profile", id).apply()
    }
    fun addShoppingProfile(name: String, onSuccess: () -> Unit) {
        val id = "shop-" + java.util.UUID.randomUUID().toString()
        shoppingAction(onSuccess = { selectShoppingProfile(id); onSuccess() }) {
            val current = repository.shoppingLayoutSnapshot()[com.example.pantrypal.util.ShoppingAisles.PROFILES_KEY]
            val type = object : com.google.gson.reflect.TypeToken<Map<String, String>>() {}.type
            val names = current?.let { com.google.gson.Gson().fromJson<Map<String, String>>(it, type) }.orEmpty()
            repository.saveShoppingLayout(com.example.pantrypal.util.ShoppingAisles.PROFILES_KEY,
                com.google.gson.Gson().toJson(names + (id to name.trim())))
        }
    }

    val prefersAisleMode = MutableStateFlow(prefs.getBoolean("shopping_aisle_mode", false))
    fun setAisleMode(enabled: Boolean) {
        prefersAisleMode.value = enabled
        prefs.edit().putBoolean("shopping_aisle_mode", enabled).apply()
    }

    val likelyRunningLowStaples = kotlinx.coroutines.flow.combine(repository.likelyRunningLowStaples, repository.getAllItems()) { stock, products ->
        stock.mapNotNull { batch -> products.firstOrNull { it.itemId == batch.itemId }?.let { it to batch } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun addLowStaple(item: ItemEntity, batch: InventoryEntity) = shoppingAction {
        repository.shoppingItemsDao.upsertShoppingItem(item.name, 1.0, "LOW_STOCK", _shoppingWeek.value, unit = batch.unit)
        markShoppingChanged()
    }
    fun cycleShoppingStore(item: ShoppingItemEntity) = shoppingAction {
        repository.shoppingItemsDao.cycleStore(item.syncId); markShoppingChanged()
    }
    private val _shoppingCompleting = MutableStateFlow(false)
    val shoppingCompleting = _shoppingCompleting.asStateFlow()
    private val _quickAdding = MutableStateFlow(false)
    val quickAdding = _quickAdding.asStateFlow()
    private val _quickAddDraft = MutableStateFlow(prefs.getString("shopping_quick_add_draft", "").orEmpty())
    val quickAddDraft = _quickAddDraft.asStateFlow()
    fun setQuickAddDraft(value: String) {
        _quickAddDraft.value = value
        prefs.edit().putString("shopping_quick_add_draft", value).apply()
    }
    val trolleyPrices by lazy {
        (getApplication<Application>() as com.example.pantrypal.PantryPalApplication)
            .featuresRepository.prices.map { rows ->
                rows.filter { it.currencyCode == "GBP" && it.quantity > 0 && it.priceMinor >= 0 }
                    .groupBy { com.example.pantrypal.util.normalizeShoppingName(it.displayName) }
            }.flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())
    }

    val shoppingProducts = repository.getAllItems().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun completeShopAndRestock(store: com.example.pantrypal.data.entity.StoreTag?, removeOnly: Boolean = false, onFinished: (Int) -> Unit = {}) {
        if (_shoppingCompleting.value || _quickAdding.value) return
        _shoppingCompleting.value = true
        val week = _shoppingWeek.value
        viewModelScope.launch {
            try {
                val count = if (removeOnly) repository.shoppingItemsDao.removeTickedOnly(week, store)
                    else repository.shoppingItemsDao.completeShopAndRestock(week, store)
                markShoppingChanged()
                shoppingError.value = null
                onFinished(count)
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (error: Exception) { shoppingError.value = error.message }
            finally { _shoppingCompleting.value = false }
        }
    }
    fun markEmptyAndAdd(item: InventoryUiModel, onSaved: (com.example.pantrypal.data.dao.ShoppingListDao.EmptyChange) -> Unit) {
        var change: com.example.pantrypal.data.dao.ShoppingListDao.EmptyChange? = null
        shoppingAction(onSuccess = { change?.let(onSaved) }) {
            change = repository.shoppingItemsDao.markEmptyAndAdd(item.inventoryId, _shoppingWeek.value); markShoppingChanged()
        }
    }
    fun undoEmpty(change: com.example.pantrypal.data.dao.ShoppingListDao.EmptyChange) = shoppingAction {
        repository.shoppingItemsDao.undoEmpty(change); markShoppingChanged()
    }

    fun quickAddShoppingItem(text: String, onAdded: (KitchenRepository.QuickAddChange) -> Unit) {
        val entry = com.example.pantrypal.util.parseQuickShoppingEntry(text) ?: return
        if (_quickAdding.value || _shoppingCompleting.value) return
        _quickAdding.value = true
        val week = _shoppingWeek.value
        viewModelScope.launch {
            try {
                val change = repository.quickAddShoppingItem(ShoppingItemEntity(
                    name = entry.name, quantity = entry.quantity, unit = entry.unit,
                    sectionId = ShoppingSectionEntity.ID_THE_REST, weekId = week
                ), week, inheritUnit = entry.unit == "pcs" &&
                    !Regex("^\\s*[0-9.,/]+\\s+(?:pcs?|pieces?)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text))
                repository.rememberShoppingItem(entry.name)
                markShoppingChanged()
                shoppingError.value = null
                onAdded(change)
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (error: Exception) { shoppingError.value = error.message }
            finally { _quickAdding.value = false }
        }
    }

    fun undoQuickAdd(change: KitchenRepository.QuickAddChange) = shoppingAction {
        repository.undoQuickAdd(change)
        markShoppingChanged()
    }

    fun confirmShoppingStock(item: ShoppingItemEntity) = shoppingAction {
        repository.saveShoppingLayout(ShoppingMetadata.checkStock(item.syncId), "false")
    }

    fun saveAisleOrder(names: List<String>) {
        shoppingAction { repository.saveShoppingLayout(com.example.pantrypal.util.ShoppingAisles.orderKey(shoppingProfile.value),
            com.google.gson.Gson().toJson(com.example.pantrypal.util.ShoppingAisles.cleanOrder(names))) }
    }

    fun assignAisle(name: String, aisle: String) {
        shoppingAction { repository.saveShoppingLayout(com.example.pantrypal.util.ShoppingAisles.assignmentKey(name, shoppingProfile.value), aisle) }
    }

    fun moveShoppingItem(item: ShoppingItemEntity, section: ShoppingSectionEntity) {
        shoppingAction {
            repository.editShoppingItem(item.syncId) { it.copy(sectionId = section.sectionId, weekId = if (section.recursEveryWeek) null else _shoppingWeek.value) }
            markShoppingChanged()
        }
    }

    val saving = MutableStateFlow(false)
    val actionError = MutableStateFlow<String?>(null)
    val loading = MutableStateFlow<Set<String>>(setOf("inventory", "meals", "history"))
    val loadErrors = MutableStateFlow<Map<String, String>>(emptyMap())
    private val reload = MutableStateFlow(0)
    fun retryLoads() { reload.value += 1 }
    fun dismissActionError() { actionError.value = null }

    private fun <T> observe(source: kotlinx.coroutines.flow.Flow<T>, key: String) = reload.flatMapLatest {
        loading.update { it + key }
        source.onEach {
            loading.update { it - key }
            loadErrors.update { it - key }
        }.catch {
            loading.update { it - key }
            loadErrors.update { it + (key to "Could not load $key. Try again.") }
        }
    }

    private val actionMutex = kotlinx.coroutines.sync.Mutex()
    private var pendingActions = 0

    private fun action(onSuccess: () -> Unit = {}, block: suspend () -> Unit) {
        pendingActions += 1
        saving.value = true
        actionError.value = null
        viewModelScope.launch {
            try { actionMutex.withLock { block() }; onSuccess() }
            catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (error: Exception) { actionError.value = error.message ?: "Could not save. Your changes are still here; try again." }
            finally { pendingActions -= 1; saving.value = pendingActions > 0 }
        }
    }

    // UI State for Inventory
    val inventoryState: StateFlow<List<InventoryUiModel>> = observe(repository.currentInventory, "inventory")
        .map { list ->
            val totals = list.groupBy { it.itemId }.mapValues { (_, batches) -> com.example.pantrypal.util.stockQuantityInUnit(batches.map { batch ->
                InventoryEntity(inventoryId = batch.inventoryId, itemId = batch.itemId, quantity = batch.quantity, unit = batch.unit, expirationDate = batch.expirationDate)
            }, batches.first().defaultUnit) }
            list.filter { it.quantity > 0 }.map { it.toUiModel(totalQuantity = totals[it.itemId]) }
        }.flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // UI State for Expiring Items
    val expiringItemsState: StateFlow<List<InventoryUiModel>> = tickerFlow(60_000L) // Check every minute
        .flatMapLatest {
            repository.getExpiringItems(expiringCutoffMillis())
        }
        .map { list ->
            list.map { it.toUiModel() }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val pastItemsState: StateFlow<List<ConsumptionWithItem>> = observe(repository.allConsumptionHistory, "history")
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // UI State for Restock Suggestions
    val restockSuggestionsState: StateFlow<List<ItemEntity>> = repository.currentInventory
        .flatMapLatest { flow { emit(repository.getRestockSuggestions(System.currentTimeMillis())) } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val shoppingLoading = MutableStateFlow(true)
    val shoppingError = MutableStateFlow<String?>(null)

    private fun shoppingAction(onSuccess: () -> Unit = {}, block: suspend () -> Unit) {
        viewModelScope.launch {
            try { block(); shoppingError.value = null; onSuccess() }
            catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (error: Exception) { shoppingError.value = error.message ?: "Shopping change could not be saved. Try again." }
        }
    }

    // UI State for Shopping List
    val shoppingListState: StateFlow<List<ShoppingItemEntity>> = repository.shoppingList
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val shoppingSectionsState: StateFlow<List<ShoppingSectionEntity>> = repository.shoppingSections
        .onEach { shoppingLoading.value = false }
        .catch { shoppingLoading.value = false; shoppingError.value = "Shopping sections could not be loaded. Reopen the app to retry." }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val shoppingHistoryState: StateFlow<List<ShoppingHistoryEntity>> = repository.shoppingHistory
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val shoppingArchiveState: StateFlow<List<ShoppingArchiveEntity>> = repository.shoppingArchive
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _shoppingBuildPreview = MutableStateFlow(
        runCatching { prefs.getString("shopping_preparation_draft", null)?.let {
            com.google.gson.Gson().fromJson(it, ShoppingBuildPreview::class.java).takeIf { draft ->
                draft.draftId.isNotBlank() && draft.quantities.size == draft.lines.size &&
                    draft.decisions.size == draft.lines.size && draft.explicit.size == draft.lines.size
            }
        } }.getOrNull()
    )
    private val _shoppingReviewOpen = MutableStateFlow(_shoppingBuildPreview.value != null)
    val shoppingReviewOpen = _shoppingReviewOpen.asStateFlow()
    fun pauseShoppingReview() { _shoppingReviewOpen.value = false }
    fun resumeShoppingReview() {
        _shoppingBuildPreview.value?.let { setShoppingWeek(it.weekId) }
        _shoppingReviewOpen.value = true
    }

    private val shoppingDraftLock = Any()
    private fun saveShoppingDraft(draft: ShoppingBuildPreview?) = synchronized(shoppingDraftLock) {
        val editor = prefs.edit()
        if (draft == null) editor.remove("shopping_preparation_draft")
        else editor.putString("shopping_preparation_draft", com.google.gson.Gson().toJson(draft))
        // Persist before publishing: a UI edit can follow the emission immediately.
        // Otherwise the initial background save can overwrite that newer edit.
        editor.apply()
        _shoppingBuildPreview.value = draft
    }
    fun editShoppingDraft(index: Int, quantity: String? = null, decision: String? = null) {
        val draft = _shoppingBuildPreview.value ?: return
        if (index !in draft.lines.indices) return
        saveShoppingDraft(draft.copy(
            quantities = draft.quantities.toMutableList().apply { quantity?.let { set(index, it) } },
            decisions = draft.decisions.toMutableList().apply { decision?.let { set(index, it) } },
            explicit = draft.explicit.toMutableList().apply { set(index, true) }
        ))
    }
    fun replaceShoppingDraftEdits(value: Boolean) {
        _shoppingBuildPreview.value?.let { saveShoppingDraft(it.copy(replaceEdited = value)) }
    }
    val shoppingBuildPreview: StateFlow<ShoppingBuildPreview?> = _shoppingBuildPreview.asStateFlow()

    val mealsState: StateFlow<List<MealEntity>> = observe(repository.allMeals, "meals")
         .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
         )

    val mealWeeksState: StateFlow<List<MealWeekEntity>> = repository.mealWeeks
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = listOf(
                MealWeekEntity("A", "Week A", "🥔", 0),
                MealWeekEntity("B", "Week B", "🐟", 1),
                MealWeekEntity("C", "Week C", "🍕", 2),
                MealWeekEntity("D", "Week D", "🍝", 3)
            )
        )

    fun addMeal(name: String, week: String, dayOfWeek: Int, mealSlot: String, ingredients: List<String>, onSaved: () -> Unit = {}) {
        action(onSaved) {
            repository.insertMeal(
                MealEntity(
                    name = name.trim(),
                    week = week,
                    ingredients = normalizedIngredients(ingredients),
                    dayOfWeek = dayOfWeek.coerceIn(1, 7),
                    mealSlot = mealSlot
                )
            )
        }
    }

    fun addOnboardingRegulars(regulars: List<String>) {
        action { repository.addOnboardingRegulars(regulars) }
    }

    fun saveOnboardingKitchen(
        regulars: List<String>,
        meals: List<com.example.pantrypal.ui.screens.OnboardingMeal>,
        stock: com.example.pantrypal.ui.screens.OnboardingStock?,
        onSaved: () -> Unit
    ) = action(onSaved) {
        repository.transaction {
            repository.addOnboardingRegulars(regulars)
            repository.addOnboardingMeals(meals.map { meal ->
                MealEntity(name = meal.name.trim(), week = _currentWeek.value,
                    ingredients = normalizedIngredients(meal.ingredients), dayOfWeek = meal.dayOfWeek.coerceIn(1, 7), mealSlot = MealEntity.SLOT_DINNER)
            })
            stock?.let {
                val id = repository.insertItem(ItemEntity(name = it.name, defaultUnit = it.unit, category = "General"))
                require(id != -1L) { "Could not save your first pantry item. Try again." }
                repository.addInventory(InventoryEntity(itemId = id, quantity = it.quantity, unit = it.unit, expirationDate = it.expiry))
            }
        }
    }

    fun updateMeal(meal: MealEntity, name: String, dayOfWeek: Int, mealSlot: String, ingredients: List<String>, servings: Double = meal.servings, onSaved: () -> Unit = {}) {
        action(onSaved) {
            repository.updateMeal(
                meal.copy(
                    name = name.trim(),
                    ingredients = com.example.pantrypal.util.scaleMealIngredients(normalizedIngredients(ingredients), servings / meal.servings),
                    servings = servings,
                    recipeId = meal.recipeId.takeIf { normalizedIngredients(ingredients) == meal.ingredients },
                    dayOfWeek = dayOfWeek.coerceIn(1, 7),
                    mealSlot = mealSlot
                )
            )
        }
    }

    fun copyMealToWeek(meal: MealEntity, targetWeek: String, onSaved: () -> Unit = {}) {
        action(onSaved) {
            if (targetWeek == meal.week) return@action
            val alreadyExists = repository.allMeals.first().any {
                it.week == targetWeek &&
                    it.dayOfWeek == meal.dayOfWeek &&
                    it.mealSlot == meal.mealSlot &&
                    it.name.equals(meal.name, ignoreCase = true)
            }
            if (!alreadyExists) {
                repository.insertMeal(meal.copy(mealId = 0, week = targetWeek, lastCookedAt = null))
            }
        }
    }

    fun copyWeek(sourceWeek: String, targetWeek: String, onSaved: () -> Unit = {}) {
        action(onSaved) {
          repository.transaction {
            val meals = repository.allMeals.first()
            val targetKeys = meals.filter { it.week == targetWeek }
                .map { Triple(it.name.lowercase(), it.dayOfWeek, it.mealSlot) }
                .toSet()
            meals.filter { it.week == sourceWeek }
                .distinctBy { Triple(it.name.lowercase(), it.dayOfWeek, it.mealSlot) }
                .forEach { meal ->
                val key = Triple(meal.name.lowercase(), meal.dayOfWeek, meal.mealSlot)
                if (key !in targetKeys) {
                    repository.insertMeal(meal.copy(mealId = 0, week = targetWeek, lastCookedAt = null))
                }
            }
          }
        }
    }

    fun buildShoppingListForWeek(week: String) = previewShoppingListForWeek(week)

    fun previewShoppingListForWeek(week: String, refresh: Boolean = false) {
        if (!refresh && _shoppingBuildPreview.value != null) { resumeShoppingReview(); return }
        _shoppingReviewOpen.value = true
        setShoppingWeek(week)
        action {
            repository.transaction {
                saveShoppingDraft(ShoppingBuildPreview(
                    weekId = week,
                    lines = reconcileShoppingIngredients(mealsForShopping(repository.allMeals.first(), week), repository.currentInventory.first()),
                    existingItems = repository.shoppingList.first(),
                    sections = repository.shoppingSections.first(),
                    layout = repository.shoppingLayoutSnapshot(),
                    inventory = repository.currentInventory.first(),
                    meals = repository.allMeals.first(),
                    recordedPurchaseIds = repository.stockRecordedShoppingIds()
                ))
            }
        }
    }

    fun dismissShoppingBuildPreview() { saveShoppingDraft(null) }

    fun commitShoppingBuildPreview(
        lines: List<ShoppingReconciliationLine>,
        replaceEdited: Boolean = false,
        onSuccess: () -> Unit = {}
    ) {
        val preview = _shoppingBuildPreview.value ?: return
        action(onSuccess) {
            repository.transaction {
                require(repository.shoppingList.first().toSet() == preview.existingItems.toSet() &&
                    repository.shoppingSections.first().toSet() == preview.sections.toSet() &&
                    repository.shoppingLayoutSnapshot() == preview.layout &&
                    repository.currentInventory.first().toSet() == preview.inventory.toSet() &&
                    repository.allMeals.first().toSet() == preview.meals.toSet() &&
                    repository.stockRecordedShoppingIds() == preview.recordedPurchaseIds) {
                    "Your list, stock or meal plan changed. Refresh this saved review before applying it."
                }
                planShoppingUpdate(lines, preview.existingItems, preview.sections, preview.weekId, preview.layout, replaceEdited, preview.recordedPurchaseIds)
                    .forEach { change ->
                        when (change.kind) {
                            ShoppingChangeKind.ADD -> repository.insertReviewedShoppingItem(change.item)
                            ShoppingChangeKind.UPDATE -> repository.updateShoppingItem(change.item)
                            ShoppingChangeKind.REMOVE -> {
                                repository.deleteShoppingItem(change.item)
                                repository.deleteShoppingMetadata(ShoppingMetadata.baseline(change.item.syncId))
                                repository.deleteShoppingMetadata(ShoppingMetadata.checkStock(change.item.syncId))
                            }
                            ShoppingChangeKind.KEEP -> Unit
                        }
                        if (change.kind == ShoppingChangeKind.KEEP &&
                            preview.layout[ShoppingMetadata.baseline(change.item.syncId)] == ShoppingMetadata.fingerprint(change.item) &&
                            !change.item.isChecked) {
                            repository.saveShoppingLayout(ShoppingMetadata.checkStock(change.item.syncId), change.checkStock.toString())
                        }
                        if (change.kind == ShoppingChangeKind.ADD || change.kind == ShoppingChangeKind.UPDATE) {
                            repository.saveShoppingLayout(ShoppingMetadata.baseline(change.item.syncId), ShoppingMetadata.fingerprint(change.item))
                            repository.saveShoppingLayout(ShoppingMetadata.checkStock(change.item.syncId), change.checkStock.toString())
                            repository.rememberShoppingItem(change.item.name)
                        }
                    }
                markShoppingChanged()
            }
            saveShoppingDraft(null)
        }
    }

    fun updateMealWeek(week: MealWeekEntity, name: String, emoji: String, onSaved: () -> Unit = {}) {
        action(onSaved) {
            repository.updateMealWeek(week.copy(name = name.trim(), emoji = emoji.trim()))
        }
    }

    fun deleteMeal(meal: MealEntity) {
        action {
            repository.deleteMeal(meal)
        }
    }

    data class ManualProductChoice(val name: String, val products: List<ItemEntity>, val choose: (Long?) -> Unit)
    private val _manualProductChoice = MutableStateFlow<ManualProductChoice?>(null)
    val manualProductChoice = _manualProductChoice.asStateFlow()
    fun cancelManualProductChoice() { _manualProductChoice.value = null }

    fun addItem(
        name: String,
        quantity: Double,
        unit: String,
        category: String,
        isVeg: Boolean,
        isGlutenFree: Boolean,
        barcode: String? = null,
        expirationDate: Long? = null,
        imageUrl: String? = null,
        isUsual: Boolean = false,
        lowStockThreshold: Double? = null,
        storageLocation: String = InventoryEntity.LOCATION_PANTRY,
        isOpened: Boolean = false,
        existingProductId: Long? = null,
        forceNewProduct: Boolean = false,
        onSaved: () -> Unit = {}
    ) {
        action {
          if (barcode.isNullOrBlank() && existingProductId == null && !forceNewProduct) {
              val matches = repository.matchingProducts(name, unit)
              if (matches.isNotEmpty()) {
                  _manualProductChoice.value = ManualProductChoice(name, matches) { selected ->
                      addItem(name, quantity, unit, category, isVeg, isGlutenFree, barcode, expirationDate,
                          imageUrl, isUsual, lowStockThreshold, storageLocation, isOpened,
                          existingProductId = selected, forceNewProduct = selected == null,
                          onSaved = { _manualProductChoice.value = null; onSaved() })
                  }
                  return@action
              }
          }
          repository.transaction {
            var itemId: Long = existingProductId ?: -1L
            if (existingProductId != null) {
                val product = requireNotNull(repository.getProduct(existingProductId)) { "That product was removed. Cancel and choose again." }
                require(product.name.trim().equals(name.trim(), ignoreCase = true) && com.example.pantrypal.util.convertShoppingQuantity(1.0, unit, product.defaultUnit) != null) { "The product changed. Cancel and choose again." }
            }

            if (!barcode.isNullOrEmpty()) {
                 val existingItem = repository.getItemByBarcode(barcode)
                 if (existingItem != null) {
                     itemId = existingItem.itemId
                 }
            }

            if (itemId == -1L) {
                val item = ItemEntity(
                    name = name,
                    defaultUnit = unit,
                    category = category,
                    isVegetarian = isVeg,
                    isGlutenFree = isGlutenFree,
                    isUsual = isUsual,
                    lowStockThreshold = lowStockThreshold,
                    barcode = barcode,
                    imageUrl = imageUrl
                )
                itemId = repository.insertItem(item)
            }

            require(itemId != -1L) { "That barcode was added elsewhere. Try saving again." }
            if (itemId != -1L) {
                val inventory = InventoryEntity(
                    itemId = itemId,
                    quantity = quantity,
                    unit = unit,
                    expirationDate = expirationDate,
                    storageLocation = storageLocation,
                    isOpened = isOpened
                )
                repository.addInventory(inventory)
                if (existingProductId == null && (isUsual || lowStockThreshold != null)) {
                    repository.updateStockSettings(itemId, isUsual, lowStockThreshold)
                }
                val defaults = AddItemDefaults(
                    unit = unit.trim().ifBlank { "pcs" },
                    category = category.trim().ifBlank { "General" },
                    storageLocation = storageLocation.trim().ifBlank { InventoryEntity.LOCATION_PANTRY }
                )
                _addItemDefaults.value = defaults
                prefs.edit()
                    .putString(AppPreferences.KEY_ADD_ITEM_UNIT, defaults.unit)
                    .putString(AppPreferences.KEY_ADD_ITEM_CATEGORY, defaults.category)
                    .putString(AppPreferences.KEY_ADD_ITEM_LOCATION, defaults.storageLocation)
                    .apply()
            }
          }
          onSaved()
        }
    }

    suspend fun getItemByBarcode(barcode: String): ItemEntity? {
        return repository.getItemByBarcode(barcode) ?: repository.getItemByBarcodeFromApi(barcode)
    }

    suspend fun getInventoryByBarcode(barcode: String): List<InventoryWithItemMap> {
        return repository.getInventoryByBarcode(barcode)
    }

    fun consumeItem(inventoryId: Long, itemId: Long, quantity: Double, type: ConsumptionType, reason: String? = null, onSaved: () -> Unit = {}) = action(onSaved) {
        repository.stockOperations.consume(listOf(com.example.pantrypal.data.repository.StockOperations.Use(inventoryId, itemId, quantity)), type, _shoppingWeek.value, reason)
        markShoppingChanged()
    }

    fun consumeItems(items: List<InventoryWithItemMap>, type: ConsumptionType) = consumeItemAmounts(items.map { it to minOf(1.0, it.quantity) }, type)

    fun consumeItemAmounts(items: List<Pair<InventoryWithItemMap, Double>>, type: ConsumptionType, onSaved: () -> Unit = {}) = action(onSaved) {
        repository.stockOperations.consume(items.map { (item, amount) -> com.example.pantrypal.data.repository.StockOperations.Use(item.inventoryId, item.itemId, amount) }, type, _shoppingWeek.value)
        markShoppingChanged()
    }

    fun adjustInventoryQuantity(inventoryId: Long, delta: Double) = action {
        require(delta.isFinite())
        repository.stockOperations.edit(inventoryId) { it.copy(quantity = it.quantity + delta) }
    }

    fun toggleInventoryOpened(item: InventoryUiModel) = action {
        repository.stockOperations.edit(item.inventoryId) { it.copy(isOpened = !it.isOpened) }
    }

    fun updateInventoryLocation(item: InventoryUiModel, storageLocation: String) = action {
        repository.stockOperations.edit(item.inventoryId) { it.copy(storageLocation = storageLocation.trim().ifBlank { InventoryEntity.LOCATION_PANTRY }) }
    }

    fun updateInventoryDetails(item: InventoryUiModel, usual: Boolean, threshold: Double?, location: String, onSaved: () -> Unit) = action(onSaved) {
        repository.transaction {
            repository.updateStockSettings(item.itemId, usual, threshold)
            repository.stockOperations.edit(item.inventoryId) { it.copy(storageLocation = location) }
        }
    }

    fun updateStockSettings(itemId: Long, isUsual: Boolean, lowStockThreshold: Double?) {
        action {
            repository.updateStockSettings(itemId, isUsual, lowStockThreshold)
        }
    }

    fun addRestockToShopping(item: ItemEntity, weekId: String = _currentWeek.value) = action {
        repository.stockOperations.restock(item, weekId)
        markShoppingChanged()
    }

    fun addShoppingItem(
        name: String,
        quantity: Double,
        unit: String,
        sectionId: Long = ShoppingSectionEntity.ID_THE_REST,
        weekId: String? = _currentWeek.value
    ) {
        shoppingAction {
             val trimmedName = name.trim()
             val item = ShoppingItemEntity(
                 name = trimmedName,
                 quantity = quantity,
                 unit = unit.trim().ifEmpty { "pcs" },
                 sectionId = sectionId,
                 weekId = weekId
             )
             repository.addShoppingItem(item)
             repository.rememberShoppingItem(trimmedName)
             markShoppingChanged()
        }
    }

    fun updateShoppingItem(item: ShoppingItemEntity, name: String, quantity: Double, unit: String) {
        shoppingAction {
            val trimmedName = name.trim()
            repository.editShoppingItem(item.syncId) { current ->
                current.copy(
                    name = if (trimmedName != item.name) trimmedName else current.name,
                    quantity = if (quantity != item.quantity) quantity else current.quantity,
                    unit = if (unit.trim() != item.unit) unit.trim().ifEmpty { "pcs" } else current.unit
                )
            }
            repository.rememberShoppingItem(trimmedName)
            markShoppingChanged()
        }
    }

    fun addShoppingSection(name: String, recursEveryWeek: Boolean) {
        shoppingAction {
            val nextOrder = (repository.shoppingSections.first().maxOfOrNull { it.sortOrder } ?: 0) + 1
            repository.insertShoppingSection(
                ShoppingSectionEntity(
                    name = name.trim(),
                    sortOrder = nextOrder,
                    recursEveryWeek = recursEveryWeek
                )
            )
            markShoppingChanged()
        }
    }

    fun updateShoppingSection(section: ShoppingSectionEntity, name: String, recursEveryWeek: Boolean) {
        shoppingAction {
            repository.updateShoppingSection(
                section.copy(name = name.trim(), recursEveryWeek = recursEveryWeek)
            )
            markShoppingChanged()
        }
    }

    fun deleteShoppingSection(section: ShoppingSectionEntity) {
        if (section.systemKey != null) return
        shoppingAction {
            repository.deleteShoppingItemsInSection(section.sectionId)
            repository.deleteShoppingSection(section)
            markShoppingChanged()
        }
    }

    fun toggleShoppingItem(item: ShoppingItemEntity, onSaved: () -> Unit = {}) {
        shoppingAction(onSaved) {
            repository.editShoppingItem(item.syncId) {
                check(it.isChecked == item.isChecked) { "The list changed. Check this item again." }
                it.copy(isChecked = !item.isChecked)
            }
            if (item.isChecked) repository.deleteShoppingMetadata(ShoppingMetadata.completed(item.syncId))
            markShoppingChanged()
        }
    }

    fun deleteShoppingItem(item: ShoppingItemEntity) {
        shoppingAction {
            repository.deleteShoppingItem(item)
            markShoppingChanged()
        }
    }

    fun restoreShoppingItem(item: ShoppingItemEntity) {
        shoppingAction {
            repository.addShoppingItem(item)
            markShoppingChanged()
        }
    }

    fun clearCheckedShoppingItems(weekId: String = _currentWeek.value) = action {
        repository.transaction { repository.archiveAndClearCheckedShoppingItems(weekId) }
        markShoppingChanged()
    }

    fun finishShopping(
        weekId: String,
        locations: Map<String, String>,
        defaultLocation: String,
        updatePantry: Boolean,
        reviewedItems: List<ShoppingItemEntity>,
        onFinished: (Int) -> Unit
    ) {
        var count = 0
        action(onSuccess = { onFinished(count) }) {
            count = repository.finishShopping(weekId, locations, defaultLocation, updatePantry, reviewedItems)
            markShoppingChanged()
        }
    }

    fun prepareNextShop(onSuccess: () -> Unit = {}) = action(onSuccess) {
        repository.prepareNextShop()
        markShoppingChanged()
    }
}

data class InventoryUiModel(
    val inventoryId: Long,
    val itemId: Long,
    val name: String,
    val quantity: String,
    val quantityValue: Double,
    val unit: String,
    val category: String,
    val storageLocation: String,
    val expirationDate: Long?,
    val expiryStatus: ExpiryStatus,
    val expiryLabel: String,
    val isOpened: Boolean,
    val isUsual: Boolean,
    val lowStockThreshold: Double?,
    val stockUnit: String = unit,
    val tags: List<String>,
    val imageUrl: String? = null,
    val isRestockNeeded: Boolean = false,
    val addedDate: Long
)

fun InventoryWithItemMap.toUiModel(totalQuantity: Double? = com.example.pantrypal.util.convertShoppingQuantity(quantity, unit, defaultUnit)): InventoryUiModel {
    val tags = mutableListOf<String>()
    if (isVegetarian) tags.add("Veg")
    if (isGlutenFree) tags.add("GF")
    if (totalQuantity == null) tags.add("Check stock units")

    val status = classifyExpiry(expirationDate)
    return InventoryUiModel(
        inventoryId = inventoryId,
        itemId = itemId,
        name = name,
        quantity = "$quantity $unit",
        quantityValue = quantity,
        unit = unit,
        category = category,
        storageLocation = storageLocation,
        expirationDate = expirationDate,
        expiryStatus = status,
        expiryLabel = expiryLabel(status, expirationDate),
        isOpened = isOpened,
        isUsual = isUsual,
        lowStockThreshold = lowStockThreshold,
        stockUnit = defaultUnit,
        tags = tags,
        imageUrl = imageUrl,
        isRestockNeeded = lowStockThreshold?.let { threshold -> totalQuantity?.let { it <= threshold } } == true,
        addedDate = addedDate
    )
}

data class ShoppingBuildPreview(
    val weekId: String,
    val lines: List<ShoppingReconciliationLine>,
    val existingItems: List<ShoppingItemEntity>,
    val sections: List<ShoppingSectionEntity>,
    val layout: Map<String, String>,
    val inventory: List<InventoryWithItemMap>,
    val meals: List<MealEntity>,
    val recordedPurchaseIds: Set<String> = emptySet(),
    val draftId: String = java.util.UUID.randomUUID().toString(),
    val quantities: List<String> = lines.map { if (it.buyQuantity % 1.0 == 0.0) it.buyQuantity.toLong().toString() else it.buyQuantity.toString() },
    val decisions: List<String> = lines.map { when(it.status) {
        ShoppingNeedStatus.ALREADY_AT_HOME -> "have"
        ShoppingNeedStatus.CHECK_STOCK -> "check"
        ShoppingNeedStatus.NEED_TO_BUY -> "need"
    } },
    val explicit: List<Boolean> = lines.map { false },
    val replaceEdited: Boolean = false
)

class MainViewModelFactory(private val repository: KitchenRepository, private val application: Application) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MainViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return MainViewModel(repository, application) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
