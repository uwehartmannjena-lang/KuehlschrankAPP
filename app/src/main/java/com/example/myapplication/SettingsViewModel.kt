package com.example.myapplication

// FIX: In-App-Sprachumschaltung repariert (AppCompat/LocaleManager, Manifest-Service und stringResource-Anbindung korrigiert).
// FIX: Mehrsprachige App-Oberfläche (9 Sprachen + Systemstandard) mit In-App-Sprachumschalter in den Einstellungen integriert.
import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.mutableStateOf
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.data.AppDatabase
import com.example.myapplication.data.UiAppearanceConfig
import com.example.myapplication.data.UserLearnedCorrection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

import android.content.ContentValues
import android.content.SharedPreferences
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.GsonBuilder
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings_datastore")

// FIX: E-Mail-Postfach-Verknüpfung (IMAP/App-Passwort) in Einstellungen und Worker integriert.
class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        val BASE_UNITS = listOf("Stk.", "g", "kg", "ml", "L", "Packung")
        const val PREF_KEY_CUSTOM_UNITS = "custom_units_set"
        const val PREFS_SETTINGS = "settings"

        const val PREF_AUTO_CATEGORIZATION = "pref_auto_categorization"
        const val PREF_AUTO_CLEAN_SHOPPING_LIST = "pref_auto_clean_shopping_list"
        const val PREF_FORCE_OFFLINE_AI = "pref_force_offline_ai"
        const val PREF_BUDGET_LIMIT = "pref_budget_limit"
        const val PREF_OPENED_SHELF_LIFE = "pref_opened_shelf_life"

        const val PREF_EMAIL_ADDRESS = "pref_email_address"
        const val PREF_EMAIL_APP_PASSWORD = "pref_email_app_password"
        const val PREF_IMAP_SERVER = "pref_imap_server"

        const val PREF_APP_DESIGN_STYLE = "pref_app_design_style"
        const val PREF_UI_APPEARANCE_CONFIG = "pref_ui_appearance_config"
        const val PREF_APP_LANGUAGE = "pref_app_language"

        fun getUiAppearanceConfig(context: Context): UiAppearanceConfig {
            val json = context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
                .getString(PREF_UI_APPEARANCE_CONFIG, null)
            return if (!json.isNullOrBlank()) {
                try {
                    com.google.gson.Gson().fromJson(json, UiAppearanceConfig::class.java) ?: UiAppearanceConfig()
                } catch (_: Exception) {
                    UiAppearanceConfig()
                }
            } else UiAppearanceConfig()
        }
        const val DESIGN_STYLE_FRESH_FOCUS = "FRESH_FOCUS"
        const val DESIGN_STYLE_FRIDGE_3D = "FRIDGE_3D"
        const val DESIGN_STYLE_SMART_HOURGLASS = "SMART_HOURGLASS"
        const val DESIGN_STYLE_FOOD_TAG = "FOOD_TAG"
        const val DESIGN_STYLE_INFINITY_LOOP = "INFINITY_LOOP"

        fun getAppDesignStyle(context: Context): String {
            return context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
                .getString(PREF_APP_DESIGN_STYLE, DESIGN_STYLE_FRIDGE_3D) ?: DESIGN_STYLE_FRIDGE_3D
        }

        val KEY_EMAIL_ADDRESS = stringPreferencesKey("pref_email_address")
        val KEY_EMAIL_APP_PASSWORD = stringPreferencesKey("pref_email_app_password")
        val KEY_IMAP_SERVER = stringPreferencesKey("pref_imap_server")

        fun getEmailAddress(context: Context): String {
            return context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
                .getString(PREF_EMAIL_ADDRESS, "") ?: ""
        }

        fun getEmailAppPassword(context: Context): String {
            return context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
                .getString(PREF_EMAIL_APP_PASSWORD, "") ?: ""
        }

        fun getImapServer(context: Context): String {
            return context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
                .getString(PREF_IMAP_SERVER, "imap.gmail.com") ?: "imap.gmail.com"
        }

        fun getCombinedUnits(context: Context): List<String> {
            val prefs = context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
            val custom = prefs.getStringSet(PREF_KEY_CUSTOM_UNITS, emptySet()) ?: emptySet()
            return (BASE_UNITS + custom.sorted()).distinct()
        }

        fun isForceOfflineAi(context: Context): Boolean {
            return context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
                .getBoolean(PREF_FORCE_OFFLINE_AI, false)
        }

        fun getForceOfflineAiFlow(context: Context): Flow<Boolean> = callbackFlow {
            val prefs = context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
            trySend(prefs.getBoolean(PREF_FORCE_OFFLINE_AI, false))
            val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == PREF_FORCE_OFFLINE_AI) {
                    trySend(prefs.getBoolean(PREF_FORCE_OFFLINE_AI, false))
                }
            }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }

        fun isAutoCategorization(context: Context): Boolean {
            return context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
                .getBoolean(PREF_AUTO_CATEGORIZATION, true)
        }

        fun getAutoCategorizationFlow(context: Context): Flow<Boolean> = callbackFlow {
            val prefs = context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
            trySend(prefs.getBoolean(PREF_AUTO_CATEGORIZATION, true))
            val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == PREF_AUTO_CATEGORIZATION) {
                    trySend(prefs.getBoolean(PREF_AUTO_CATEGORIZATION, true))
                }
            }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }

        fun isAutoCleanShoppingList(context: Context): Boolean {
            return context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
                .getBoolean(PREF_AUTO_CLEAN_SHOPPING_LIST, false)
        }

        fun getBudgetLimit(context: Context): Int {
            return context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
                .getInt(PREF_BUDGET_LIMIT, 150)
        }

        fun getOpenedShelfLifeDays(context: Context): Int {
            return context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
                .getInt(PREF_OPENED_SHELF_LIFE, 3)
        }
    }

    private val db = AppDatabase.getDatabase(application)
    private val userLearnedDao = db.userLearnedDao()
    private val prefs = application.getSharedPreferences("receipt_folder_prefs", Context.MODE_PRIVATE)
    private val settingsPrefs = application.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)

    private val _learnedCorrections = MutableStateFlow<List<UserLearnedCorrection>>(emptyList())
    val learnedCorrections: StateFlow<List<UserLearnedCorrection>> = _learnedCorrections.asStateFlow()

    private val _scanIntervalMinutes = MutableStateFlow(prefs.getLong("receipt_scan_interval", 60L))
    val scanIntervalMinutes: StateFlow<Long> = _scanIntervalMinutes.asStateFlow()

    private val _customUnits = MutableStateFlow<List<String>>(emptyList())
    val customUnits: StateFlow<List<String>> = _customUnits.asStateFlow()

    private val _allUnits = MutableStateFlow<List<String>>(BASE_UNITS)
    val allUnits: StateFlow<List<String>> = _allUnits.asStateFlow()

    private val _autoCategorization = MutableStateFlow(settingsPrefs.getBoolean(PREF_AUTO_CATEGORIZATION, true))
    val autoCategorization: StateFlow<Boolean> = _autoCategorization.asStateFlow()

    private val _autoCleanShoppingList = MutableStateFlow(settingsPrefs.getBoolean(PREF_AUTO_CLEAN_SHOPPING_LIST, false))
    val autoCleanShoppingList: StateFlow<Boolean> = _autoCleanShoppingList.asStateFlow()

    private val _forceOfflineAi = MutableStateFlow(settingsPrefs.getBoolean(PREF_FORCE_OFFLINE_AI, false))
    val forceOfflineAi: StateFlow<Boolean> = _forceOfflineAi.asStateFlow()

    private val _budgetLimit = MutableStateFlow(settingsPrefs.getInt(PREF_BUDGET_LIMIT, 150))
    val budgetLimit: StateFlow<Int> = _budgetLimit.asStateFlow()

    private val _openedShelfLife = MutableStateFlow(settingsPrefs.getInt(PREF_OPENED_SHELF_LIFE, 3))
    val openedShelfLife: StateFlow<Int> = _openedShelfLife.asStateFlow()

    // FIX: Einstellungs-Option und dynamische Umschaltung für die 5 verschiedenen App-Design-Stile implementiert.
    private val _appDesignStyle = MutableStateFlow(settingsPrefs.getString(PREF_APP_DESIGN_STYLE, DESIGN_STYLE_FRIDGE_3D) ?: DESIGN_STYLE_FRIDGE_3D)
    val appDesignStyle: StateFlow<String> = _appDesignStyle.asStateFlow()

    // FIX: Mehrsprachige App-Oberfläche (9 Sprachen + Systemstandard) mit In-App-Sprachumschalter in den Einstellungen integriert.
    private val _appLanguageTag = MutableStateFlow(settingsPrefs.getString(PREF_APP_LANGUAGE, "system") ?: "system")
    val appLanguageTag: StateFlow<String> = _appLanguageTag.asStateFlow()

    fun setAppLanguage(tag: String, context: Context? = null) {
        _appLanguageTag.value = tag
        settingsPrefs.edit().putString(PREF_APP_LANGUAGE, tag).apply()
        val localeList = if (tag.isEmpty() || tag == "system") {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(tag)
        }
        AppCompatDelegate.setApplicationLocales(localeList)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && context != null) {
            try {
                val localeManager = context.getSystemService(android.app.LocaleManager::class.java)
                val osLocaleList = if (tag.isEmpty() || tag == "system") {
                    android.os.LocaleList.getEmptyLocaleList()
                } else {
                    android.os.LocaleList.forLanguageTags(tag)
                }
                localeManager?.applicationLocales = osLocaleList
            } catch (_: Exception) {}
        }

        if (context is android.app.Activity) {
            context.recreate()
        }
    }

    private val _uiAppearance = MutableStateFlow(getUiAppearanceConfig(application))
    val uiAppearance: StateFlow<UiAppearanceConfig> = _uiAppearance.asStateFlow()

    fun updateUiAppearance(update: (UiAppearanceConfig) -> UiAppearanceConfig) {
        val newConfig = update(_uiAppearance.value)
        _uiAppearance.value = newConfig
        saveUiAppearanceConfig(newConfig)
    }

    fun resetAppearanceToDefault() {
        val defaultConfig = UiAppearanceConfig()
        _uiAppearance.value = defaultConfig
        saveUiAppearanceConfig(defaultConfig)
    }

    fun exportAppearanceJson(): String {
        return try {
            com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(_uiAppearance.value)
        } catch (_: Exception) {
            "{}"
        }
    }

    fun importAppearanceJson(json: String): Boolean {
        return try {
            val imported = com.google.gson.Gson().fromJson(json, UiAppearanceConfig::class.java)
            if (imported != null) {
                _uiAppearance.value = imported
                saveUiAppearanceConfig(imported)
                true
            } else false
        } catch (_: Exception) {
            false
        }
    }

    private fun saveUiAppearanceConfig(config: UiAppearanceConfig) {
        viewModelScope.launch(Dispatchers.IO) {
            val json = com.google.gson.Gson().toJson(config)
            settingsPrefs.edit().putString(PREF_UI_APPEARANCE_CONFIG, json).apply()
        }
    }

    fun setAppDesignStyle(style: String) {
        _appDesignStyle.value = style
        settingsPrefs.edit().putString(PREF_APP_DESIGN_STYLE, style).apply()
    }

    val emailAddressFlow: Flow<String> = getApplication<Application>().settingsDataStore.data
        .map { prefs -> prefs[KEY_EMAIL_ADDRESS] ?: settingsPrefs.getString(PREF_EMAIL_ADDRESS, "") ?: "" }

    val emailPasswordFlow: Flow<String> = getApplication<Application>().settingsDataStore.data
        .map { prefs -> prefs[KEY_EMAIL_APP_PASSWORD] ?: settingsPrefs.getString(PREF_EMAIL_APP_PASSWORD, "") ?: "" }

    val imapServerFlow: Flow<String> = getApplication<Application>().settingsDataStore.data
        .map { prefs -> prefs[KEY_IMAP_SERVER] ?: settingsPrefs.getString(PREF_IMAP_SERVER, "imap.gmail.com") ?: "imap.gmail.com" }

    val emailAddress: StateFlow<String> = emailAddressFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, settingsPrefs.getString(PREF_EMAIL_ADDRESS, "") ?: "")

    val emailAppPassword: StateFlow<String> = emailPasswordFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, settingsPrefs.getString(PREF_EMAIL_APP_PASSWORD, "") ?: "")

    val imapServer: StateFlow<String> = imapServerFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, settingsPrefs.getString(PREF_IMAP_SERVER, "imap.gmail.com") ?: "imap.gmail.com")

    fun saveEmailConfig(email: String, appPassword: String, imapServer: String) {
        val cleanEmail = email.trim()
        val cleanPass = appPassword.trim()
        val cleanHost = imapServer.trim().ifBlank { "imap.gmail.com" }

        viewModelScope.launch(Dispatchers.IO) {
            getApplication<Application>().settingsDataStore.edit { prefs ->
                prefs[KEY_EMAIL_ADDRESS] = cleanEmail
                prefs[KEY_EMAIL_APP_PASSWORD] = cleanPass
                prefs[KEY_IMAP_SERVER] = cleanHost
            }
        }

        settingsPrefs.edit()
            .putString(PREF_EMAIL_ADDRESS, cleanEmail)
            .putString(PREF_EMAIL_APP_PASSWORD, cleanPass)
            .putString(PREF_IMAP_SERVER, cleanHost)
            .apply()

        EmailFetchWorker.saveEmailCredentials(
            context = getApplication(),
            host = cleanHost,
            port = 993,
            user = cleanEmail,
            pass = cleanPass
        )
    }

    fun saveEmailCredentials(email: String, appPassword: String, imapHost: String) {
        saveEmailConfig(email, appPassword, imapHost)
    }

    fun setEmailAddress(email: String) {
        saveEmailConfig(email, emailAppPassword.value, imapServer.value)
    }

    fun setEmailAppPassword(password: String) {
        saveEmailConfig(emailAddress.value, password, imapServer.value)
    }

    fun setImapServer(host: String) {
        saveEmailConfig(emailAddress.value, emailAppPassword.value, host)
    }

    init {
        loadLearnedCorrections()
        loadCustomUnits()
    }

    fun loadLearnedCorrections() {
        viewModelScope.launch(Dispatchers.IO) {
            _learnedCorrections.value = userLearnedDao.getAllLearnedCorrections()
        }
    }

    fun setAutoCategorization(enabled: Boolean) {
        _autoCategorization.value = enabled
        settingsPrefs.edit().putBoolean(PREF_AUTO_CATEGORIZATION, enabled).apply()
    }

    fun setAutoCleanShoppingList(enabled: Boolean) {
        _autoCleanShoppingList.value = enabled
        settingsPrefs.edit().putBoolean(PREF_AUTO_CLEAN_SHOPPING_LIST, enabled).apply()
    }

    fun setForceOfflineAi(enabled: Boolean) {
        _forceOfflineAi.value = enabled
        settingsPrefs.edit().putBoolean(PREF_FORCE_OFFLINE_AI, enabled).apply()
    }

    fun setBudgetLimit(limit: Int) {
        val safeLimit = limit.coerceAtLeast(0)
        _budgetLimit.value = safeLimit
        settingsPrefs.edit().putInt(PREF_BUDGET_LIMIT, safeLimit).apply()
    }

    fun setOpenedShelfLife(days: Int) {
        val safeDays = days.coerceIn(1, 30)
        _openedShelfLife.value = safeDays
        settingsPrefs.edit().putInt(PREF_OPENED_SHELF_LIFE, safeDays).apply()
    }

    fun clearLearnedCorrections() {
        viewModelScope.launch(Dispatchers.IO) {
            userLearnedDao.deleteAll()
            ReceiptImportSanitizer.setLearnedCorrections(emptyMap())
            loadLearnedCorrections()
        }
    }

    fun loadCustomUnits() {
        val savedSet = settingsPrefs.getStringSet(PREF_KEY_CUSTOM_UNITS, emptySet()) ?: emptySet()
        val customList = savedSet.toList().sorted()
        _customUnits.value = customList
        _allUnits.value = (BASE_UNITS + customList).distinct()
    }

    fun addCustomUnit(unit: String) {
        val trimmed = unit.trim()
        if (trimmed.isBlank() || BASE_UNITS.any { it.equals(trimmed, ignoreCase = true) }) return
        val currentSet = settingsPrefs.getStringSet(PREF_KEY_CUSTOM_UNITS, emptySet())?.toMutableSet() ?: mutableSetOf()
        currentSet.add(trimmed)
        settingsPrefs.edit().putStringSet(PREF_KEY_CUSTOM_UNITS, currentSet).apply()
        loadCustomUnits()
    }

    fun deleteCustomUnit(unit: String) {
        val currentSet = settingsPrefs.getStringSet(PREF_KEY_CUSTOM_UNITS, emptySet())?.toMutableSet() ?: return
        if (currentSet.remove(unit)) {
            settingsPrefs.edit().putStringSet(PREF_KEY_CUSTOM_UNITS, currentSet).apply()
            loadCustomUnits()
        }
    }

    fun removeCustomUnit(unit: String) {
        deleteCustomUnit(unit)
    }

    fun updateCorrection(rawText: String, newCorrectedName: String) {
        val trimmed = newCorrectedName.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val updated = UserLearnedCorrection(
                receiptRawText = rawText,
                correctedName = trimmed,
                timestamp = System.currentTimeMillis()
            )
            userLearnedDao.insertCorrection(updated)
            ReceiptImportSanitizer.addLearnedCorrection(rawText, trimmed)
            loadLearnedCorrections()
        }
    }

    fun deleteCorrection(correction: UserLearnedCorrection) {
        viewModelScope.launch(Dispatchers.IO) {
            userLearnedDao.deleteCorrection(correction)
            loadLearnedCorrections()
        }
    }

    fun setScanInterval(minutes: Long) {
        _scanIntervalMinutes.value = minutes
        FolderObserverWorker.updateInterval(getApplication(), minutes)
    }

    fun createFullJsonBackup(context: Context, onResult: ((Boolean, String) -> Unit)? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val fridgeItems = db.fridgeItemDao().getAllFridgeItems().first()
                val shoppingItems = db.shoppingListDao().getAllShoppingItems().first()
                val wastedItems = db.fridgeItemDao().getAllWastedItems().first()
                val consumedItems = db.fridgeItemDao().getAllConsumedItems().first()
                val mealPlans = db.mealPlanDao().getAllMealPlans().first()
                val customUnits = db.fridgeItemDao().getAllCustomUnits().first()
                val favoriteRecipes = db.fridgeItemDao().getAllFavoriteRecipes().first()
                val loyaltyCards = db.fridgeItemDao().getAllLoyaltyCards().first()
                val consumptionPatterns = db.fridgeItemDao().getAllConsumptionPatterns().first()
                val learnedCorrections = db.userLearnedDao().getAllLearnedCorrections()

                val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                val fileName = "fridge_backup_$timeStamp.json"

                val backupMap = mapOf(
                    "version" to 1,
                    "createdAt" to timeStamp,
                    "timestamp" to System.currentTimeMillis(),
                    "fridgeItems" to fridgeItems,
                    "shoppingItems" to shoppingItems,
                    "wastedItems" to wastedItems,
                    "consumedItems" to consumedItems,
                    "mealPlans" to mealPlans,
                    "customUnits" to customUnits,
                    "favoriteRecipes" to favoriteRecipes,
                    "loyaltyCards" to loyaltyCards,
                    "consumptionPatterns" to consumptionPatterns,
                    "learnedCorrections" to learnedCorrections
                )

                val gson = GsonBuilder().setPrettyPrinting().create()
                val jsonString = gson.toJson(backupMap)

                var savedPath = ""
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                        put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
                        put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    }
                    val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    if (uri != null) {
                        context.contentResolver.openOutputStream(uri)?.use { os ->
                            os.write(jsonString.toByteArray(Charsets.UTF_8))
                        }
                        savedPath = "Downloads/$fileName"
                    }
                } else {
                    val dlDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                    if (!dlDir.exists()) dlDir.mkdirs()
                    val targetFile = File(dlDir, fileName)
                    FileOutputStream(targetFile).use { os ->
                        os.write(jsonString.toByteArray(Charsets.UTF_8))
                    }
                    savedPath = targetFile.absolutePath
                }

                try {
                    val appDlDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    if (appDlDir != null) {
                        if (!appDlDir.exists()) appDlDir.mkdirs()
                        val fallbackFile = File(appDlDir, fileName)
                        FileOutputStream(fallbackFile).use { os ->
                            os.write(jsonString.toByteArray(Charsets.UTF_8))
                        }
                        if (savedPath.isBlank()) savedPath = fallbackFile.absolutePath
                    }
                } catch (_: Exception) {}

                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Backup erfolgreich erstellt: $fileName", Toast.LENGTH_LONG).show()
                    onResult?.invoke(true, savedPath)
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Fehler beim Backup: ${e.message}", Toast.LENGTH_LONG).show()
                    onResult?.invoke(false, e.message ?: "Unbekannter Fehler")
                }
            }
        }
    }

    val isAutoBackupEnabled = mutableStateOf(
        getApplication<Application>().getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
            .getBoolean("pref_auto_backup", false)
    )
    val lastAutoBackupTime = mutableStateOf(
        getApplication<Application>().getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
            .getString("last_auto_backup", null) ?: ""
    )

    fun setAutoBackupEnabled(enabled: Boolean, context: Context) {
        isAutoBackupEnabled.value = enabled
        context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
            .edit().putBoolean("pref_auto_backup", enabled).apply()
        AutoBackupWorker.schedule(context, enabled)
    }

    fun exportBackupJson(context: Context, uri: Uri, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val db = AppDatabase.getDatabase(context)
                val items = db.fridgeItemDao().getAllFridgeItems().first()
                val shopping = db.fridgeItemDao().getAllShoppingItems().first()
                val corrections = db.fridgeItemDao().getAllUserLearnedCorrectionsSync()

                val backupPayload = mapOf(
                    "schemaVersion" to 2,
                    "timestamp" to System.currentTimeMillis(),
                    "fridgeItems" to items,
                    "shoppingItems" to shopping,
                    "learnedCorrections" to corrections
                )
                val json = com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(backupPayload)
                context.contentResolver.openOutputStream(uri)?.use { output ->
                    output.write(json.toByteArray(Charsets.UTF_8))
                }
                val dateFormatted = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.GERMANY).format(Date())
                context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
                    .edit().putString("last_auto_backup", dateFormatted).apply()
                withContext(Dispatchers.Main) {
                    lastAutoBackupTime.value = dateFormatted
                    onResult(true, null)
                }
            } catch (e: Exception) {
                android.util.Log.e("SettingsViewModel", "Export Error", e)
                withContext(Dispatchers.Main) {
                    onResult(false, e.localizedMessage)
                }
            }
        }
    }

    fun importBackupJson(context: Context, uri: Uri, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: throw IllegalArgumentException("Konnte Datei nicht lesen")
                
                val type = object : com.google.gson.reflect.TypeToken<Map<String, Any>>() {}.type
                val data: Map<String, Any> = com.google.gson.Gson().fromJson(json, type) ?: throw IllegalArgumentException("Ungültiges JSON-Format")

                val db = AppDatabase.getDatabase(context)
                val dao = db.fridgeItemDao()

                val itemsRaw = data["fridgeItems"] ?: data["items"]
                if (itemsRaw != null) {
                    val itemsJson = com.google.gson.Gson().toJson(itemsRaw)
                    val itemsType = object : com.google.gson.reflect.TypeToken<List<com.example.myapplication.data.FridgeItem>>() {}.type
                    val items: List<com.example.myapplication.data.FridgeItem> = com.google.gson.Gson().fromJson(itemsJson, itemsType) ?: emptyList()
                    items.forEach { dao.insertItem(it) }
                }

                val shoppingRaw = data["shoppingItems"]
                if (shoppingRaw != null) {
                    val shopJson = com.google.gson.Gson().toJson(shoppingRaw)
                    val shopType = object : com.google.gson.reflect.TypeToken<List<com.example.myapplication.data.ShoppingItem>>() {}.type
                    val shopItems: List<com.example.myapplication.data.ShoppingItem> = com.google.gson.Gson().fromJson(shopJson, shopType) ?: emptyList()
                    shopItems.forEach { dao.insertShoppingItem(it) }
                }

                val corrRaw = data["learnedCorrections"]
                if (corrRaw != null) {
                    val corrJson = com.google.gson.Gson().toJson(corrRaw)
                    val corrType = object : com.google.gson.reflect.TypeToken<List<UserLearnedCorrection>>() {}.type
                    val corrs: List<UserLearnedCorrection> = com.google.gson.Gson().fromJson(corrJson, corrType) ?: emptyList()
                    corrs.forEach { dao.insertUserLearnedCorrection(it) }
                }

                withContext(Dispatchers.Main) {
                    onResult(true, null)
                }
            } catch (e: Exception) {
                android.util.Log.e("SettingsViewModel", "Import Error", e)
                withContext(Dispatchers.Main) {
                    onResult(false, e.localizedMessage)
                }
            }
        }
    }
}
