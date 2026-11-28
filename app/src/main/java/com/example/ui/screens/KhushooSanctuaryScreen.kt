package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.PreferencesManager
import com.example.data.PreferencesSnapshot
import com.example.data.TtsManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class KhushooPreset(
    val id: String,
    val title: String,
    val phases: List<Pair<String, String>>,
    val reflection: String
)

private val khushooPresets = listOf(
    KhushooPreset(
        id = "baqiyat",
        title = "الباقيات الصالحات",
        phases = listOf(
            "شهيق هادئ" to "سُبْحَانَ اللَّهِ",
            "ثبات وطمأنينة" to "وَالْحَمْدُ لِلَّهِ",
            "زفير مطمئن" to "وَلَا إِلَٰهَ إِلَّا اللَّهُ",
            "سكون القلب" to "وَاللَّهُ أَكْبَرُ"
        ),
        reflection = "أَلَا بِذِكْرِ اللَّهِ تَطْمَئِنُّ الْقُلُوبُ — اجعل كل نفَس يجمع قلبك مع الله."
    ),
    KhushooPreset(
        id = "istighfar",
        title = "الاستغفار والسكينة",
        phases = listOf(
            "شهيق هادئ" to "أَسْتَغْفِرُ اللَّهَ الْعَظِيمَ",
            "ثبات وطمأنينة" to "الَّذِي لَا إِلَٰهَ إِلَّا هُوَ",
            "زفير مطمئن" to "الْحَيَّ الْقَيُّومَ",
            "سكون القلب" to "وَأَتُوبُ إِلَيْهِ"
        ),
        reflection = "من لزم الاستغفار جعل الله له من كل همٍّ فرجًا ومن كل ضيقٍ مخرجًا."
    ),
    KhushooPreset(
        id = "salawat",
        title = "الصلاة على النبي ﷺ",
        phases = listOf(
            "شهيق هادئ" to "اللَّهُمَّ صَلِّ وَسَلِّمْ",
            "ثبات وطمأنينة" to "عَلَى نَبِيِّنَا مُحَمَّدٍ",
            "زفير مطمئن" to "وَعَلَى آلِهِ وَصَحْبِهِ",
            "سكون القلب" to "صَلَاةً تَمْلَأُ الْقَلْبَ نُورًا"
        ),
        reflection = "من صلى عليَّ صلاةً صلى الله عليه بها عشرًا — طمأنينة وبركة في العمر."
    ),
    KhushooPreset(
        id = "hawqalah",
        title = "تفويض الأمر لله",
        phases = listOf(
            "شهيق هادئ" to "لَا حَوْلَ وَلَا قُوَّةَ",
            "ثبات وطمأنينة" to "إِلَّا بِاللَّهِ الْعَلِيِّ الْعَظِيمِ",
            "زفير مطمئن" to "حَسْبُنَا اللَّهُ وَنِعْمَ الْوَكِيلُ",
            "سكون القلب" to "إِلَيْهِ نُفَوِّضُ أَمْرَنَا"
        ),
        reflection = "كنز من كنوز الجنة وراحة لمن أثقلته هموم الدنيا."
    )
)

/**
 * خلوة السكينة والذكر:
 * تجربة حصرية تجمع بين التوقيت التنفسي الهادئ (16 ثانية للدورة) والأذكار المأثورة
 * مع عداد تسبيح لمسي وتوثيق دقائق الخلوة اليومية.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun KhushooSanctuaryScreen(onBackClick: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val prefs = remember { PreferencesManager(context) }
    val snapshot by prefs.snapshotFlow.collectAsStateWithLifecycle(initialValue = PreferencesSnapshot())

    var selectedPresetIdx by rememberSaveable { mutableIntStateOf(0) }
    var selectedMinutes by rememberSaveable { mutableIntStateOf(5) }
    var remainingSeconds by rememberSaveable { mutableIntStateOf(5 * 60) }
    var isRunning by rememberSaveable { mutableStateOf(false) }
    var sessionTasbeehCount by rememberSaveable { mutableIntStateOf(0) }
    var elapsedCycleSecond by rememberSaveable { mutableIntStateOf(0) }
    var sessionRecordedBanner by remember { mutableStateOf<String?>(null) }

    val preset = khushooPresets[selectedPresetIdx.coerceIn(khushooPresets.indices)]
    val phaseIndex = (elapsedCycleSecond / 4) % 4
    val phaseSecondRemaining = 4 - (elapsedCycleSecond % 4)
    val currentPhase = preset.phases[phaseIndex]

    DisposableEffect(Unit) {
        onDispose {
            TtsManager.stop()
        }
    }

    LaunchedEffect(isRunning, selectedMinutes) {
        if (!isRunning) return@LaunchedEffect
        while (isRunning && remainingSeconds > 0) {
            delay(1_000L)
            remainingSeconds -= 1
            elapsedCycleSecond = (elapsedCycleSecond + 1) % 16
        }
        if (isRunning && remainingSeconds <= 0) {
            isRunning = false
            prefs.recordKhushooSession(selectedMinutes)
            sessionRecordedBanner = "تقبل الله خلوتك — أُضيفت $selectedMinutes دقائق إلى سجل السكينة"
        }
    }

    val haloTransition = rememberInfiniteTransition(label = "khushoo_halo")
    val idlePulse by haloTransition.animateFloat(
        initialValue = 0.86f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "idle_pulse"
    )

    val phaseScaleTarget = when (phaseIndex) {
        0 -> 0.72f + ((elapsedCycleSecond % 4) + 1) * 0.085f // شهيق متصاعد
        1 -> 1.06f                                           // ثبات
        2 -> 1.06f - ((elapsedCycleSecond % 4) + 1) * 0.08f  // زفير هادئ
        else -> 0.74f                                        // سكون
    }
    val visualScale = if (isRunning) phaseScaleTarget else idlePulse

    val minsText = String.format("%02d", remainingSeconds / 60)
    val secsText = String.format("%02d", remainingSeconds % 60)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("خلوة السكينة والذكر", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("تنفس هادئ متصل بالذكر المأثور", fontSize = 11.sp, color = Color(0xFFD8EBE0))
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val phrase = preset.phases.joinToString("، ") { it.second }
                            TtsManager.toggle(phrase)
                        }
                    ) {
                        Icon(Icons.Default.VolumeUp, contentDescription = "استماع للذكر")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF0E2F26),
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                    actionIconContentColor = Color.White
                )
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF0B241E),
                            Color(0xFF10352C),
                            Color(0xFF0A1D18)
                        )
                    )
                )
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xCC174438))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("سجل الخلوة الإيمانية", fontSize = 12.sp, color = Color(0xFFFFD36A), fontWeight = FontWeight.Bold)
                                Text(
                                    "${snapshot.khushooSessions} جلسة مكتملة • ${snapshot.khushooMinutes} دقيقة سكينة",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0x33FFD36A)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.SelfImprovement, contentDescription = null, tint = Color(0xFFFFD36A), modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("$sessionTasbeehCount", color = Color(0xFFFFE59E), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }
                            }
                        }
                    }
                }

                if (sessionRecordedBanner != null) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF1B5E3F))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFFFFD36A))
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    sessionRecordedBanner ?: "",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                // الهالة التفاعلية للتنفس والذكر
                item {
                    Card(
                        shape = RoundedCornerShape(26.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xB30D2B23))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 22.dp, horizontal = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "$minsText:$secsText",
                                fontSize = 34.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFFE49D)
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = currentPhase.first + if (isRunning) " • $phaseSecondRemaining ث" else " • اضغط الدائرة للتسبيح",
                                fontSize = 13.sp,
                                color = Color(0xFFD0E7DB),
                                fontWeight = FontWeight.Medium
                            )

                            Spacer(Modifier.height(16.dp))

                            Box(
                                modifier = Modifier
                                    .size(230.dp)
                                    .clip(CircleShape)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        sessionTasbeehCount += 1
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    .testTag("khushoo_breathing_circle"),
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val center = Offset(size.width / 2f, size.height / 2f)
                                    val maxR = size.minDimension / 2f
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            listOf(
                                                Color(0x55FFD36A),
                                                Color(0x221E7B5F),
                                                Color.Transparent
                                            ),
                                            center = center,
                                            radius = maxR * visualScale
                                        ),
                                        radius = maxR * visualScale,
                                        center = center
                                    )
                                    drawCircle(
                                        color = Color(0x88FFD36A),
                                        radius = maxR * (0.78f * visualScale),
                                        center = center,
                                        style = Stroke(width = 3.dp.toPx())
                                    )
                                    drawCircle(
                                        color = Color(0xEE14473A),
                                        radius = maxR * 0.62f,
                                        center = center
                                    )
                                }

                                Column(
                                    modifier = Modifier.padding(horizontal = 20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    AnimatedContent(
                                        targetState = currentPhase.second,
                                        transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(250)) },
                                        label = "khushoo_phrase"
                                    ) { dhikrLine ->
                                        Text(
                                            text = dhikrLine,
                                            color = Color.White,
                                            fontSize = 19.sp,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center,
                                            lineHeight = 28.sp
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "تسبيح الجلسة: $sessionTasbeehCount",
                                        color = Color(0xFFFFD36A),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            Spacer(Modifier.height(18.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        sessionRecordedBanner = null
                                        if (remainingSeconds <= 0) {
                                            remainingSeconds = selectedMinutes * 60
                                        }
                                        isRunning = !isRunning
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .testTag("khushoo_play_pause_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFFFFD36A),
                                        contentColor = Color(0xFF12362B)
                                    ),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isRunning) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = null
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        if (isRunning) "إيقاف مؤقت" else "بدء الخلوة",
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                OutlinedButton(
                                    onClick = {
                                        isRunning = false
                                        remainingSeconds = selectedMinutes * 60
                                        elapsedCycleSecond = 0
                                        sessionRecordedBanner = null
                                    },
                                    modifier = Modifier
                                        .height(50.dp)
                                        .testTag("khushoo_reset_button"),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = "إعادة ضبط", tint = Color.White)
                                }
                            }

                            if (sessionTasbeehCount > 0 || remainingSeconds < selectedMinutes * 60) {
                                Spacer(Modifier.height(10.dp))
                                FilledTonalButton(
                                    onClick = {
                                        val elapsedMins = (((selectedMinutes * 60) - remainingSeconds) / 60).coerceAtLeast(1)
                                        isRunning = false
                                        scope.launch {
                                            prefs.recordKhushooSession(elapsedMins)
                                            sessionRecordedBanner = "تم حفظ جلسة الخلوة ($elapsedMins دقيقة و $sessionTasbeehCount تسبيحة)"
                                            remainingSeconds = selectedMinutes * 60
                                            elapsedCycleSecond = 0
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("khushoo_finish_save_button")
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("إنهاء وحفظ ثمار الخلوة")
                                }
                            }
                        }
                    }
                }

                // اختيار مدة الخلوة
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xCC133A30))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("مدة الخلوة (بالدقائق)", color = Color(0xFFFFD36A), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(3, 5, 10, 15).forEach { mins ->
                                    FilterChip(
                                        selected = selectedMinutes == mins,
                                        onClick = {
                                            selectedMinutes = mins
                                            isRunning = false
                                            remainingSeconds = mins * 60
                                            elapsedCycleSecond = 0
                                        },
                                        label = { Text("$mins دقائق") },
                                        modifier = Modifier.testTag("khushoo_duration_$mins")
                                    )
                                }
                            }
                        }
                    }
                }

                // اختيار ورد الذكر والتفكر
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xCC133A30))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("ورد السكينة المختار", color = Color(0xFFFFD36A), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                khushooPresets.forEachIndexed { idx, item ->
                                    FilterChip(
                                        selected = selectedPresetIdx == idx,
                                        onClick = {
                                            selectedPresetIdx = idx
                                            elapsedCycleSecond = 0
                                        },
                                        label = { Text(item.title) },
                                        modifier = Modifier.testTag("khushoo_preset_${item.id}")
                                    )
                                }
                            }
                            Text(
                                text = preset.reflection,
                                color = Color(0xFFD8EBE0),
                                fontSize = 12.sp,
                                lineHeight = 20.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
