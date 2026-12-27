package com.personal.voidlauncher.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.personal.voidlauncher.shef.ShefAction
import com.personal.voidlauncher.shef.ShefChatMessage
import com.personal.voidlauncher.shef.ShefVolumeLimiter
import com.personal.voidlauncher.ui.theme.VoidPalettes

@Composable
fun ShefSheet(
    themePaletteId: String,
    messages: List<ShefChatMessage>,
    pendingAction: ShefAction?,
    isBusy: Boolean,
    apiKey: String,
    earbudsName: String,
    earbudsMaxPercent: Int,
    earbudsLimitEnabled: Boolean,
    onSend: (String) -> Unit,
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

    var draftKey by remember(apiKey) { mutableStateOf(apiKey) }
    var draftBtName by remember(earbudsName) { mutableStateOf(earbudsName) }
    var draftCap by remember(earbudsMaxPercent) { mutableFloatStateOf(earbudsMaxPercent.toFloat()) }
    var draftEnabled by remember(earbudsLimitEnabled) { mutableStateOf(earbudsLimitEnabled) }

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val quickChips = listOf(
        "Dərs rejimi",
        "Fənər yandır",
        "Fənər söndür",
        "WiFi",
        "Bu tətbiqi sil",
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
                .padding(top = 48.dp)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(pal.surface)
                .border(
                    width = 1.dp,
                    color = pal.border,
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                )
                .clickable(enabled = false, onClick = {})
                .navigationBarsPadding()
                .imePadding()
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
                        text = if (apiKey.isBlank()) "Oflayn rejim (API açarı boşdur)" else "Hibrid rejim (oflayn + Gemini Flash)",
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

            Spacer(Modifier.height(10.dp))

            if (showConfig) {
                val connectedBt = remember(showConfig) { ShefVolumeLimiter.connectedBluetoothNames(context) }
                val currentVolPct = remember(showConfig) { ShefVolumeLimiter.currentMusicPercent(context) }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(pal.cardElevated)
                        .border(1.dp, pal.border, RoundedCornerShape(18.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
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
                        placeholder = { Text("AIza...", fontSize = 12.sp) },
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
                    .height(220.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (messages.isEmpty()) {
                    item {
                        Text(
                            text = "Nümunələr: \"Telegram aç\", \"not: SQL təkrar\", \"fizika eledim\", \"bu tətbiqi sil\", \"dərs rejimi\"",
                            color = pal.textSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    }
                } else {
                    items(messages, key = { it.id }) { msg ->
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
                    }
                }
            }

            // Confirmation card for destructive actions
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

            Spacer(Modifier.height(8.dp))

            // Quick command chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                quickChips.forEach { chip ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(pal.cardElevated)
                            .border(1.dp, pal.border, RoundedCornerShape(50))
                            .clickable { onSend(chip) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(text = chip, color = pal.textPrimary, fontSize = 12.sp)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Input bar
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
                            if (input.isNotBlank() && !isBusy) {
                                onSend(input)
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
                            onSend(input)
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
