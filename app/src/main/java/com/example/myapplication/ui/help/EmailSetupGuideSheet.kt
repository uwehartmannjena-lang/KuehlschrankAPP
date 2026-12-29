// FIX: Infografik-Zoom-Dialog (Antippen zum Vergrößern) im Vordergrund über ModalBottomSheet gerendert sowie klickbare Surface und Doppel-Tipp-Zoom ergänzt.
// FIX: 6 bebilderte Handbuch-Grafiken (Kassenbon-Scan, Vorschau & Lernen, MHD-Ampel, Barcode/MHD-Scan, Lagerorte/Mindestbestand, Smarte Extras) mit Tipp-Zoom und kontextueller Kurz-Hilfe integriert.
// FIX: Komplette bebilderte E-Mail-Einrichtungshilfe (5 Grafiken, 5 Provider-Tabs mit Auto-Auswahl, Direkt-Links, OAuth2- und POP3-2027-Hinweis) in SettingsScreen.kt und In-App-Handbuch integriert.
package com.example.myapplication.ui.help

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.myapplication.R
import kotlinx.coroutines.launch

private const val URL_GOOGLE_APP_PASSWORDS = "https://myaccount.google.com/apppasswords"
private const val URL_TELEKOM_HELP = "https://www.telekom.de/hilfe/apps-dienste/e-mail/programm-passwort-verwalten"
private const val URL_GMX_HELP = "https://hilfe.gmx.net/pop-imap/einschalten.html"
private const val URL_WEBDE_HELP = "https://hilfe.web.de/pop-imap/einschalten.html"
private const val URL_APPLE_ACCOUNT = "https://account.apple.com"

fun resolveInitialEmailGuideTab(email: String): Int {
    val domain = email.trim().lowercase().substringAfterLast('@', "")
    return when {
        domain == "t-online.de" -> 1
        domain == "gmx.de" || domain == "gmx.net" || domain == "gmx.at" || domain == "gmx.ch" || domain == "web.de" -> 2
        domain == "icloud.com" || domain == "me.com" || domain == "mac.com" ||
            domain == "yahoo.de" || domain == "yahoo.com" ||
            domain == "ionos.de" || domain == "1und1.de" ||
            domain == "outlook.de" || domain == "outlook.com" ||
            domain == "hotmail.com" || domain == "hotmail.de" ||
            domain == "live.de" || domain == "live.com" -> 3
        else -> 0
    }
}

private fun openExternalUrlSafely(
    context: Context,
    url: String,
    errorMessage: String,
    onError: (String) -> Unit
) {
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        onError(errorMessage)
    } catch (_: SecurityException) {
        onError(errorMessage)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmailSetupGuideSheet(
    onDismiss: () -> Unit,
    initialEmail: String = "",
    initialTabIndex: Int? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val resolvedInitialTab = remember(initialEmail, initialTabIndex) {
        (initialTabIndex ?: resolveInitialEmailGuideTab(initialEmail)).coerceIn(0, 4)
    }
    var selectedTab by remember(resolvedInitialTab) { mutableIntStateOf(resolvedInitialTab) }
    var zoomedImageRes by remember { mutableStateOf<Int?>(null) }

    val linkErrorText = stringResource(R.string.email_guide_link_error)
    val openUrl: (String) -> Unit = { url ->
        openExternalUrlSafely(
            context = context,
            url = url,
            errorMessage = linkErrorText,
            onError = { msg ->
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(msg)
                }
            }
        )
    }

    val tabs = listOf(
        stringResource(R.string.email_guide_tab_gmail),
        stringResource(R.string.email_guide_tab_tonline),
        stringResource(R.string.email_guide_tab_gmx_webde),
        stringResource(R.string.email_guide_tab_other),
        stringResource(R.string.email_guide_tab_forwarding)
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.email_guide_sheet_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.email_guide_close)
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))

                ScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    edgePadding = 16.dp
                ) {
                    tabs.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            text = {
                                Text(
                                    text = title,
                                    fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (selectedTab) {
                        0 -> GmailGuideTabContent(
                            onZoomImage = { zoomedImageRes = R.drawable.guide_gmail_app_password },
                            onOpenGooglePage = { openUrl(URL_GOOGLE_APP_PASSWORDS) }
                        )
                        1 -> TOnlineGuideTabContent(
                            onZoomImage = { zoomedImageRes = R.drawable.guide_tonline_password },
                            onOpenTelekomHelp = { openUrl(URL_TELEKOM_HELP) }
                        )
                        2 -> GmxWebDeGuideTabContent(
                            onZoomImage = { zoomedImageRes = R.drawable.guide_gmx_webde_imap },
                            onOpenGmxHelp = { openUrl(URL_GMX_HELP) },
                            onOpenWebDeHelp = { openUrl(URL_WEBDE_HELP) }
                        )
                        3 -> OtherProvidersGuideTabContent(
                            onZoomImage = { zoomedImageRes = R.drawable.guide_other_providers },
                            onOpenAppleAccount = { openUrl(URL_APPLE_ACCOUNT) }
                        )
                        4 -> ForwardingGuideTabContent(
                            onZoomImage = { zoomedImageRes = R.drawable.guide_forwarding_tip }
                        )
                    }
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }

        zoomedImageRes?.let { resId ->
            GuideImageZoomDialog(
                imageRes = resId,
                onDismiss = { zoomedImageRes = null }
            )
        }
    }
}

@Composable
fun GuideGraphicCard(
    @DrawableRes imageRes: Int,
    contentDescription: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            tonalElevation = 2.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Image(
                    painter = painterResource(id = imageRes),
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 300.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Black.copy(alpha = 0.6f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.ZoomIn,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.email_guide_tap_to_zoom),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GuideImageZoomDialog(
    @DrawableRes imageRes: Int,
    onDismiss: () -> Unit
) {
    var scale by remember(imageRes) { mutableFloatStateOf(1f) }
    var offset by remember(imageRes) { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
                .pointerInput(imageRes) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (scale > 1.05f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                scale = 2.5f
                            }
                        }
                    )
                }
                .pointerInput(imageRes) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val newScale = (scale * zoom).coerceIn(1f, 4f)
                        scale = newScale
                        offset = if (newScale > 1f) {
                            Offset(offset.x + pan.x, offset.y + pan.y)
                        } else {
                            Offset.Zero
                        }
                    }
                }
        ) {
            Image(
                painter = painterResource(id = imageRes),
                contentDescription = stringResource(R.string.email_guide_sheet_title),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    )
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.65f))
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.email_guide_close),
                    tint = Color.White
                )
            }
        }
    }
}

@Composable
private fun GuideStepRow(number: Int, text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = number.toString(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun GuideInfoBox(
    text: String,
    isWarning: Boolean = false
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = if (isWarning) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
        }
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = if (isWarning) Icons.Default.Warning else Icons.Default.Info,
                contentDescription = null,
                tint = if (isWarning) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.onSecondaryContainer
                },
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = if (isWarning) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.onSecondaryContainer
                }
            )
        }
    }
}

@Composable
private fun GmailGuideTabContent(
    onZoomImage: () -> Unit,
    onOpenGooglePage: () -> Unit
) {
    GuideGraphicCard(
        imageRes = R.drawable.guide_gmail_app_password,
        contentDescription = stringResource(R.string.email_guide_tab_gmail),
        onClick = onZoomImage
    )
    GuideStepRow(1, stringResource(R.string.email_guide_gmail_step_1))
    GuideStepRow(2, stringResource(R.string.email_guide_gmail_step_2))
    GuideStepRow(3, stringResource(R.string.email_guide_gmail_step_3))
    GuideStepRow(4, stringResource(R.string.email_guide_gmail_step_4))
    GuideInfoBox(text = stringResource(R.string.email_guide_gmail_note))
    Button(
        onClick = onOpenGooglePage,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp)
    ) {
        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.email_guide_btn_google), fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TOnlineGuideTabContent(
    onZoomImage: () -> Unit,
    onOpenTelekomHelp: () -> Unit
) {
    GuideGraphicCard(
        imageRes = R.drawable.guide_tonline_password,
        contentDescription = stringResource(R.string.email_guide_tab_tonline),
        onClick = onZoomImage
    )
    GuideStepRow(1, stringResource(R.string.email_guide_tonline_step_1))
    GuideStepRow(2, stringResource(R.string.email_guide_tonline_step_2))
    GuideStepRow(3, stringResource(R.string.email_guide_tonline_step_3))
    GuideStepRow(4, stringResource(R.string.email_guide_tonline_step_4))
    GuideInfoBox(text = stringResource(R.string.email_guide_tonline_note))
    Button(
        onClick = onOpenTelekomHelp,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp)
    ) {
        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.email_guide_btn_telekom), fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun GmxWebDeGuideTabContent(
    onZoomImage: () -> Unit,
    onOpenGmxHelp: () -> Unit,
    onOpenWebDeHelp: () -> Unit
) {
    GuideGraphicCard(
        imageRes = R.drawable.guide_gmx_webde_imap,
        contentDescription = stringResource(R.string.email_guide_tab_gmx_webde),
        onClick = onZoomImage
    )
    GuideStepRow(1, stringResource(R.string.email_guide_gmx_step_1))
    GuideStepRow(2, stringResource(R.string.email_guide_gmx_step_2))
    GuideStepRow(3, stringResource(R.string.email_guide_gmx_step_3))
    GuideStepRow(4, stringResource(R.string.email_guide_gmx_step_4))
    GuideInfoBox(text = stringResource(R.string.email_guide_gmx_note))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilledTonalButton(
            onClick = onOpenGmxHelp,
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.email_guide_btn_gmx), fontWeight = FontWeight.Bold, maxLines = 1)
        }
        FilledTonalButton(
            onClick = onOpenWebDeHelp,
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.email_guide_btn_webde), fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun OtherProvidersGuideTabContent(
    onZoomImage: () -> Unit,
    onOpenAppleAccount: () -> Unit
) {
    GuideGraphicCard(
        imageRes = R.drawable.guide_other_providers,
        contentDescription = stringResource(R.string.email_guide_tab_other),
        onClick = onZoomImage
    )
    ProviderSummaryCard(
        title = stringResource(R.string.email_guide_other_icloud_title),
        server = "imap.mail.me.com:993",
        details = stringResource(R.string.email_guide_other_icloud_desc)
    )
    ProviderSummaryCard(
        title = stringResource(R.string.email_guide_other_yahoo_title),
        server = "imap.mail.yahoo.com:993",
        details = stringResource(R.string.email_guide_other_yahoo_desc)
    )
    ProviderSummaryCard(
        title = stringResource(R.string.email_guide_other_ionos_title),
        server = "imap.ionos.de:993",
        details = stringResource(R.string.email_guide_other_ionos_desc)
    )
    ProviderSummaryCard(
        title = stringResource(R.string.email_guide_other_outlook_title),
        server = "outlook.office365.com:993",
        details = stringResource(R.string.email_guide_other_outlook_desc),
        isWarning = true
    )
    Button(
        onClick = onOpenAppleAccount,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp)
    ) {
        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.email_guide_btn_apple), fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ProviderSummaryCard(
    title: String,
    server: String,
    details: String,
    isWarning: Boolean = false
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = if (isWarning) {
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        }
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = server,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.height(4.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(Modifier.height(4.dp))
            Text(
                text = details,
                style = MaterialTheme.typography.bodySmall,
                color = if (isWarning) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

@Composable
private fun ForwardingGuideTabContent(
    onZoomImage: () -> Unit
) {
    GuideGraphicCard(
        imageRes = R.drawable.guide_forwarding_tip,
        contentDescription = stringResource(R.string.email_guide_tab_forwarding),
        onClick = onZoomImage
    )
    GuideInfoBox(text = stringResource(R.string.email_guide_forwarding_tip))
    GuideInfoBox(
        text = stringResource(R.string.email_guide_forwarding_pop3_warning),
        isWarning = true
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptQuickHelpSheet(
    onDismiss: () -> Unit,
    initialTab: Int = 1
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    var zoomedImageRes by remember { mutableStateOf<Int?>(null) }
    var showEmailSetup by remember { mutableStateOf(false) }
    if (showEmailSetup) {
        EmailSetupGuideSheet(onDismiss = { showEmailSetup = false })
        return
    }

    val tabs = listOf(
        stringResource(R.string.manual_quick_help_tab_scan),
        stringResource(R.string.manual_quick_help_tab_preview),
        stringResource(R.string.help_quick_import_tab)
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.manual_quick_help_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.email_guide_close)
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                edgePadding = 16.dp
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = {
                            Text(
                                text = title,
                                fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1
                            )
                        }
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (selectedTab == 0) {
                    GuideGraphicCard(
                        imageRes = R.drawable.guide_receipt_scan_tips,
                        contentDescription = stringResource(R.string.manual_ch_receipt_scan_title),
                        onClick = { zoomedImageRes = R.drawable.guide_receipt_scan_tips }
                    )
                    GuideStepRow(1, stringResource(R.string.manual_ch_receipt_scan_step_1))
                    GuideStepRow(2, stringResource(R.string.manual_ch_receipt_scan_step_2))
                    GuideStepRow(3, stringResource(R.string.manual_ch_receipt_scan_step_3))
                    GuideStepRow(4, stringResource(R.string.manual_ch_receipt_scan_step_4))
                } else if (selectedTab == 1) {
                    GuideGraphicCard(
                        imageRes = R.drawable.guide_receipt_preview_learn,
                        contentDescription = stringResource(R.string.manual_ch_receipt_preview_title),
                        onClick = { zoomedImageRes = R.drawable.guide_receipt_preview_learn }
                    )
                    GuideStepRow(1, stringResource(R.string.manual_ch_receipt_preview_step_1))
                    GuideStepRow(2, stringResource(R.string.manual_ch_receipt_preview_step_2))
                    GuideStepRow(3, stringResource(R.string.manual_ch_receipt_preview_step_3))
                    GuideStepRow(4, stringResource(R.string.manual_ch_receipt_preview_step_4))
                } else {
                    GuideGraphicCard(
                        imageRes = R.drawable.guide_receipt_scan_tips,
                        contentDescription = stringResource(R.string.help_quick_import_tab),
                        onClick = { zoomedImageRes = R.drawable.guide_receipt_scan_tips }
                    )
                    GuideStepRow(1, stringResource(R.string.help_quick_pdf_step_1))
                    GuideStepRow(2, stringResource(R.string.help_quick_pdf_step_2))
                    Text(stringResource(R.string.help_quick_email_hint), style = MaterialTheme.typography.bodyMedium)
                }
                OutlinedButton(onClick = { showEmailSetup = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.help_quick_email_button))
                }
                if (selectedTab != 2) {
                    TextButton(onClick = { selectedTab = 2 }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.help_quick_pdf_button))
                    }
                }
            }
        }

        zoomedImageRes?.let { resId ->
            GuideImageZoomDialog(
                imageRes = resId,
                onDismiss = { zoomedImageRes = null }
            )
        }
    }
}
