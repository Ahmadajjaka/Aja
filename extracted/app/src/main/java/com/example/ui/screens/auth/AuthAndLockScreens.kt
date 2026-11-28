package com.example.ui.screens.auth

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.theme.AlMamoColors
import com.example.ui.viewmodel.LoginViewModel
import kotlinx.coroutines.delay

@Composable
fun AuthScreen(
    loginViewModel: LoginViewModel
) {
    val context = LocalContext.current
    val uiState by loginViewModel.uiState.collectAsStateWithLifecycle()
    var muted by remember { mutableStateOf(MetallicSoundEngine.isMuted) }

    // Attempt silent Google auto-sign-in once after first frame surface sync settles
    LaunchedEffect(Unit) {
        delay(250)
        loginViewModel.attemptAutoSignInIfNeeded()
    }

    LaunchedEffect(uiState.errorMessage) {
        if (uiState.errorMessage != null) {
            MetallicSoundEngine.thud(0L, 0.4)
        }
    }

    LaunchedEffect(uiState.currentUser) {
        if (uiState.currentUser != null) {
            MetallicSoundEngine.success()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        MetallicSteelBackdrop()

        // Top-left sound toggle matching #snd
        Surface(
            shape = CircleShape,
            color = Color(0xB314161A),
            border = BorderStroke(1.dp, MetallicPalette.PanelBorder),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(14.dp)
                .size(40.dp)
        ) {
            IconButton(
                onClick = {
                    muted = !muted
                    MetallicSoundEngine.isMuted = muted
                    if (!muted) MetallicSoundEngine.tick()
                },
                modifier = Modifier.testTag("auth_sound_toggle")
            ) {
                Icon(
                    imageVector = if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = if (muted) "تشغيل الصوت" else "كتم الصوت",
                    tint = MetallicPalette.Steel,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Centered Dark Glassmorphic Steel Card
        Box(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color.Transparent,
                border = BorderStroke(1.dp, MetallicPalette.PanelBorder),
                shadowElevation = 24.dp,
                modifier = Modifier
                    .widthIn(max = 400.dp)
                    .fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            Brush.linearGradient(
                                colors = listOf(MetallicPalette.CardTop, MetallicPalette.CardBottom)
                            )
                        )
                ) {
                    // Top glowing orange hairline accent
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp)
                            .height(2.dp)
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(Color.Transparent, MetallicPalette.Orange, Color.Transparent)
                                )
                            )
                    )

                    Column(
                        modifier = Modifier.padding(start = 26.dp, end = 26.dp, top = 30.dp, bottom = 22.dp)
                    ) {
                        // Mini hex nut badge + store brand
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(bottom = 22.dp)
                        ) {
                            MiniHexNutBadge(size = 46.dp)
                            Column {
                                Text(
                                    text = "خردوات المامو",
                                    fontWeight = FontWeight.Black,
                                    fontSize = 20.sp,
                                    color = MetallicPalette.TextPrimary,
                                    lineHeight = 22.sp
                                )
                                Text(
                                    text = "AL-MAMU HARDWARE",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MetallicPalette.Orange,
                                    letterSpacing = 1.sp
                                )
                            }
                        }

                        Text(
                            text = "تسجيل الدخول",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = MetallicPalette.TextPrimary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "سجّل الدخول بحساب Google للمتابعة وإدارة المبيعات والمخزون والفواتير.",
                            fontSize = 13.5.sp,
                            color = MetallicPalette.TextMuted
                        )

                        Spacer(Modifier.height(20.dp))

                        if (uiState.errorMessage != null) {
                            Surface(
                                color = Color(0x33FF6B5E),
                                border = BorderStroke(1.dp, Color(0xFFFF6B5E)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 14.dp)
                            ) {
                                Text(
                                    text = uiState.errorMessage!!,
                                    color = Color(0xFFFFB4AD),
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        // Real Google Sign-In (CredentialManager) styled with the exact orange metallic gradient button
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            MetallicPalette.OrangeBright,
                                            MetallicPalette.Orange,
                                            MetallicPalette.OrangeDark
                                        )
                                    )
                                )
                                .clickable(enabled = !uiState.isLoading) {
                                    MetallicSoundEngine.ratchet(0L, count = 6, gapMs = 70.0, volume = 0.22)
                                    loginViewModel.signInWithGoogle(context)
                                }
                                .testTag("google_sign_in_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (uiState.isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = MetallicPalette.ButtonTextDark,
                                    strokeWidth = 3.dp
                                )
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Login,
                                        contentDescription = null,
                                        tint = MetallicPalette.ButtonTextDark
                                    )
                                    Text(
                                        text = "دخول بحساب Google",
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Black,
                                        color = MetallicPalette.ButtonTextDark,
                                        letterSpacing = 0.5.sp
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(20.dp))
                        HorizontalDivider(color = MetallicPalette.PanelBorder)
                        Spacer(Modifier.height(16.dp))

                        Text(
                            text = "ليس لديك صلاحية عامل؟ تواصل مع إدارة المتجر للحصول على كود الدعوة\nجميع الحقوق محفوظة © خردوات المامو — إدارة أحمد نوار المامو",
                            fontSize = 12.sp,
                            lineHeight = 20.sp,
                            color = MetallicPalette.TextMuted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun WorkerInviteJoinScreen(
    userEmail: String,
    isLoading: Boolean = false,
    errorMessage: String? = null,
    onClearError: () -> Unit = {},
    onSubmitInviteCode: (String) -> Unit,
    onSignOut: () -> Unit
) {
    var code by remember { mutableStateOf("") }

    Scaffold { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            ElevatedCard(
                modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Badge,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(40.dp)
                    )
                    Text(
                        text = "انضمام كـ عامل مبيعات",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "تم تسجيل الدخول بحساب Google:\n$userEmail\n\nأدخل كود الدعوة لمرة واحدة الذي أنشأه المدير (أحمد نوار المامو) للربط الفوري بقاعدة بيانات المتجر المشتركة.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (errorMessage != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = errorMessage,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = code,
                        onValueChange = {
                            code = it.uppercase()
                            if (errorMessage != null) onClearError()
                        },
                        label = { Text("كود الدعوة (مثال: ALM-123456)") },
                        singleLine = true,
                        enabled = !isLoading,
                        isError = errorMessage != null,
                        modifier = Modifier.fillMaxWidth().testTag("worker_invite_input")
                    )
                    Button(
                        onClick = { onSubmitInviteCode(code) },
                        enabled = !isLoading && code.trim().length >= 4,
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("join_worker_button")
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("جاري التحقق والربط...")
                        } else {
                            Text("تفعيل حساب العامل")
                        }
                    }
                    TextButton(
                        onClick = onSignOut,
                        enabled = !isLoading,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text("تسجيل الخروج وتبديل الحساب")
                    }
                }
            }
        }
    }
}

@Composable
fun SuspendedAccountScreen(
    reason: String,
    onRetry: () -> Unit,
    onSignOut: () -> Unit
) {
    Scaffold { innerPadding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(innerPadding).padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            ElevatedCard(shape = RoundedCornerShape(20.dp), modifier = Modifier.widthIn(max = 460.dp)) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Block,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(48.dp)
                    )
                    Text("الحساب موقوف", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(reason, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = onRetry) { Text("إعادة التحقق") }
                        Button(onClick = onSignOut) { Text("خروج") }
                    }
                }
            }
        }
    }
}

@Composable
fun PinLockScreen(
    biometricEnabled: Boolean,
    onVerifyPin: (String, (Boolean) -> Unit) -> Unit,
    onBiometricUnlocked: () -> Unit
) {
    val context = LocalContext.current
    var pin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun launchBiometric() {
        val activity = context as? FragmentActivity ?: return
        val canAuth = BiometricManager.from(context)
            .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK)
        if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) return

        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(context),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onBiometricUnlocked()
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("فتح متجر خردوات المامو")
            .setSubtitle("استخدم البصمة للدخول السريع")
            .setNegativeButtonText("استخدام الرمز")
            .build()
        prompt.authenticate(info)
    }

    LaunchedEffect(biometricEnabled) {
        if (biometricEnabled) launchBiometric()
    }

    Scaffold { innerPadding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(innerPadding).padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            ElevatedCard(shape = RoundedCornerShape(20.dp), modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(44.dp))
                    Text("التطبيق مقفل", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { if (it.length <= 6) { pin = it; errorMsg = null } },
                        label = { Text("أدخل رمز الدخول (PIN)") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        isError = errorMsg != null,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (errorMsg != null) {
                        Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    Button(
                        onClick = {
                            onVerifyPin(pin) { ok ->
                                if (!ok) errorMsg = "رمز الدخول غير صحيح"
                            }
                        },
                        enabled = pin.length >= 4,
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("فتح القفل")
                    }
                    if (biometricEnabled) {
                        OutlinedButton(
                            onClick = { launchBiometric() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Fingerprint, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("الدخول بالبصمة")
                        }
                    }
                }
            }
        }
    }
}
