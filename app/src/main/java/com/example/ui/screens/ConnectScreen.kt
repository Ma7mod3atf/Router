package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.RouterProfileEntity
import com.example.domain.model.ConnectionUiState
import com.example.domain.model.DiagnosticLogEntry
import com.example.domain.model.EgyptianIsp
import com.example.domain.model.EgyptianRouterCatalog
import com.example.domain.model.RouterCredentials
import com.example.domain.model.RouterProtocol
import com.example.ui.components.DiagnosticConsoleCard
import com.example.ui.components.LtrMonoText
import com.example.ui.components.SectionHeader
import com.example.ui.theme.CyanSecondaryDark
import com.example.ui.theme.HealthCritical
import com.example.ui.theme.HealthExcellent
import com.example.ui.theme.HeroDeepEnd
import com.example.ui.theme.HeroDeepStart
import com.example.ui.theme.MonoMetricStyle

@Composable
fun ConnectScreen(
    credentials: RouterCredentials,
    connectionState: ConnectionUiState,
    isOnWifi: Boolean,
    currentSsid: String?,
    savedProfiles: List<RouterProfileEntity>,
    diagnosticLogs: List<DiagnosticLogEntry>,
    onUpdateCredentials: ((RouterCredentials) -> RouterCredentials) -> Unit,
    onDetectGateway: () -> Unit,
    onConnectAuto: () -> Unit,
    onLaunchDemoPreview: () -> Unit,
    onOpenWebFallback: () -> Unit,
    onApplyProfile: (RouterProfileEntity) -> Unit,
    onDeleteProfile: (Int) -> Unit,
    onClearLogs: () -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    var showPassword by remember { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(false) }
    var showCatalog by remember { mutableStateOf(false) }

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_network_hero_1798164997465)
    } else null

    val isConnecting = connectionState is ConnectionUiState.Connecting

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Banner with real generated telecom artwork
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(178.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(listOf(HeroDeepStart, HeroDeepEnd))
                    )
            ) {
                AsyncImage(
                    model = R.drawable.img_network_hero_1798164997465,
                    contentDescription = "راوتر لينك — إدارة جميع راوترات مصر",
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color(0xD90E0A1F),
                                    Color(0x99120D28),
                                    Color(0x33120D28)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50.dp),
                            color = (if (isOnWifi) HealthExcellent else Color(0xFFFFB020)).copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, (if (isOnWifi) HealthExcellent else Color(0xFFFFB020)).copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (isOnWifi) Icons.Outlined.Wifi else Icons.Outlined.WifiOff,
                                    contentDescription = "حالة الواي فاي",
                                    tint = if (isOnWifi) HealthExcellent else Color(0xFFFFC15E),
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = if (isOnWifi) (currentSsid ?: "متصل بالواي فاي") else "غير متصل بالواي فاي",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.White.copy(alpha = 0.14f)
                        ) {
                            LtrMonoText(
                                text = "6-PROTO ENGINE",
                                style = MonoMetricStyle.copy(fontSize = 10.sp),
                                color = CyanSecondaryDark,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "راوتر لينك مصر",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White
                        )
                        Text(
                            text = "متوافق مع ZTE H188A (V2.0.1EG1T14_TE) وH168N وH108N وHuawei DG8045 وHG630 وHG531 وأجهزة ADSL/VDSL القديمة والفايبر.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFE0D9F5)
                        )
                    }
                }
            }
        }

        // Failure Alert with instant WebView Fallback action
        if (connectionState is ConnectionUiState.Failed) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = HealthCritical.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, HealthCritical.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = connectionState.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = HealthCritical
                        )
                        Text(
                            text = connectionState.reason,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (connectionState.suggestWebFallback) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        val text = diagnosticLogs.joinToString("\n") { "${it.timestamp} [${it.step}] ${it.detail}" }
                                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cb?.setPrimaryClip(ClipData.newPlainText("RouterLink Logs", text))
                                        onNotify("تم نسخ سجل التشخيص — شاركه لمعرفة رد الراوتر الدقيق.")
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("copy_failure_logs_button")
                                ) {
                                    Text("نسخ سجل الفحص", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = onOpenWebFallback,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("fallback_webview_button")
                                ) {
                                    Icon(Icons.Outlined.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("دخول يدوي", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Progress Indicator while negotiating across protocols
        if (connectionState is ConnectionUiState.Connecting) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.4.dp)
                            Text(
                                text = connectionState.progressMessage,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        LinearProgressIndicator(
                            progress = {
                                if (connectionState.totalStrategies > 0) {
                                    (connectionState.currentStrategyIndex.toFloat() / connectionState.totalStrategies).coerceIn(0.05f, 1f)
                                } else 0.2f
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }
                }
            }
        }

        // Main Connection Form Card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SectionHeader(title = "بيانات الدخول للراوتر", badge = credentials.modelHint.ifBlank { "AUTO" })

                    // ISP Quick Chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EgyptianIsp.entries.forEach { isp ->
                            FilterChip(
                                selected = credentials.isp == isp,
                                onClick = { onUpdateCredentials { it.copy(isp = isp) } },
                                label = { Text(isp.arabicName, style = MaterialTheme.typography.labelMedium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                        }
                    }

                    // Gateway IP Input + Auto Detect
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = credentials.host,
                            onValueChange = { v -> onUpdateCredentials { it.copy(host = v) } },
                            label = { Text("عنوان الراوتر (Gateway IP)") },
                            leadingIcon = { Icon(Icons.Outlined.Router, contentDescription = null) },
                            singleLine = true,
                            textStyle = MonoMetricStyle,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("gateway_ip_input")
                        )
                        Surface(
                            onClick = onDetectGateway,
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier
                                .size(54.dp)
                                .testTag("detect_gateway_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.MyLocation,
                                    contentDescription = "اكتشاف عنوان الراوتر تلقائياً",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }

                    // Username
                    OutlinedTextField(
                        value = credentials.username,
                        onValueChange = { v -> onUpdateCredentials { it.copy(username = v) } },
                        label = { Text("اسم المستخدم (غالباً admin)") },
                        leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null) },
                        singleLine = true,
                        textStyle = MonoMetricStyle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("username_input")
                    )

                    // Password
                    OutlinedTextField(
                        value = credentials.password,
                        onValueChange = { v -> onUpdateCredentials { it.copy(password = v) } },
                        label = { Text("كلمة مرور الراوتر (خلف الجهاز)") },
                        leadingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = if (showPassword) "إخفاء كلمة المرور" else "إظهار كلمة المرور"
                                )
                            }
                        },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        textStyle = MonoMetricStyle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("password_input")
                    )

                    // Toggle Advanced Protocol Options
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showAdvanced = !showAdvanced }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "خيارات متقدمة (البروتوكول / HTTPS / المنفذ)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Icon(
                            imageVector = if (showAdvanced) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = "تبديل الخيارات المتقدمة",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    AnimatedVisibility(visible = showAdvanced) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("تفضيل الاتصال المشفر HTTPS", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "التطبيق يجرب HTTP و HTTPS تلقائياً عند الفشل",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = credentials.preferHttps,
                                    onCheckedChange = { checked ->
                                        onUpdateCredentials { it.copy(preferHttps = checked) }
                                    }
                                )
                            }

                            Text(
                                "أولوية البروتوكول (اتركها AUTO لأفضل توافق):",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                RouterProtocol.entries.filter { it != RouterProtocol.SMART_WEBVIEW }.forEach { proto ->
                                    FilterChip(
                                        selected = credentials.preferredProtocol == proto,
                                        onClick = { onUpdateCredentials { it.copy(preferredProtocol = proto) } },
                                        label = { LtrMonoText(proto.shortLabel, style = MonoMetricStyle.copy(fontSize = 11.sp)) }
                                    )
                                }
                            }
                        }
                    }

                    // Primary Connect CTA
                    Button(
                        onClick = onConnectAuto,
                        enabled = !isConnecting,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("connect_auto_button")
                    ) {
                        Icon(Icons.Outlined.AutoFixHigh, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isConnecting) "جاري الاتصال وتجربة البروتوكولات..." else "اتصال تلقائي ذكي (يجرب الكل)",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    // Secondary actions: Smart WebView Fallback + Preview H188A
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onOpenWebFallback,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("open_web_portal_button")
                        ) {
                            Icon(Icons.Outlined.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("البوابة الذكية", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onLaunchDemoPreview,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("demo_preview_button")
                        ) {
                            Icon(Icons.Outlined.PlayCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("معاينة H188A", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                    }
                }
            }
        }

        // Saved Router Profiles (Room DB)
        if (savedProfiles.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader(title = "الراوترات المحفوظة", badge = "${savedProfiles.size}")
                    savedProfiles.forEach { profile ->
                        Surface(
                            onClick = { onApplyProfile(profile) },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = profile.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    LtrMonoText(
                                        text = "${profile.host} • ${profile.lastSoftwareVersion}",
                                        style = MonoMetricStyle.copy(fontSize = 11.5.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onDeleteProfile(profile.id) }) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "حذف الراوتر المحفوظ",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Egyptian Routers Compatibility Picker
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showCatalog = !showCatalog }
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "الأجهزة المدعومة في مصر (اضغط لاختيار طرازك)",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "${EgyptianRouterCatalog.allModels.size} سلسلة راوتر — WE / Vodafone / Orange / e&",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = if (showCatalog) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = "عرض قائمة الراوترات المدعومة"
                        )
                    }

                    AnimatedVisibility(visible = showCatalog) {
                        Column(
                            modifier = Modifier.padding(top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EgyptianRouterCatalog.allModels.forEach { model ->
                                Surface(
                                    onClick = {
                                        onUpdateCredentials {
                                            it.copy(
                                                host = model.defaultIp,
                                                username = model.defaultUser,
                                                preferredProtocol = model.protocol,
                                                modelHint = model.modelName
                                            )
                                        }
                                        onNotify("تم ضبط الإعدادات لطراز ${model.brand} ${model.modelName}")
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${model.brand} ${model.modelName}",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = model.firmwareHint,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = model.passwordHint,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer
                                        ) {
                                            LtrMonoText(
                                                text = model.protocol.shortLabel,
                                                style = MonoMetricStyle.copy(fontSize = 10.sp),
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Live Diagnostics Console
        item {
            DiagnosticConsoleCard(
                logs = diagnosticLogs,
                onCopyLogs = {
                    val text = diagnosticLogs.joinToString("\n") { "${it.timestamp} [${it.step}] ${it.detail}" }
                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cb?.setPrimaryClip(ClipData.newPlainText("RouterLink Logs", text))
                    onNotify("تم نسخ سجل التشخيص للحافظة.")
                },
                onClearLogs = onClearLogs
            )
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}
