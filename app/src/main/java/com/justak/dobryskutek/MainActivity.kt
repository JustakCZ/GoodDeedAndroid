package com.dobryskutek

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
// NOVÝ IMPORT: Pro Modifier.background()
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme // NOVÝ IMPORT: Pro isSystemInDarkTheme()
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.draw.alpha
import androidx.compose.animation.slideIn
import androidx.compose.animation.slideOut

// --- Datové struktury a navigace ---

data class Deed(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val rewardEmoji: String = getRandomTreat()
)

sealed class Screen(val route: String, val titleId: String, val icon: ImageVector) {
    // titleId se používá jako klíč v AppStrings
    data object Today : Screen("today", "Today", Icons.Default.SelfImprovement)
    data object Stats : Screen("stats", "Stats", Icons.Default.Analytics)
    data object Calendar : Screen("calendar", "Calendar", Icons.Default.CalendarMonth)
    data object Settings : Screen("settings", "Settings", Icons.Default.Settings)

    val ordinal: Int
        get() = SCREENS.indexOf(this)
}

private val SCREENS = listOf(Screen.Today, Screen.Stats, Screen.Calendar, Screen.Settings)


// --- Sekce: Datové struktury a perzistence pro Motiv (Theme) ---

sealed class ThemeMode(val preferenceKey: String) {
    data object System : ThemeMode("system")
    data object Light : ThemeMode("light")
    data object Dark : ThemeMode("dark")
}

private const val PREFS_NAME = "GoodDeedsPrefs"
private const val THEME_KEY = "ThemePreference"

private fun loadThemePreference(context: Context): ThemeMode {
    val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    return when (prefs.getString(THEME_KEY, ThemeMode.System.preferenceKey)) {
        ThemeMode.Light.preferenceKey -> ThemeMode.Light
        ThemeMode.Dark.preferenceKey -> ThemeMode.Dark
        else -> ThemeMode.System
    }
}

private fun saveThemePreference(context: Context, mode: ThemeMode) {
    val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    prefs.edit().putString(THEME_KEY, mode.preferenceKey).apply()
}

// --- SEKCE: JAZYK A LOKALIZACE (NOVINKA) ---

sealed class AppLocale(val code: String, val displayName: String, val localeObject: Locale) {
    data object Czech : AppLocale("cs", "Čeština", Locale("cs", "CZ"))
    data object English : AppLocale("en", "English", Locale.ENGLISH)
}

private val SUPPORTED_LOCALES = listOf(AppLocale.Czech, AppLocale.English)
private const val LOCALE_KEY = "LocalePreference"

/** Načte uloženou preferenci jazyka, nebo se pokusí zjistit systémový jazyk (pokud je podporován), jinak defaultně Čeština. */
private fun loadLocalePreference(context: Context): AppLocale {
    val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val savedCode = prefs.getString(LOCALE_KEY, null)

    if (savedCode != null) {
        // Načtení uloženého
        return SUPPORTED_LOCALES.find { it.code == savedCode } ?: AppLocale.Czech
    }

    // První spuštění: Detekce systému
    // Používáme context.resources.configuration.locales, které funguje i bez extra config pro Activity
    val systemLocale = context.resources.configuration.locales[0]
    return when (systemLocale.language) {
        AppLocale.English.code -> AppLocale.English
        AppLocale.Czech.code -> AppLocale.Czech
        else -> AppLocale.Czech // Defaultní jazyk
    }
}

private fun saveLocalePreference(context: Context, locale: AppLocale) {
    val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    prefs.edit().putString(LOCALE_KEY, locale.code).apply()
}

// Mapování textových řetězců pro lokalizaci
private val AppStrings = mapOf(
    // Navigace
    "Today" to mapOf("cs" to "Dnes", "en" to "Today"),
    "Stats" to mapOf("cs" to "Statistika", "en" to "Statistics"),
    "Calendar" to mapOf("cs" to "Kalendář", "en" to "Calendar"),
    "Settings" to mapOf("cs" to "Nastavení", "en" to "Settings"),
    "AppName" to mapOf("cs" to "Dobrý Skutek", "en" to "Good Deed"),

    // Today Screen
    "DeedsTodayTitle" to mapOf("cs" to "Tvoje dnešní dobré skutky:", "en" to "Your good deeds today:"),
    "NoDeedsToday" to mapOf("cs" to "Ještě jsi dnes nezapsal/a žádný dobrý skutek.\nStiskni '+' a začni!", "en" to "You haven't recorded a good deed yet today.\nPress '+' to start!"),
    "AddDeedFAB" to mapOf("cs" to "Přidat skutek", "en" to "Add Deed"),
    "PrevDeed" to mapOf("cs" to "Předchozí skutek", "en" to "Previous deed"),
    "NextDeed" to mapOf("cs" to "Další skutek", "en" to "Next deed"),
    "DeleteDeed" to mapOf("cs" to "Odstranit skutek", "en" to "Delete deed"),

    // Add Deed Dialog
    "AddDeedDialogTitle" to mapOf("cs" to "Zapiš svůj dobrý skutek", "en" to "Record Your Good Deed"),
    "AddDeedDialogLabel" to mapOf("cs" to "Co dobrého jsi dnes udělal/a?", "en" to "What good thing did you do today?"),
    "Save" to mapOf("cs" to "Uložit", "en" to "Save"),
    "Cancel" to mapOf("cs" to "Zrušit", "en" to "Cancel"),

    // Reward Dialog
    "RewardTitle" to mapOf("cs" to "Gratuluji! Získal/a jsi malou odměnu!", "en" to "Congratulations! You earned a small treat!"),
    "Great" to mapOf("cs" to "Super!", "en" to "Great!"),
    "Close" to mapOf("cs" to "Zavřít", "en" to "Close"),

    // Stats Screen
    "TotalDeeds" to mapOf("cs" to "Celkový počet dobrých skutků", "en" to "Total number of good deeds"),
    "WeeklyTitle" to mapOf("cs" to "Skutky za poslední týden", "en" to "Deeds over the last week"),
    "FrequentTitle" to mapOf("cs" to "Nejčastější dobré skutky", "en" to "Most frequent good deeds"),
    "NoStatsYet" to mapOf("cs" to "Začni zapisovat, aby se statistiky zobrazily.", "en" to "Start recording deeds to see statistics."),

    // Calendar Screen
    "DayDeedsTitlePrefix" to mapOf("cs" to "Skutky dne: ", "en" to "Deeds for: "),
    "NoDeedsOnDay" to mapOf("cs" to "V tento den nebyly zapsány žádné dobré skutky.", "en" to "No good deeds were recorded on this day."),

    // Settings Screen - Themes
    "SettingsTitle" to mapOf("cs" to "Nastavení", "en" to "Settings"),
    "AppearanceTitle" to mapOf("cs" to "Vzhled aplikace", "en" to "App Appearance"),
    "ThemeSystem" to mapOf("cs" to "Automaticky dle systému", "en" to "Automatic (System)"),
    "ThemeManual" to mapOf("cs" to "Ruční výběr motivu", "en" to "Manual Theme Selection"),
    "ThemeLight" to mapOf("cs" to "Světlý", "en" to "Light"),
    "ThemeDark" to mapOf("cs" to "Tmavý", "en" to "Dark"),

    // Settings Screen - Language (NOVINKA)
    "LanguageTitle" to mapOf("cs" to "Jazyk aplikace", "en" to "App Language"),

    // Settings Screen - Data
    "DataMgmtTitle" to mapOf("cs" to "Správa dat", "en" to "Data Management"),
    "DeleteHistoryButton" to mapOf("cs" to "Smazat veškerou historii", "en" to "Delete All History"),
    "ConfirmDeleteTitle" to mapOf("cs" to "Potvrzení smazání dat", "en" to "Confirm Data Deletion"),
    "ConfirmDeleteText" to mapOf("cs" to "Opravdu chcete smazat veškerou historii dobrých skutků? Tato akce je nevratná.", "en" to "Are you sure you want to delete all good deed history? This action is irreversible."),
    "Delete" to mapOf("cs" to "Smazat", "en" to "Delete"),
)

/**
 * Získá lokalizovaný řetězec na základě ID a aktuálního AppLocale.
 */
@Composable
fun stringResource(id: String, locale: AppLocale = LocalAppLocale.current): String {
    val langCode = locale.code
    // Zkusí najít překlad pro aktuální jazyk, jinak se vrátí k ID (nebo defaultnímu jazyku - zde CS)
    return AppStrings[id]?.get(langCode) ?: AppStrings[id]?.get("cs") ?: id
}

// CompositionLocal pro předání aktuálního jazyka do celého Composable stromu
val LocalAppLocale = compositionLocalOf<AppLocale> { error("Locale not provided") }


// --- Konstanty a nástroje (Aktualizováno pro lokalizaci) ---

private const val DEEDS_KEY = "DeedsHistoryV2"
private val TREAT_EMOJIS = listOf("🍩", "🍪", "🍕", "🍔", "🍦", "🍰", "🍫", "🍬", "☕", "🍎", "🥝", "🍉", "🍇", "🌮", "🍣")

// Názvy dnů v týdnu pro kalendářní mřížku
private fun getLocalizedDayNames(locale: AppLocale): List<String> {
    return when (locale) {
        AppLocale.Czech -> listOf("Po", "Út", "St", "Čt", "Pá", "So", "Ne")
        AppLocale.English -> listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su")
    }
}

private fun getTodayDateString(): String = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

/** Získá krátký název dne v týdnu pro statistiky. */
private fun getDayOfWeek(dateString: String, locale: AppLocale): String {
    val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).parse(dateString) ?: return ""
    val calendar = Calendar.getInstance().apply { time = date }
    val dayIndex = (calendar.get(Calendar.DAY_OF_WEEK) + 5) % 7 // 0=Po, 6=Ne
    return getLocalizedDayNames(locale)[dayIndex]
}

/** Získá dlouhé datum (např. pondělí, 1. ledna 2025 nebo Monday, January 1, 2025). */
private fun getLocalizedDate(dateString: String, locale: AppLocale): String {
    val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).parse(dateString) ?: return ""
    return SimpleDateFormat("EEEE, d. MMMM yyyy", locale.localeObject).format(date)
}

/** Získá měsíc a rok (např. Leden 2025 nebo January 2025). */
private fun getLocalizedMonthYear(calendar: Calendar, locale: AppLocale): String {
    val month = SimpleDateFormat("MMMM", locale.localeObject).format(calendar.time)
    val year = SimpleDateFormat("yyyy", Locale.getDefault()).format(calendar.time)
    return "${month.replaceFirstChar { it.uppercase(locale.localeObject) }} $year"
}

private fun getRandomTreat(): String = TREAT_EMOJIS[Random.nextInt(TREAT_EMOJIS.size)]

// --- Logika Perzistence (Deeds) ---

private fun loadDeedHistory(context: Context): Map<String, List<Deed>> {
    val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val json = prefs.getString(DEEDS_KEY, "{}")
    val type = object : TypeToken<Map<String, List<Deed>>>() {}.type
    return Gson().fromJson(json, type) ?: emptyMap()
}

private fun saveDeedHistory(context: Context, history: Map<String, List<Deed>>) {
    val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val json = Gson().toJson(history)
    prefs.edit().putString(DEEDS_KEY, json).apply()
}

private fun addDeedToHistory(
    context: Context,
    history: Map<String, List<Deed>>,
    deedText: String
): Pair<Map<String, List<Deed>>, String> {
    val date = getTodayDateString()
    val reward = getRandomTreat()
    val newDeed = Deed(text = deedText.trim(), rewardEmoji = reward)
    val currentDeeds = history[date] ?: emptyList()
    val newDeeds = currentDeeds + newDeed

    val newHistory = history.toMutableMap()
    newHistory[date] = newDeeds
    saveDeedHistory(context, newHistory)
    return Pair(newHistory, reward)
}

private fun removeDeedFromHistory(
    context: Context,
    history: Map<String, List<Deed>>,
    date: String,
    deedId: String
): Map<String, List<Deed>> {
    val newHistory = history.toMutableMap()
    val currentDeeds = history[date] ?: return history

    val updatedDeeds = currentDeeds.filter { it.id != deedId }

    if (updatedDeeds.isEmpty()) {
        newHistory.remove(date)
    } else {
        newHistory[date] = updatedDeeds
    }

    saveDeedHistory(context, newHistory)
    return newHistory
}

// --- Statistika Nástroje ---

fun normalizeDeedText(text: String): String {
    return text.lowercase(Locale.ROOT)
        .replace(Regex("[^a-zA-Z0-9ěščřžýáíéóúůĚŠČŘŽÝÁÍÉÓÚŮ\\s]"), "")
        .replace(Regex("\\s+"), " ")
        .trim()
}

fun getLast7DaysStats(history: Map<String, List<Deed>>): Map<String, Int> {
    val stats = mutableMapOf<String, Int>()
    val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    val calendar = Calendar.getInstance()

    repeat(7) { i ->
        val dateString = dateFormat.format(calendar.time)
        stats[dateString] = history[dateString]?.size ?: 0
        calendar.add(Calendar.DAY_OF_YEAR, -1)
    }
    return stats.toSortedMap()
}


// --- Hlavní aktivita a Téma ---

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            // Správa motivu
            val initialTheme = loadThemePreference(this)
            var themeMode by remember { mutableStateOf(initialTheme) }

            // Správa jazyka (NOVINKA)
            val initialLocale = loadLocalePreference(this)
            var currentLocale by remember { mutableStateOf(initialLocale) }

            val onThemeChange: (ThemeMode) -> Unit = { newMode ->
                saveThemePreference(this, newMode)
                themeMode = newMode
            }

            val onLocaleChange: (AppLocale) -> Unit = { newLocale ->
                saveLocalePreference(this, newLocale)
                currentLocale = newLocale
            }

            AppTheme(themeMode = themeMode) {
                // Poskytujeme aktuální jazyk pro všechny Composable
                CompositionLocalProvider(LocalAppLocale provides currentLocale) {
                    MainAppLayout(
                        currentThemeMode = themeMode,
                        onThemeModeChange = onThemeChange,
                        currentLocale = currentLocale, // Předáváme aktuální jazyk
                        onLocaleChange = onLocaleChange // Předáváme callback pro změnu jazyka
                    )
                }
            }
        }
    }
}

@Composable
fun AppTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit
) {
    val isDarkSystem = isSystemInDarkTheme()

    val useDarkTheme = when (themeMode) {
        ThemeMode.System -> isDarkSystem
        ThemeMode.Dark -> true
        ThemeMode.Light -> false
    }

    // Barevné schémata (stejné jako předtím)
    val lightColorScheme = lightColorScheme(
        primary = Color(0xFF6750A4),
        primaryContainer = Color(0xFFF2E7FF),
        secondary = Color(0xFF625B71),
        secondaryContainer = Color(0xFFD4C9E7),
        tertiary = Color(0xFF815260),
        background = Color(0xFFF2E7FF),
        surface = Color(0xFFFEF7FF),
        onPrimaryContainer = Color(0xFF21005D),
        onSecondaryContainer = Color(0xFF1E192B),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002)
    )

    val darkColorScheme = darkColorScheme(
        primary = Color(0xFFD0BCFF),
        primaryContainer = Color(0xFF4F378A),
        secondary = Color(0xFFCCC2DC),
        secondaryContainer = Color(0xFF4A4458),
        tertiary = Color(0xFFF0B6C7),
        background = Color(0xFF1C1B1F),
        surface = Color(0xFF26242B), // Lehká odlišnost od pozadí 1C1B1F
        onPrimary = Color(0xFF381E72),
        onPrimaryContainer = Color(0xFFEADDFF),
        onSecondary = Color(0xFF332D41),
        onSecondaryContainer = Color(0xFFE8DEF8),
        onTertiary = Color(0xFF4D2533),
        onTertiaryContainer = Color(0xFFFFD9E2),
        onBackground = Color(0xFFE6E1E5),
        onSurface = Color(0xFFE6E1E5),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6)
    )

    val colorScheme = if (useDarkTheme) darkColorScheme else lightColorScheme

    val baseTypography = Typography()
    val sansSerif = FontFamily.SansSerif

    val typography = Typography(
        displayLarge = baseTypography.displayLarge.copy(fontFamily = sansSerif),
        displayMedium = baseTypography.displayMedium.copy(fontFamily = sansSerif),
        displaySmall = baseTypography.displaySmall.copy(fontFamily = sansSerif),
        headlineLarge = baseTypography.headlineLarge.copy(fontFamily = sansSerif),
        headlineMedium = baseTypography.headlineMedium.copy(fontFamily = sansSerif),
        headlineSmall = baseTypography.headlineSmall.copy(fontFamily = sansSerif),
        titleLarge = baseTypography.titleLarge.copy(fontFamily = sansSerif),
        titleMedium = baseTypography.titleMedium.copy(fontFamily = sansSerif),
        titleSmall = baseTypography.titleSmall.copy(fontFamily = sansSerif),
        bodyLarge = baseTypography.bodyLarge.copy(fontFamily = sansSerif),
        bodyMedium = baseTypography.bodyMedium.copy(fontFamily = sansSerif),
        bodySmall = baseTypography.bodySmall.copy(fontFamily = sansSerif),
        labelLarge = baseTypography.labelLarge.copy(fontFamily = sansSerif),
        labelMedium = baseTypography.labelMedium.copy(fontFamily = sansSerif),
        labelSmall = baseTypography.labelSmall.copy(fontFamily = sansSerif)
    )

    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography,
        content = content
    )
}

// --- Hlavní Rozvržení a Navigace ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAppLayout(
    currentThemeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    currentLocale: AppLocale, // Přidáno
    onLocaleChange: (AppLocale) -> Unit // Přidáno
) {
    val context = LocalContext.current
    var currentScreen by remember { mutableStateOf<Screen>(Screen.Today) }
    var deedHistory by remember { mutableStateOf(loadDeedHistory(context)) }
    var showRewardDialog by remember { mutableStateOf(false) }
    var lastRewardEmoji by remember { mutableStateOf("") }

    val locale = LocalAppLocale.current // Získá aktuální jazyk

    val onDeedAdded: (String) -> Unit = { text ->
        val (newHistory, reward) = addDeedToHistory(context, deedHistory, text)
        deedHistory = newHistory
        lastRewardEmoji = reward
        showRewardDialog = true
    }

    val onHistoryUpdate: (Map<String, List<Deed>>) -> Unit = { newHistory ->
        deedHistory = newHistory
    }

    Scaffold(
        bottomBar = {
            GoodDeedNavigationBar(
                currentScreen = currentScreen,
                onScreenSelected = { currentScreen = it }
            )
        },
        floatingActionButton = {
            // *** ZMĚNA ZDE: Animace pro FAB ***
            AnimatedVisibility(
                visible = currentScreen == Screen.Today,
                enter = fadeIn(tween(300)) + slideInVertically(initialOffsetY = { it / 2 }),
                exit = fadeOut(tween(300)) + slideOutVertically(targetOffsetY = { it / 2 })
            ) {
                AddDeedFAB(onDeedAdded = onDeedAdded)
            }
        },
        floatingActionButtonPosition = FabPosition.End
    ) { paddingValues ->

        Column(
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            // --- Lokalizovaná Hlavička ---
            Text(
                text = stringResource("AppName", locale),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp)
            )
            // --- Konec Hlavičky ---

            // Obsah obrazovky vyplní zbytek prostoru
            Box(
                modifier = Modifier.fillMaxSize()
            ) {
                AnimatedContent(
                    targetState = currentScreen,
                    transitionSpec = {
                        val direction = if (targetState.ordinal > initialState.ordinal) 1 else -1
                        (slideInHorizontally(initialOffsetX = { fullWidth: Int -> fullWidth * direction }, animationSpec = tween(400)) + fadeIn(tween(400)))
                            .togetherWith(slideOutHorizontally(targetOffsetX = { fullWidth: Int -> -fullWidth * direction }, animationSpec = tween(400)) + fadeOut(tween(400)))
                    },
                    modifier = Modifier.fillMaxSize()
                ) { targetScreen ->
                    when (targetScreen) {
                        Screen.Today -> TodayScreen(deedHistory, onHistoryUpdate)
                        Screen.Stats -> StatsScreen(deedHistory)
                        Screen.Calendar -> CalendarScreen(deedHistory)
                        Screen.Settings -> SettingsScreen(
                            onHistoryUpdate = onHistoryUpdate,
                            currentThemeMode = currentThemeMode,
                            onThemeModeChange = onThemeModeChange,
                            currentLocale = currentLocale, // Předáváme aktuální jazyk
                            onLocaleChange = onLocaleChange // Předáváme callback pro změnu jazyka
                        )
                    }
                }
            }
        }
    }

    if (showRewardDialog) {
        RewardDialog(
            rewardEmoji = lastRewardEmoji,
            onDismiss = { showRewardDialog = false }
        )
    }
}

// --- Dialog pro Odměnu (Reward Dialog) ---
@Composable
fun RewardDialog(rewardEmoji: String, onDismiss: () -> Unit) {
    val locale = LocalAppLocale.current
    Dialog(onDismissRequest = onDismiss) {
        // *** ZMĚNA ZDE: Animace pro dialog ***
        val scale = remember { Animatable(0.5f) }
        LaunchedEffect(Unit) {
            scale.animateTo(1f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                },
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = rewardEmoji,
                    fontSize = 100.sp,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = stringResource("RewardTitle", locale),
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)
                ) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = stringResource("Close", locale),
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource("Great", locale))
                }
            }
        }
    }
}

// --- Navigační lišta (Navigation Bar) ---
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoodDeedNavigationBar(currentScreen: Screen, onScreenSelected: (Screen) -> Unit) {
    val locale = LocalAppLocale.current
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        SCREENS.forEach { screen ->
            val isSelected = currentScreen == screen
            NavigationBarItem(
                icon = {
                    // *** ZMĚNA ZDE: Animace pro ikony při výběru (implicitní animace) ***
                    Icon(
                        imageVector = screen.icon,
                        contentDescription = stringResource(screen.titleId, locale),
                        modifier = Modifier.size(24.dp)
                    )
                },
                label = { Text(stringResource(screen.titleId, locale)) },
                selected = isSelected,
                onClick = { onScreenSelected(screen) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    selectedTextColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer // Přidána barva indikátoru
                )
            )
        }
    }
}

// --- FAB (Floating Action Button) ---
@Composable
fun AddDeedFAB(onDeedAdded: (String) -> Unit) {
    val locale = LocalAppLocale.current
    var showDialog by remember { mutableStateOf(false) }

    FloatingActionButton(
        onClick = { showDialog = true },
        containerColor = MaterialTheme.colorScheme.tertiary,
        contentColor = MaterialTheme.colorScheme.onTertiary
    ) {
        Icon(Icons.Filled.Add, contentDescription = stringResource("AddDeedFAB", locale))
    }

    if (showDialog) {
        AddDeedDialog(
            onDismiss = { showDialog = false },
            onSave = { deedText ->
                onDeedAdded(deedText)
                showDialog = false
            }
        )
    }
}

// --- Dialog pro přidání skutku (Add Deed Dialog) ---
@Composable
fun AddDeedDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val locale = LocalAppLocale.current
    var text by remember { mutableStateOf("") }

    // *** ZMĚNA ZDE: Použití defaultního AlertDialog, který má Material 3 animace ***
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource("AddDeedDialogTitle", locale)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(stringResource("AddDeedDialogLabel", locale)) },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(onClick = { onSave(text) }, enabled = text.isNotBlank()) {
                Text(stringResource("Save", locale))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource("Cancel", locale))
            }
        },
        containerColor = MaterialTheme.colorScheme.surface
    )
}

// --- Obrazovka Dnes (TodayScreen) ---
@Composable
fun TodayScreen(
    deedHistory: Map<String, List<Deed>>,
    onHistoryUpdate: (Map<String, List<Deed>>) -> Unit
) {
    val locale = LocalAppLocale.current
    val context = LocalContext.current
    val today = getTodayDateString()
    val deedsToday = deedHistory[today] ?: emptyList()

    var currentDeedIndex by remember { mutableStateOf(0) }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(deedsToday.size) {
        if (deedsToday.isNotEmpty() && currentDeedIndex >= deedsToday.size) {
            currentDeedIndex = deedsToday.size - 1
        } else if (deedsToday.isEmpty()) {
            currentDeedIndex = 0
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource("DeedsTodayTitle", locale),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(bottom = 16.dp)
        )

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer
            )
        ) {
            if (deedsToday.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource("NoDeedsToday", locale),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f)
                    )
                }
            } else {
                Box(modifier = Modifier.fillMaxSize()) {

                    val currentDeed = deedsToday[currentDeedIndex]

                    val swipeOffset = remember { Animatable(0f) }
                    val isDismissed = remember { mutableStateOf(false) }

                    val screenWidth = LocalContext.current.resources.displayMetrics.widthPixels
                    val dismissThreshold = screenWidth * 0.3f
                    val fullWidth = screenWidth.toFloat()

                    val secondaryContainerColor = MaterialTheme.colorScheme.secondaryContainer
                    val redColor = MaterialTheme.colorScheme.error

                    val backgroundColor by derivedStateOf {
                        val fraction = (swipeOffset.value.coerceAtMost(0f) / -dismissThreshold).coerceIn(0f, 1f)
                        if (fraction == 0f) Color.Transparent else {
                            lerp(secondaryContainerColor, redColor, fraction)
                        }
                    }

                    val rotationZ by derivedStateOf {
                        val fraction = (swipeOffset.value / fullWidth).coerceIn(-1f, 0f)
                        fraction * 5f
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(backgroundColor, RoundedCornerShape(16.dp))
                            .align(Alignment.CenterEnd)
                            .padding(end = 24.dp),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        if (swipeOffset.value <= -dismissThreshold * 0.8f) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = stringResource("DeleteDeed", locale),
                                tint = MaterialTheme.colorScheme.onError,
                                modifier = Modifier.size(48.dp)
                            )
                        }
                    }

                    // *** ZMĚNA ZDE: Plynulejší přechod karet (deedů) ***
                    AnimatedContent(
                        targetState = currentDeed,
                        transitionSpec = {
                            val isNext = targetState.timestamp > initialState.timestamp
                            val verticalAnimation = slideInVertically(
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                initialOffsetY = { height: Int -> if (isNext) height else -height }
                            ) + fadeIn(tween(300))

                            val verticalExit = slideOutVertically(
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                targetOffsetY = { height: Int -> if (isNext) -height else height }
                            ) + fadeOut(tween(300))

                            verticalAnimation togetherWith verticalExit
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .offset { IntOffset(swipeOffset.value.roundToInt(), 0) }
                            .graphicsLayer(
                                rotationZ = rotationZ,
                                transformOrigin = TransformOrigin(0.5f, 1f)
                            )
                            .pointerInput(currentDeed.id) {
                                detectHorizontalDragGestures(
                                    onDragEnd = {
                                        coroutineScope.launch {
                                            if (swipeOffset.value <= -dismissThreshold) {
                                                isDismissed.value = true
                                                swipeOffset.animateTo(-fullWidth, animationSpec = tween(300))

                                                val newHistory = removeDeedFromHistory(context, deedHistory, today, currentDeed.id)
                                                onHistoryUpdate(newHistory)
                                                if (currentDeedIndex > 0) currentDeedIndex--

                                                swipeOffset.snapTo(0f)
                                                isDismissed.value = false

                                            } else {
                                                swipeOffset.animateTo(0f, animationSpec = spring(stiffness = Spring.StiffnessLow))
                                            }
                                        }
                                    },
                                    onHorizontalDrag = { change, dragAmount ->
                                        coroutineScope.launch {
                                            if (dragAmount < 0 || swipeOffset.value < 0) {
                                                change.consume()
                                                swipeOffset.snapTo((swipeOffset.value + dragAmount).coerceAtMost(0f))
                                            }
                                        }
                                    }
                                )
                            }
                    ) { deed ->
                        DeedPagerItem(
                            deed = deed,
                            onRemove = {}
                        )
                    }

                    // --- Navigační tlačítka ---

                    if (currentDeedIndex > 0) {
                        IconButton(
                            onClick = { currentDeedIndex-- },
                            modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp)
                        ) {
                            Icon(Icons.Default.KeyboardArrowUp, contentDescription = stringResource("PrevDeed", locale))
                        }
                    }

                    if (currentDeedIndex < deedsToday.size - 1) {
                        IconButton(
                            onClick = { currentDeedIndex++ },
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)
                        ) {
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = stringResource("NextDeed", locale))
                        }
                    }
                }
            }
        }
    }
}

// Komponenta pro zobrazení jednoho skutku v Pageru
@Composable
fun DeedPagerItem(deed: Deed, onRemove: () -> Unit) {
    var textFontSize by remember { mutableStateOf(48f) }
    val maxLines = 10

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = deed.text,
            style = MaterialTheme.typography.headlineLarge.copy(
                fontSize = textFontSize.sp,
                fontWeight = FontWeight.ExtraBold,
                lineHeight = textFontSize.sp * 1.1f
            ),
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            maxLines = maxLines,
            onTextLayout = { textLayoutResult ->
                if (textLayoutResult.didOverflowHeight && textFontSize > 18f) {
                    textFontSize = max(18f, textFontSize * 0.95f)
                }
            },
            modifier = Modifier.fillMaxWidth().wrapContentHeight(Alignment.CenterVertically)
        )

        Text(
            text = deed.rewardEmoji,
            fontSize = 24.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 16.dp)
        )
    }
}


// --- Obrazovka Statistika (StatsScreen) ---

@Composable
fun StatsScreen(deedHistory: Map<String, List<Deed>>) {
    val locale = LocalAppLocale.current
    val totalDeeds = deedHistory.values.flatten().size
    val weeklyStats = remember(deedHistory) { getLast7DaysStats(deedHistory) }
    val frequentDeeds = remember(deedHistory) { getFrequentDeeds(deedHistory) }

    // *** ZMĚNA ZDE: Trigger pro animaci prvků, když se obrazovka stane viditelnou ***
    // Pomocí LaunchedEffect v StatsScreen zajistíme spuštění animace při vstupu na obrazovku
    val coroutineScope = rememberCoroutineScope()
    val animationTrigger = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        animationTrigger.animateTo(1f, animationSpec = tween(durationMillis = 500))
    }

    val animatedAlpha = animateFloatAsState(targetValue = if (totalDeeds > 0) 1f else 0.5f, label = "totalDeedsAlpha")

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp).background(MaterialTheme.colorScheme.background),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        // *** ZMĚNA ZDE: Animace pro plynulý čítač skutků ***
                        text = (totalDeeds * animationTrigger.value).roundToInt().toString(),
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = 110.sp,
                        ),
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource("TotalDeeds", locale),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }

        item {
            Column {
                Text(
                    text = stringResource("WeeklyTitle", locale),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 12.dp),
                    color = MaterialTheme.colorScheme.onBackground
                )
                // Předáváme trigger pro animaci
                WeeklyBarChart(weeklyStats, locale, animationTrigger.value)
            }
        }

        item {
            Column {
                Text(
                    text = stringResource("FrequentTitle", locale),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 12.dp),
                    color = MaterialTheme.colorScheme.onBackground
                )
                FrequentDeedsList(frequentDeeds, locale)
            }
        }
    }
}

fun getFrequentDeeds(history: Map<String, List<Deed>>): List<Pair<String, Int>> {
    val allDeedTexts = history.values.flatten().map { it.text }

    val frequencyMap = allDeedTexts
        .map { normalizeDeedText(it) }
        .filter { it.length > 5 }
        .groupingBy { it }
        .eachCount()

    return frequencyMap.entries
        .sortedByDescending { it.value }
        .take(5)
        .map { Pair(it.key.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }, it.value) }
}

@Composable
fun WeeklyBarChart(weeklyStats: Map<String, Int>, locale: AppLocale, animationProgress: Float) {
    val dates = weeklyStats.keys.toList()
    val counts = weeklyStats.values.toList()
    val maxCount = counts.maxOrNull()?.coerceAtLeast(1) ?: 1 // Ensures maxCount is at least 1

    val primaryColor = MaterialTheme.colorScheme.primary
    val highlightColor = MaterialTheme.colorScheme.tertiary

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.Bottom
        ) {
            counts.forEachIndexed { index, count ->
                val isMax = count == maxCount && count > 0
                val barColor = if (isMax) highlightColor else primaryColor

                // *** ZMĚNA ZDE: Animace výšky sloupců grafu ***
                val targetHeightRatio = count.toFloat() / maxCount
                val animatedHeightRatio = targetHeightRatio * animationProgress

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Canvas(
                        modifier = Modifier
                            .weight(1f)
                            .width(32.dp)
                            .padding(bottom = 4.dp)
                    ) {
                        val canvasHeight = size.height
                        // Použijeme animovanou výšku
                        val barHeight = canvasHeight * animatedHeightRatio
                        val barWidth = size.width
                        val cornerRadius = CornerRadius(barWidth / 3, barWidth / 3)

                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(0f, canvasHeight - barHeight),
                            size = Size(barWidth, barHeight),
                            cornerRadius = cornerRadius
                        )
                    }

                    // *** ZMĚNA ZDE: Animace pro plynulý čítač hodnot ***
                    val animatedCount = (count * animationProgress).roundToInt()

                    Text(
                        text = animatedCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = getDayOfWeek(dates[index], locale),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
fun FrequentDeedsList(frequentDeeds: List<Pair<String, Int>>, locale: AppLocale) {
    // Pro jednoduchost neanimujeme list, ale využijeme implicitní animaci Card
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (frequentDeeds.isEmpty()) {
            Text(stringResource("NoStatsYet", locale), color = MaterialTheme.colorScheme.onBackground)
        } else {
            frequentDeeds.forEachIndexed { index, (deedText, count) ->
                ListItem(
                    headlineContent = { Text(deedText) },
                    trailingContent = {
                        Text(
                            text = count.toString(),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    },
                    modifier = Modifier.background(
                        MaterialTheme.colorScheme.surface,
                        RoundedCornerShape(12.dp)
                    )
                )
            }
        }
    }
}

// --- Obrazovka Kalendář (CalendarScreen) ---
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(deedHistory: Map<String, List<Deed>>) {
    val locale = LocalAppLocale.current
    val currentCalendar = remember { mutableStateOf(Calendar.getInstance()) }
    val calendar = currentCalendar.value

    val maxDaysInMonth = remember(calendar.timeInMillis) { calendar.getActualMaximum(Calendar.DAY_OF_MONTH) }

    val firstDayOfMonthCalendar = remember(calendar.timeInMillis) {
        calendar.clone() as Calendar
    }.apply { set(Calendar.DAY_OF_MONTH, 1) }

    val firstDayOfWeek = firstDayOfMonthCalendar.get(Calendar.DAY_OF_WEEK)
    // Převod z amerického týdne (Neděle=1, Pondělí=2) na evropský (Pondělí=0, Neděle=6)
    val startDayOffset = (firstDayOfWeek + 5) % 7

    val currentMonthYearString = remember(calendar.timeInMillis, locale) {
        getLocalizedMonthYear(calendar, locale)
    }

    val todayDateString = getTodayDateString()
    val localizedDayNames = getLocalizedDayNames(locale)

    var selectedDate by remember { mutableStateOf<String?>(null) }
    var showDeedsDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp).background(MaterialTheme.colorScheme.background)) {

        Text(
            text = currentMonthYearString,
            style = MaterialTheme.typography.headlineLarge.copy(fontSize = 32.sp),
            fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(bottom = 12.dp).align(Alignment.CenterHorizontally)
        )

        Row(modifier = Modifier.fillMaxWidth()) {
            localizedDayNames.forEach { day ->
                Text(
                    text = day,
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        Column(modifier = Modifier.fillMaxWidth()) {

            (0..5).forEach { weekIndex ->

                val daysInGrid = startDayOffset + maxDaysInMonth
                if (weekIndex * 7 >= daysInGrid && weekIndex > 0) return@forEach

                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    (0 until 7).forEach { dayInWeek ->

                        val slotIndex = weekIndex * 7 + dayInWeek
                        val dayOfMonth = slotIndex - startDayOffset + 1

                        if (dayOfMonth in 1..maxDaysInMonth) {

                            val dayCalendar = firstDayOfMonthCalendar.clone() as Calendar
                            dayCalendar.set(Calendar.DAY_OF_MONTH, dayOfMonth)
                            val dateString = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(dayCalendar.time)

                            val deeds = deedHistory[dateString] ?: emptyList()
                            val hasDeeds = deeds.isNotEmpty()
                            val isToday = dateString == todayDateString

                            // *** ZMĚNA ZDE: Předáme index pro zpožděnou animaci ***
                            CalendarDayCell(
                                dayOfMonth = dayOfMonth,
                                hasDeeds = hasDeeds,
                                deedsCount = deeds.size,
                                isToday = isToday,
                                onSelect = {
                                    selectedDate = dateString
                                    showDeedsDialog = true
                                },
                                animationDelay = slotIndex * 50 // Každá karta se objeví s malým zpožděním
                            )

                        } else {
                            Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                        }
                    }
                }
            }
        }
    }

    if (showDeedsDialog && selectedDate != null) {
        val deeds = deedHistory[selectedDate!!] ?: emptyList()
        DeedsByDayDialog(
            dateString = selectedDate!!,
            deeds = deeds,
            onDismiss = { showDeedsDialog = false },
            locale = locale
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RowScope.CalendarDayCell(
    dayOfMonth: Int,
    hasDeeds: Boolean,
    deedsCount: Int,
    isToday: Boolean,
    onSelect: () -> Unit,
    animationDelay: Int // Nový parametr
) {

    // *** ZMĚNA ZDE: Animace pro Card ***
    val scale = remember { Animatable(0.8f) }
    val alpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        launch {
            scale.animateTo(1f, animationSpec = tween(durationMillis = 500, delayMillis = animationDelay, easing = FastOutSlowInEasing))
        }
        launch {
            alpha.animateTo(1f, animationSpec = tween(durationMillis = 300, delayMillis = animationDelay))
        }
    }

    Card(
        onClick = onSelect,
        modifier = Modifier
            .weight(1f)
            .aspectRatio(1f)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                this.alpha = alpha.value
            },
        colors = CardDefaults.cardColors(
            containerColor = when {
                isToday -> MaterialTheme.colorScheme.tertiaryContainer
                hasDeeds -> MaterialTheme.colorScheme.secondaryContainer
                else -> MaterialTheme.colorScheme.surface
            },
            contentColor = when {
                isToday -> MaterialTheme.colorScheme.onTertiaryContainer
                hasDeeds -> MaterialTheme.colorScheme.onSecondaryContainer
                else -> MaterialTheme.colorScheme.onSurface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly
        ) {
            Text(
                text = dayOfMonth.toString(),
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
            if (hasDeeds) {
                Text(
                    text = deedsCount.toString(),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                )
            } else if (!isToday) {
                Spacer(Modifier.size(12.dp))
            }
        }
    }
}

// --- Nová komponenta: Dialog pro zobrazení skutků z vybraného dne ---
@Composable
fun DeedsByDayDialog(dateString: String, deeds: List<Deed>, onDismiss: () -> Unit, locale: AppLocale) {
    val displayDate = getLocalizedDate(dateString, locale)

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.8f),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                Text(
                    text = stringResource("DayDeedsTitlePrefix", locale) + displayDate,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                if (deeds.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Text(stringResource("NoDeedsOnDay", locale), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(deeds) { deed ->
                            Card(
                                // *** ZMĚNA ZDE: Implicitní animace pro karty v listu (efekt stisknutí) ***
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp).fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = deed.rewardEmoji,
                                        fontSize = 24.sp,
                                        modifier = Modifier.padding(end = 12.dp)
                                    )
                                    Text(
                                        text = deed.text,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary)
                ) {
                    Text(stringResource("Close", locale))
                }
            }
        }
    }
}


// --- Obrazovka Nastavení (SettingsScreen) ---
@Composable
fun SettingsScreen(
    onHistoryUpdate: (Map<String, List<Deed>>) -> Unit,
    currentThemeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    currentLocale: AppLocale, // Přidáno
    onLocaleChange: (AppLocale) -> Unit // Přidáno
) {
    val context = LocalContext.current
    var showConfirmDialog by remember { mutableStateOf(false) }
    val locale = LocalAppLocale.current

    val isAuto = currentThemeMode == ThemeMode.System
    val isLight = currentThemeMode == ThemeMode.Light
    val isDark = currentThemeMode == ThemeMode.Dark

    Column(modifier = Modifier.fillMaxSize().padding(16.dp).background(MaterialTheme.colorScheme.background)) {
        Text(
            text = stringResource("SettingsTitle", locale),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 20.dp)
        )

        // --- SEKCE: Volba Motivů ---
        Card(
            modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource("AppearanceTitle", locale),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(16.dp))

                // 1. Přepínač Auto/Systém
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource("ThemeSystem", locale), style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = isAuto,
                        onCheckedChange = { isChecked ->
                            onThemeModeChange(if (isChecked) ThemeMode.System else ThemeMode.Light)
                        }
                    )
                }

                Divider(Modifier.padding(vertical = 12.dp))

                // 2. Ruční výbě
                val manualControlsModifier = if (isAuto) {
                    // Pokud je Auto zapnuto, zneprůhledníme a zablokujeme klikání
                    Modifier.alpha(0.5f).pointerInput(Unit) {}
                } else {
                    Modifier
                }

                Column(modifier = manualControlsModifier) {
                    Text(
                        stringResource("ThemeManual", locale),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(bottom = 8.dp),
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Light
                        ThemeRadioButton(
                            label = stringResource("ThemeLight", locale),
                            selected = isLight,
                            onClick = { onThemeModeChange(ThemeMode.Light) },
                            enabled = !isAuto,
                            modifier = Modifier.weight(1f)
                        )
                        // Dark
                        ThemeRadioButton(
                            label = stringResource("ThemeDark", locale),
                            selected = isDark,
                            onClick = { onThemeModeChange(ThemeMode.Dark) },
                            enabled = !isAuto,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // --- SEKCE: Jazyk aplikace (NOVINKA) ---
        Card(
            modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource("LanguageTitle", locale),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SUPPORTED_LOCALES.forEach { appLocale ->
                        ThemeRadioButton(
                            label = appLocale.displayName,
                            selected = currentLocale == appLocale,
                            onClick = { onLocaleChange(appLocale) },
                            enabled = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }


        // --- SEKCE: Správa dat ---
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource("DataMgmtTitle", locale),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { showConfirmDialog = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource("DeleteHistoryButton", locale))
                }
            }
        }
    }

    if (showConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            title = { Text(stringResource("ConfirmDeleteTitle", locale)) },
            text = { Text(stringResource("ConfirmDeleteText", locale)) },
            confirmButton = {
                Button(
                    onClick = {
                        saveDeedHistory(context, emptyMap())
                        onHistoryUpdate(emptyMap())
                        showConfirmDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource("Delete", locale))
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text(stringResource("Cancel", locale))
                }
            },
            containerColor = MaterialTheme.colorScheme.surface
        )
    }
}

// Pomocná komponenta pro stylizovaný výběr motivu/jazyka (Radio Button Card)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeRadioButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    OutlinedCard(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.outlinedCardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
            contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
            // Barvy pro stav disabled (zešedlý stav)
            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        ),
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
        )
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(label, fontWeight = FontWeight.SemiBold)
        }
    }
}
