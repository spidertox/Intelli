package ai.intelli.ui.support

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.intelli.data.clipboard.SafeClipboard
import ai.intelli.i18n.L
import ai.intelli.telemetry.maskSensitiveTelemetry
import ai.intelli.theme.ClaudeTerracotta
import ai.intelli.ui.onboarding.StartupGate
import ai.intelli.ui.settings.SettingsSection
import ai.intelli.ui.settings.components.SettingsCardRow
import ai.intelli.ui.settings.search.SearchableSetting
import ai.intelli.ui.settings.search.searchableSetting
import kotlinx.coroutines.delay
import java.net.URLEncoder

/**
 * Optional, zero-pressure "Buy me a coffee" support section (UPI + QR only).
 * Fill [UPI_ID] with the real UPI address and optionally add `res/drawable-nodpi/upi_support_qr.png`
 * before publishing so the QR card and UPI button become active.
 */
object SupportCoffee {
    /** Exact developer attribution shown in all caps as requested. */
    const val DEVELOPER_CREDIT = "DEVELOPED BY KRISHNA"

    /** Real UPI ID for optional support via QR and UPI apps. */
    const val UPI_ID = "krsin@slc"

    /** Display hint passed as `pn=` to UPI apps (apps still show the bank-verified legal name). */
    const val PAYEE_NAME = "KRISHNA"

    /** Optional bundled static QR resource name under `res/drawable-nodpi/`. */
    const val QR_DRAWABLE_NAME = "upi_support_qr"

    internal const val FIRST_PROMPT_DELAY_MS = 7L * 24 * 60 * 60 * 1000
    internal const val PROMPT_INTERVAL_MS = 30L * 24 * 60 * 60 * 1000
    internal const val IDLE_DWELL_MS = 45_000L

    private const val PREFS_NAME = "support_coffee"
    private const val KEY_FIRST_SEEN = "first_seen_at"
    private const val KEY_LAST_SHOWN = "last_shown_at"
    private const val KEY_NEVER_SHOW = "never_show"

    val isConfigured: Boolean
        get() = UPI_ID.isNotBlank()

    /** Builds a clean open-amount UPI deep link (no preset amount, no pressure). */
    internal fun buildUpiUri(upiId: String, payeeName: String = PAYEE_NAME): String {
        val pa = URLEncoder.encode(upiId.trim(), "UTF-8").replace("+", "%20").replace("%40", "@")
        val pn = URLEncoder.encode(payeeName.trim(), "UTF-8").replace("+", "%20")
        return "upi://pay?pa=$pa&pn=$pn&cu=INR"
    }

    /** Pure gate for the monthly, idle-only, zero-pressure prompt. */
    internal fun shouldShowPrompt(
        nowMs: Long,
        firstSeenMs: Long,
        lastShownMs: Long,
        neverShow: Boolean,
        configured: Boolean,
        isIdle: Boolean
    ): Boolean {
        if (!configured || neverShow || !isIdle) return false
        if (firstSeenMs <= 0L || nowMs - firstSeenMs < FIRST_PROMPT_DELAY_MS) return false
        if (lastShownMs > 0L && nowMs - lastShownMs < PROMPT_INTERVAL_MS) return false
        return true
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun recordFirstSeenIfNeeded(context: Context, nowMs: Long = System.currentTimeMillis()): Long {
        val p = prefs(context)
        val existing = p.getLong(KEY_FIRST_SEEN, 0L)
        if (existing > 0L) return existing
        p.edit().putLong(KEY_FIRST_SEEN, nowMs).apply()
        return nowMs
    }

    fun canShowNow(context: Context, isIdle: Boolean, nowMs: Long = System.currentTimeMillis()): Boolean {
        val p = prefs(context)
        val firstSeen = recordFirstSeenIfNeeded(context, nowMs)
        val lastShown = p.getLong(KEY_LAST_SHOWN, 0L)
        val neverShow = p.getBoolean(KEY_NEVER_SHOW, false)
        return shouldShowPrompt(
            nowMs = nowMs,
            firstSeenMs = firstSeen,
            lastShownMs = lastShown,
            neverShow = neverShow,
            configured = isConfigured,
            isIdle = isIdle
        )
    }

    fun markShown(context: Context, nowMs: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong(KEY_LAST_SHOWN, nowMs).apply()
    }

    fun setNeverShow(context: Context) {
        prefs(context).edit()
            .putBoolean(KEY_NEVER_SHOW, true)
            .putLong(KEY_LAST_SHOWN, System.currentTimeMillis())
            .apply()
    }

    internal fun qrDrawableId(context: Context): Int =
        context.resources.getIdentifier(QR_DRAWABLE_NAME, "drawable", context.packageName)
}

/**
 * Quiet, dignified "Buy me a coffee" settings page (`Settings -> Buy me a coffee`).
 * Shows only the optional QR code and UPI ID with zero preset amounts and zero telemetry events.
 */
@Composable
fun SupportCoffeePage() {
    val context = LocalContext.current
    val qrResId = remember(context) { SupportCoffee.qrDrawableId(context) }
    val upiId = SupportCoffee.UPI_ID.trim()
    val hasUpi = upiId.isNotBlank()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(Modifier.height(4.dp))

        Icon(
            imageVector = Icons.Outlined.LocalCafe,
            contentDescription = null,
            tint = ClaudeTerracotta,
            modifier = Modifier
                .size(34.dp)
                .searchableSetting(SettingsSection.SUPPORT, L.support.title, keywords = "donate upi qr coffee krishna optional")
        )

        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Text(
                text = SupportCoffee.DEVELOPER_CREDIT,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }

        Text(
            text = L.support.headline,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )

        Text(
            text = L.support.body,
            fontSize = 13.5.sp,
            lineHeight = 20.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        )

        SettingsCardRow {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .maskSensitiveTelemetry()
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (qrResId != 0) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White
                    ) {
                        Image(
                            painter = painterResource(qrResId),
                            contentDescription = L.support.qrContentDescription,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(220.dp)
                                .padding(10.dp)
                        )
                    }
                    Text(
                        text = L.support.scanHint,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                if (hasUpi) {
                    SearchableSetting(
                        SettingsSection.SUPPORT,
                        L.support.upiLabel,
                        keywords = "upi id krsin copy qr"
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = L.support.upiLabel,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = upiId,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (SafeClipboard.copy(context, L.support.upiLabel, upiId)) {
                                            Toast.makeText(context, L.support.upiCopied, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ContentCopy,
                                        contentDescription = L.support.copyUpi
                                    )
                                }
                            }
                        }
                    }

                    Button(
                        modifier = Modifier
                            .fillMaxWidth()
                            .searchableSetting(SettingsSection.SUPPORT, L.support.openUpiApp, keywords = "phonepe gpay paytm bhim payment"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ClaudeTerracotta,
                            contentColor = Color.White
                        ),
                        onClick = {
                            val uri = Uri.parse(SupportCoffee.buildUpiUri(upiId, SupportCoffee.PAYEE_NAME))
                            val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            runCatching { context.startActivity(intent) }
                                .onFailure {
                                    Toast.makeText(context, L.support.noUpiApp, Toast.LENGTH_SHORT).show()
                                }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(L.support.openUpiApp, fontWeight = FontWeight.SemiBold)
                    }
                } else if (qrResId == 0) {
                    Text(
                        text = L.support.notConfiguredYet,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }
            }
        }

        Text(
            text = L.support.closingNote,
            fontSize = 12.sp,
            lineHeight = 18.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
        )

        Spacer(Modifier.height(8.dp))
    }
}

/**
 * Rare, idle-only prompt (max once every 30 days, never in the first 7 days, never while a task runs).
 * Permanently silent after tapping "Don't show again", and stays inactive until [SupportCoffee.UPI_ID] is set.
 */
@Composable
fun SupportCoffeeAskHost(
    isIdle: Boolean,
    isSetupDone: Boolean,
    onOpenSupport: () -> Unit
) {
    val context = LocalContext.current
    val startupQuiet by StartupGate.quiet.collectAsState()
    var showDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        SupportCoffee.recordFirstSeenIfNeeded(context)
    }

    LaunchedEffect(isIdle, isSetupDone, startupQuiet) {
        if (!isSetupDone || !startupQuiet || !isIdle || !SupportCoffee.isConfigured) return@LaunchedEffect
        delay(SupportCoffee.IDLE_DWELL_MS)
        if (SupportCoffee.canShowNow(context, isIdle = true)) {
            SupportCoffee.markShown(context)
            showDialog = true
        }
    }

    if (!showDialog) return

    AlertDialog(
        onDismissRequest = { showDialog = false },
        icon = {
            Icon(
                imageVector = Icons.Outlined.LocalCafe,
                contentDescription = null,
                tint = ClaudeTerracotta
            )
        },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = L.support.headline,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = SupportCoffee.DEVELOPER_CREDIT,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.1.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Text(
                text = L.support.promptBody,
                fontSize = 13.5.sp,
                lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(
                    containerColor = ClaudeTerracotta,
                    contentColor = Color.White
                ),
                onClick = {
                    showDialog = false
                    onOpenSupport()
                }
            ) {
                Text(L.support.viewQrUpi)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = {
                        SupportCoffee.setNeverShow(context)
                        showDialog = false
                    }
                ) {
                    Text(L.support.dontShowAgain, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedButton(onClick = { showDialog = false }) {
                    Text(L.support.maybeLater)
                }
            }
        }
    )
}
