package com.personal.voidlauncher.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.voidlauncher.shef.MessageApp
import com.personal.voidlauncher.shef.MessageTone
import com.personal.voidlauncher.shef.ShefAction
import com.personal.voidlauncher.shef.ShefChatMessage
import com.personal.voidlauncher.shef.ShefContact
import com.personal.voidlauncher.shef.ShefOfflineParser
import com.personal.voidlauncher.shef.ShefVolumeLimiter
import com.personal.voidlauncher.shef.SmartMessageDraft
import com.personal.voidlauncher.ui.theme.VoidPalette
import com.personal.voidlauncher.ui.theme.VoidPalettes

@Composable
fun ShefSheet(
    themePaletteId: String,
    messages: List<ShefChatMessage>,
    pendingAction: ShefAction?,
    isBusy: Boolean,
    isFlashlightOn: Boolean,
    apiKey: String,
    earbudsName: String,
    earbudsMaxPercent: Int,
    earbudsLimitEnabled: Boolean,
    contacts: List<ShefContact>,
    onAddContact: (ShefContact) -> Unit,
    onDeleteContact: (String) -> Unit,
    onSend: (String) -> Unit,
    onToggleFlashlight: () -> Unit,
    onSelectMessageTone: (Long, MessageTone) -> Unit,
    onOpenDraftPrefilled: (SmartMessageDraft) -> Unit,
    onSendDraftDirect: (SmartMessageDraft) -> Unit,
    onConfirmPending: () -> Unit,
    onCancelPending: () -> Unit,
    onEmergencyStop: () -> Unit,
    onSaveApiKey: (String) -> Unit,
    onSaveEarbudsConfig: (Boolean, String, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val pal = remember(themePaletteId) { VoidPalettes.byId(themePaletteId) }
    val context = LocalContext.current

    var input by remember { mutableStateOf("") }
    var showConfig by remember { mutableStateOf(false) }

    // Built-in instant Stopwatch (so tapping "Stopwatch" never opens Timer tab)
    var showStopwatch by remember { mutableStateOf(false) }
    var swRunning by remember { mutableStateOf(false) }
    var swElapsedMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(swRunning) {
        while (swRunning) {
            delay(100L)
            swElapsedMs += 100L
        }
    }

    var draftKey by remember(apiKey) { mutableStateOf(apiKey) }
    var draftBtName by remember(earbudsName) { mutableStateOf(earbudsName) }
    var draftCap by remember(earbudsMaxPercent) { mutableFloatStateOf(earbudsMaxPercent.toFloat()) }
    var draftEnabled by remember(earbudsLimitEnabled) { mutableStateOf(earbudsLimitEnabled) }

    // Contact Pool form state
    var cName by remember { mutableStateOf("") }
    var cAliases by remember { mutableStateOf("") }
    var cTarget by remember { mutableStateOf("") }
    var cApp by remember { mutableStateOf(MessageApp.WHATSAPP) }
    var cIsGroup by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val quickChips = listOf(
        "Favorit mahnılar",
        "Bugünkü işlər",
        "Status",
        "Stopwatch",
        "settings apps",
        "WiFi",
        "Kömək",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(onClick = onDismiss),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 40.dp)
                .navigationBarsPadding()
                .imePadding()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(pal.surface)
                .border(
                    width = 1.dp,
                    color = pal.border,
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                )
                .clickable(enabled = false, onClick = {})
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(pal.accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = pal.accent,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Shef",
                        color = pal.textPrimary,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = if (apiKey.isBlank()) "Oflayn rejim (havuz: ${contacts.size} kontakt)" else "Hibrid rejim (havuz: ${contacts.size} kontakt)",
                        color = pal.textSecondary,
                        fontSize = 11.sp,
                    )
                }
                IconButton(onClick = onEmergencyStop) {
                    Icon(
                        imageVector = Icons.Rounded.Stop,
                        contentDescription = "STOP",
                        tint = Color(0xFFE5534B),
                    )
                }
                IconButton(onClick = { showConfig = !showConfig }) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Shef ayarları",
                        tint = if (showConfig) pal.accent else pal.textSecondary,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Bağla",
                        tint = pal.textSecondary,
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            if (showConfig) {
                val connectedBt = remember(showConfig) { ShefVolumeLimiter.connectedBluetoothNames(context) }
                val currentVolPct = remember(showConfig) { ShefVolumeLimiter.currentMusicPercent(context) }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState())
                        .clip(RoundedCornerShape(18.dp))
                        .background(pal.cardElevated)
                        .border(1.dp, pal.border, RoundedCornerShape(18.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // --- Kontakt Havuzu ---
                    Text(
                        text = "Kontakt Havuzu (${contacts.size})",
                        color = pal.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Mesajlar yalnız bu siyahıdakı insanlara və qruplara göndərilir. WhatsApp üçün nömrə (məs. 994501234567), Telegram üçün @username yaz.",
                        color = pal.textSecondary,
                        fontSize = 11.sp,
                    )

                    contacts.forEach { c ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(pal.surface)
                                .border(1.dp, pal.border, RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${c.name}${if (c.isGroup) " (Qrup)" else ""}",
                                    color = pal.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = "${c.app.label}${if (c.target.isNotBlank()) " • ${c.target}" else " • bildirişdən cavab"}",
                                    color = pal.textSecondary,
                                    fontSize = 10.sp,
                                )
                            }
                            IconButton(
                                onClick = { onDeleteContact(c.id) },
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Sil",
                                    tint = pal.textSecondary,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = cName,
                            onValueChange = { cName = it },
                            singleLine = true,
                            label = { Text("Ad", fontSize = 11.sp) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = pal.accent,
                                unfocusedBorderColor = pal.border,
                                focusedTextColor = pal.textPrimary,
                                unfocusedTextColor = pal.textPrimary,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = cAliases,
                            onValueChange = { cAliases = it },
                            singleLine = true,
                            label = { Text("Alias (ixtiyari)", fontSize = 11.sp) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = pal.accent,
                                unfocusedBorderColor = pal.border,
                                focusedTextColor = pal.textPrimary,
                                unfocusedTextColor = pal.textPrimary,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                    }

                    OutlinedTextField(
                        value = cTarget,
                        onValueChange = { cTarget = it },
                        singleLine = true,
                        label = {
                            Text(
                                if (cApp == MessageApp.WHATSAPP) "Nömrə (məs. 994501234567)" else "@username",
                                fontSize = 11.sp,
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = pal.accent,
                            unfocusedBorderColor = pal.border,
                            focusedTextColor = pal.textPrimary,
                            unfocusedTextColor = pal.textPrimary,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MessageApp.entries.forEach { app ->
                                val selected = cApp == app
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (selected) pal.accent.copy(alpha = 0.2f) else pal.surface)
                                        .border(1.dp, if (selected) pal.accent else pal.border, RoundedCornerShape(50))
                                        .clickable { cApp = app }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                ) {
                                    Text(app.label, color = pal.textPrimary, fontSize = 11.sp)
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (cIsGroup) pal.accent.copy(alpha = 0.2f) else pal.surface)
                                    .border(1.dp, if (cIsGroup) pal.accent else pal.border, RoundedCornerShape(50))
                                    .clickable { cIsGroup = !cIsGroup }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Text("Qrup", color = pal.textPrimary, fontSize = 11.sp)
                            }
                        }
                        TextButton(
                            enabled = cName.isNotBlank(),
                            onClick = {
                                onAddContact(
                                    ShefContact(
                                        name = cName.trim(),
                                        aliases = cAliases.trim(),
                                        app = cApp,
                                        target = cTarget.trim(),
                                        isGroup = cIsGroup,
                                    )
                                )
                                cName = ""
                                cAliases = ""
                                cTarget = ""
                                cIsGroup = false
                            },
                        ) {
                            Text("Əlavə et", color = pal.accent, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    HorizontalDivider(color = pal.border)

                    // --- Gemini API Key ---
                    Text(
                        text = "Gemini Flash API Açarı (ixtiyari)",
                        color = pal.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    OutlinedTextField(
                        value = draftKey,
                        onValueChange = { draftKey = it },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        placeholder = { Text("AQ....", fontSize = 12.sp) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = pal.accent,
                            unfocusedBorderColor = pal.border,
                            focusedTextColor = pal.textPrimary,
                            unfocusedTextColor = pal.textPrimary,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = { onSaveApiKey(draftKey.trim()) }) {
                            Text("Açarı yadda saxla", color = pal.accent)
                        }
                    }

                    HorizontalDivider(color = pal.border)

                    // --- Earbuds Volume Limiter ---
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Qulaqcıq səs limiti",
                                color = pal.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = "Cari səs: $currentVolPct% • Qoşulu: ${connectedBt.joinToString().ifBlank { "yoxdur" }}",
                                color = pal.textSecondary,
                                fontSize = 11.sp,
                            )
                        }
                        Switch(
                            checked = draftEnabled,
                            onCheckedChange = { draftEnabled = it },
                        )
                    }

                    OutlinedTextField(
                        value = draftBtName,
                        onValueChange = { draftBtName = it },
                        singleLine = true,
                        label = { Text("Bluetooth adı (boş = hamısı)", fontSize = 11.sp) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = pal.accent,
                            unfocusedBorderColor = pal.border,
                            focusedTextColor = pal.textPrimary,
                            unfocusedTextColor = pal.textPrimary,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Max: ${draftCap.toInt()}%",
                            color = pal.textPrimary,
                            fontSize = 12.sp,
                            modifier = Modifier.width(68.dp),
                        )
                        Slider(
                            value = draftCap,
                            onValueChange = { draftCap = it },
                            valueRange = 10f..100f,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(
                            onClick = {
                                onSaveEarbudsConfig(draftEnabled, draftBtName.trim(), draftCap.toInt())
                                showConfig = false
                            },
                        ) {
                            Text("Limiti tətbiq et", color = pal.accent)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            // Messages list
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(min = 120.dp, max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (messages.isEmpty()) {
                    item {
                        Text(
                            text = "Oflayn nümunələr (AZ / EN): \"favorit mahnıları oxut\", \"play favorites\", \"status\", \"20% of 500\", \"bugünkü işlər\", \"battery\", \"kömək\"",
                            color = pal.textSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    }
                } else {
                    items(messages, key = { it.id }) { msg ->
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(
                                            when {
                                                msg.isUser -> pal.accent.copy(alpha = 0.22f)
                                                msg.isError -> Color(0xFFE5534B).copy(alpha = 0.16f)
                                                else -> pal.cardElevated
                                            }
                                        )
                                        .border(1.dp, pal.border, RoundedCornerShape(16.dp))
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = msg.text,
                                        color = pal.textPrimary,
                                        fontSize = 13.sp,
                                    )
                                }
                            }

                            if (msg.messageDraft != null) {
                                ShefMessageDraftCard(
                                    pal = pal,
                                    draft = msg.messageDraft,
                                    onToneSelected = { tone -> onSelectMessageTone(msg.id, tone) },
                                    onOpenPrefilled = { onOpenDraftPrefilled(msg.messageDraft) },
                                    onSendDirect = { onSendDraftDirect(msg.messageDraft) },
                                )
                            }
                        }
                    }
                }
            }

            if (pendingAction != null) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(pal.cardElevated)
                        .border(1.dp, pal.accent, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Təsdiq gözləyir",
                        color = pal.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Row {
                        TextButton(onClick = onCancelPending) {
                            Text("Ləğv", color = pal.textSecondary)
                        }
                        TextButton(onClick = onConfirmPending) {
                            Text("Təsdiqlə", color = pal.accent, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            if (showStopwatch) {
                val mins = (swElapsedMs / 60_000L)
                val secs = (swElapsedMs / 1_000L) % 60L
                val tenths = (swElapsedMs % 1_000L) / 100L
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(pal.cardElevated)
                        .border(1.dp, pal.accent.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = "Stopwatch",
                            color = pal.textSecondary,
                            fontSize = 11.sp,
                        )
                        Text(
                            text = "%02d:%02d.%d".format(mins, secs, tenths),
                            color = pal.textPrimary,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { swRunning = !swRunning }) {
                            Text(if (swRunning) "Pauza" else "Başlat", color = pal.accent, fontWeight = FontWeight.SemiBold)
                        }
                        TextButton(onClick = {
                            swRunning = false
                            swElapsedMs = 0L
                        }) {
                            Text("Sıfırla", color = pal.textSecondary)
                        }
                        IconButton(onClick = {
                            swRunning = false
                            showStopwatch = false
                        }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Bağla", tint = pal.textSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (isFlashlightOn) pal.accent.copy(alpha = 0.22f) else pal.cardElevated)
                        .border(1.dp, if (isFlashlightOn) pal.accent else pal.border, RoundedCornerShape(50))
                        .clickable { onToggleFlashlight() }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = if (isFlashlightOn) Icons.Rounded.FlashlightOff else Icons.Rounded.FlashlightOn,
                        contentDescription = null,
                        tint = if (isFlashlightOn) pal.accent else pal.textPrimary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = if (isFlashlightOn) "Fənəri söndür" else "Fənəri yandır",
                        color = pal.textPrimary,
                        fontSize = 12.sp,
                    )
                }

                quickChips.forEach { chip ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (chip == "Stopwatch" && showStopwatch) pal.accent.copy(alpha = 0.22f) else pal.cardElevated)
                            .border(1.dp, if (chip == "Stopwatch" && showStopwatch) pal.accent else pal.border, RoundedCornerShape(50))
                            .clickable {
                                if (chip == "Stopwatch") {
                                    showStopwatch = true
                                } else {
                                    onSend(chip)
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(text = chip, color = pal.textPrimary, fontSize = 12.sp)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    singleLine = true,
                    placeholder = { Text("Shef-ə əmr yaz...", fontSize = 13.sp) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            val trimmed = input.trim()
                            if (trimmed.isNotEmpty() && !isBusy) {
                                if (ShefOfflineParser.parse(trimmed).singleOrNull() is ShefAction.OpenStopwatch) {
                                    showStopwatch = true
                                } else {
                                    onSend(trimmed)
                                }
                                input = ""
                            }
                        }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = pal.accent,
                        unfocusedBorderColor = pal.border,
                        focusedTextColor = pal.textPrimary,
                        unfocusedTextColor = pal.textPrimary,
                    ),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(pal.accent)
                        .clickable(enabled = input.isNotBlank() && !isBusy) {
                            val trimmed = input.trim()
                            if (ShefOfflineParser.parse(trimmed).singleOrNull() is ShefAction.OpenStopwatch) {
                                showStopwatch = true
                            } else {
                                onSend(trimmed)
                            }
                            input = ""
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Send,
                            contentDescription = "Göndər",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShefMessageDraftCard(
    pal: VoidPalette,
    draft: SmartMessageDraft,
    onToneSelected: (MessageTone) -> Unit,
    onOpenPrefilled: () -> Unit,
    onSendDirect: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(pal.cardElevated)
            .border(1.dp, pal.border, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${draft.recipientName}${if (draft.isGroup) " (Qrup)" else ""}",
                color = pal.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(pal.accent.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = draft.app.label,
                    color = pal.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MessageTone.entries.forEach { tone ->
                val selected = tone == draft.selectedTone
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) pal.accent.copy(alpha = 0.18f) else pal.surface)
                        .border(1.dp, if (selected) pal.accent else pal.border, RoundedCornerShape(50))
                        .clickable { onToneSelected(tone) }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = if (selected) "•" else "°",
                        color = if (selected) pal.accent else pal.textSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = tone.shortLabel,
                        color = if (selected) pal.textPrimary else pal.textSecondary,
                        fontSize = 12.sp,
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(pal.surface)
                .border(1.dp, pal.border.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                .padding(11.dp),
        ) {
            AnimatedContent(
                targetState = draft.selectedTone,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "shef_msg_variant",
            ) { tone ->
                Text(
                    text = draft.variants[tone] ?: draft.variants[MessageTone.RAW].orEmpty(),
                    color = pal.textPrimary,
                    fontSize = 13.sp,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onOpenPrefilled,
                modifier = Modifier.weight(1f),
            ) {
                Text("Özüm göndərim", fontSize = 11.sp, maxLines = 1, color = pal.textPrimary)
            }
            Button(
                onClick = onSendDirect,
                colors = ButtonDefaults.buttonColors(containerColor = pal.accent),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = if (draft.canReplyDirectly) "Birbaşa göndər" else "Tətbiqdə aç",
                    fontSize = 11.sp,
                    maxLines = 1,
                    color = Color.White,
                )
            }
        }

        if (!draft.canReplyDirectly) {
            Text(
                text = "Bank təhlükəsizliyi üçün birbaşa göndərmə yalnız aktiv bildirişlərə cavabda işləyir.",
                color = pal.textSecondary,
                fontSize = 10.sp,
            )
        }
    }
}
