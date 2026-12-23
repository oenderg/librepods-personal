package me.kavishdevar.librepods.ui

import android.content.res.Configuration
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.layout.Scaffold
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.topappbar.CouiTopAppBarDefaults
import com.itos.coui.topappbar.TopAppBar
import java.text.Normalizer
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A setting as search sees it, with its texts looked up once. */
internal class SearchEntry(
    val setting: SettingSpec,
    val title: String,
    /** Where it is, such as "AirPods › Battery". */
    val breadcrumb: String,
    keywords: List<String>,
) {
    val titleFolded = title.foldForSearch()
    val breadcrumbFolded = breadcrumb.foldForSearch()
    val keywordsFolded = keywords.joinToString(" ").foldForSearch()
}

/** [text] looks up a string in the language of the app, [englishText] in English. */
internal fun searchEntries(
    settings: List<SettingSpec>,
    text: (Int) -> String,
    englishText: (Int) -> String,
): List<SearchEntry> = settings.map { setting ->
    val title = text(setting.title)
    val englishTitle = englishText(setting.title)
    val keywords = setting.keywords?.let { listOf(text(it), englishText(it)).distinct() }.orEmpty()
    SearchEntry(
        setting = setting,
        title = title,
        breadcrumb = (setting.page.path.map { it.title } + listOfNotNull(setting.section)).joinToString(" › ", transform = text),
        keywords = keywords.map { it.replace(", ", " ") } + listOf(englishTitle).filter { it != title },
    )
}

/** Every word of [query] has to be in the title, the breadcrumb or the keywords. Matches in the title come first. */
internal fun List<SearchEntry>.matching(query: String): List<SearchEntry> {
    val folded = query.trim().foldForSearch()
    val words = folded.split(" ").filter { it.isNotBlank() }
    return filter { entry ->
        words.all { it in entry.titleFolded || it in entry.breadcrumbFolded || it in entry.keywordsFolded }
    }.sortedWith(
        compareBy<SearchEntry> {
            when {
                it.titleFolded.startsWith(folded) -> 0
                folded in it.titleFolded -> 1
                folded in it.keywordsFolded -> 2
                else -> 3
            }
        }.thenBy { it.title },
    )
}

private val Accents = Regex("\\p{Mn}+")

/** Ignores case and accents, so that "horen" finds "Hören". */
private fun String.foldForSearch(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD).replace(Accents, "").lowercase()

@Composable
private fun rememberSearchEntries(settings: List<SettingSpec>): List<SearchEntry> {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(settings, context, configuration) {
        val english = Configuration(configuration).apply { setLocale(Locale.ENGLISH) }
        searchEntries(settings, context::getString, context.createConfigurationContext(english)::getString)
    }
}

@Composable
internal fun SearchSubPage(
    state: LibrePodsUiState,
    device: DeviceUiState?,
    dark: Boolean,
) {
    val isConnected = device?.connected == true
    val settings = remember(state, device) {
        (SettingSpecs.all + state.host.demoTools?.settings.orEmpty()).filter { it.isAvailable(state.host, device) }
    }
    val entries = rememberSearchEntries(settings)
    val pageColors = CouiPageDefaults.themeColors(dark)
    val view = LocalView.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val scrollState = rememberScrollState()
    var query by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        delay(80L)
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    val trimmed = query.trim()
    val results = remember(trimmed, entries) {
        if (trimmed.isEmpty()) {
            SettingSpecs.suggested.mapNotNull { setting -> entries.firstOrNull { it.setting == setting } }
        } else {
            entries.matching(trimmed)
        }
    }

    val scope = rememberCoroutineScope()
    var flashingKey by remember { mutableStateOf<String?>(null) }

    fun openResult(entry: SearchEntry, tick: Boolean = true) {
        if (tick) view.couiTick()
        keyboardController?.hide()
        val setting = entry.setting.let { if (it.isShown(state, device)) it else it.reveal?.by() ?: it }
        // The page behind a link that isn't ready can't be opened, so it leads to the row
        val opens = setting.opens.takeIf { setting.isReady(state.host) }
        val page = opens ?: setting.page
        state.requestHighlight(setting.key.takeIf { opens == null })
        when (page) {
            is SubRoute -> {
                state.pop()
                state.push(page, device?.id)
            }
            is MainTab -> {
                state.selectTab(page)
                state.pop()
            }
        }
    }

    fun submitFirstResult() {
        if (flashingKey != null) return
        val first = results.firstOrNull { !it.setting.needsConnection || isConnected } ?: return
        scope.launch {
            flashingKey = first.setting.key
            view.couiTick()
            delay(110L)
            flashingKey = null
            openResult(first, tick = false)
        }
    }

    val imeBottomDp = with(density) { WindowInsets.ime.getBottom(density).toDp() }
    val fieldBg = subtleSurfaceColor(dark)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = pageColors.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .clip(CircleShape)
                            .background(fieldBg)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = AppIcons.search(),
                            contentDescription = null,
                            tint = pageColors.summary,
                            modifier = Modifier.size(18.dp),
                        )
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (query.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.lpui_search_settings),
                                    fontSize = 15.sp,
                                    color = pageColors.summary.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    fontSize = 15.sp,
                                    color = pageColors.title,
                                ),
                                cursorBrush = SolidColor(pageColors.accent),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(
                                    onSearch = { submitFirstResult() },
                                    onDone = { submitFirstResult() },
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester)
                                    .onPreviewKeyEvent { keyEvent ->
                                        if (keyEvent.type == KeyEventType.KeyUp &&
                                            (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter)
                                        ) {
                                            submitFirstResult()
                                            true
                                        } else {
                                            false
                                        }
                                    },
                            )
                        }
                        if (query.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(pageColors.summary.copy(alpha = 0.22f))
                                    .clickable {
                                        view.couiTick()
                                        query = ""
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.lpui_clear),
                                    tint = pageColors.title,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                },
                dark = dark,
                colors = CouiTopAppBarDefaults.colors(
                    titleColor = pageColors.title,
                    dark = dark,
                ),
                navigationIcon = {
                    TopBarButton(
                        onClick = {
                            view.couiTick()
                            keyboardController?.hide()
                            state.pop()
                        },
                        dark = dark,
                    ) {
                        Icon(
                            imageVector = AppIcons.back(),
                            contentDescription = stringResource(R.string.lpui_back),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        val contentPadding = PaddingValues(
            start = innerPadding.calculateStartPadding(layoutDirection),
            top = innerPadding.calculateTopPadding() + 4.dp,
            end = innerPadding.calculateEndPadding(layoutDirection),
            bottom = innerPadding.calculateBottomPadding() + imeBottomDp + 24.dp,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .appVerticalScroll(scrollState)
                .padding(contentPadding),
        ) {
            if (results.isEmpty()) {
                Group {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = AppIcons.search(),
                            contentDescription = null,
                            tint = pageColors.summary.copy(alpha = 0.55f),
                            modifier = Modifier.size(28.dp),
                        )
                        CouiText(
                            text = stringResource(R.string.lpui_search_no_results, trimmed),
                            kind = CouiTextKind.ItemTitle,
                            color = pageColors.title,
                        )
                        CouiText(
                            text = stringResource(R.string.lpui_search_no_results_hint),
                            kind = CouiTextKind.ItemSummary,
                            color = pageColors.summary,
                        )
                    }
                }
            } else {
                Group(
                    title = if (trimmed.isEmpty()) {
                        stringResource(R.string.lpui_search_suggested)
                    } else {
                        pluralStringResource(R.plurals.lpui_search_results, results.size, results.size)
                    },
                ) {
                    results.forEachIndexed { idx, entry ->
                        if (idx > 0) Divider()
                        val blocked = entry.setting.needsConnection && !isConnected
                        val flashAlpha by animateFloatAsState(
                            targetValue = if (flashingKey == entry.setting.key) (if (dark) 0.24f else 0.16f) else 0f,
                            animationSpec = tween(durationMillis = 70),
                            label = "searchEnterFlash",
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(pageColors.accent.copy(alpha = flashAlpha)),
                        ) {
                            NavRow(
                                title = entry.title,
                                subtitle = when {
                                    !entry.setting.isReady(state.host) ->
                                        stringResource(R.string.lpui_search_not_available_yet, entry.breadcrumb)
                                    blocked -> stringResource(R.string.lpui_search_connect_first, entry.breadcrumb)
                                    else -> entry.breadcrumb
                                },
                                dark = dark,
                                enabled = !blocked,
                                onClick = { openResult(entry) },
                            )
                        }
                    }
                }
            }
        }
    }
}
