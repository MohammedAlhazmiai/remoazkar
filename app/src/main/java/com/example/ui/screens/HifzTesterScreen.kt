package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.Ayah
import com.example.data.PreferencesManager
import com.example.data.PreferencesSnapshot
import com.example.data.QuranRepository
import com.example.data.TtsManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class HifzQuizQuestion(
    val promptAyah: Ayah,
    val correctNextAyah: Ayah,
    val options: List<Ayah>
)

private enum class HifzMode(val label: String) {
    SMART_MASK("الإخفاء الذكي"),
    NEXT_AYAH_QUIZ("تحدي إكمال الآية"),
    OPENING_WORDS("أوائل الآيات")
}

/**
 * مختبر حفظ القرآن الذكي (يعمل دون إنترنت على جميع سور وآيات المصحف الـ 6236):
 * 1) وضع الإخفاء الذكي باللمس مع النطق الصوتي لتسميع الآيات.
 * 2) اختبار إكمال الآية التالية لاكتشاف متشابهات ومفاصل الحفظ.
 * 3) وضع أوائل الآيات (تلميح بأول ٣ كلمات من كل آية).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HifzTesterScreen(onBackClick: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { PreferencesManager(context) }
    val snapshot by prefs.snapshotFlow.collectAsStateWithLifecycle(initialValue = PreferencesSnapshot())

    var loaded by remember { mutableStateOf(QuranRepository.isLoaded) }
    LaunchedEffect(Unit) {
        if (!QuranRepository.isLoaded) {
            withContext(Dispatchers.IO) {
                QuranRepository.ensureLoaded(context.applicationContext)
            }
            loaded = QuranRepository.isLoaded
        }
    }

    DisposableEffect(Unit) {
        onDispose { TtsManager.stop() }
    }

    var selectedSurahNumber by rememberSaveable { mutableIntStateOf(67) } // سورة الملك افتراضيًا
    var selectedModeIdx by rememberSaveable { mutableIntStateOf(0) }
    var surahMenuExpanded by remember { mutableStateOf(false) }

    val surahs = remember(loaded) { QuranRepository.surahs.toList() }
    val currentSurah = remember(selectedSurahNumber, loaded) {
        QuranRepository.surah(selectedSurahNumber) ?: surahs.firstOrNull()
    }
    val ayahs = remember(currentSurah?.number, loaded) {
        currentSurah?.let { QuranRepository.ayahsOf(it.number) } ?: emptyList()
    }

    // حالة الإخفاء والإتقان للآيات
    val revealedMap = remember(currentSurah?.number) { mutableStateMapOf<Int, Boolean>() }
    val masteredMap = remember(currentSurah?.number) { mutableStateMapOf<Int, Boolean>() }

    // حالة تحدي إكمال الآية
    var quizSeed by remember { mutableIntStateOf(0) }
    var quizAnsweredCount by rememberSaveable(currentSurah?.number) { mutableIntStateOf(0) }
    var quizCorrectCount by rememberSaveable(currentSurah?.number) { mutableIntStateOf(0) }
    var quizStreak by rememberSaveable(currentSurah?.number) { mutableIntStateOf(0) }
    var selectedOptionKey by remember(quizSeed, currentSurah?.number) { mutableStateOf<String?>(null) }

    val quizQuestion = remember(ayahs, quizSeed, loaded) {
        buildNextAyahQuiz(ayahs)
    }

    val masteredCount = masteredMap.values.count { it }
    val totalAyahs = ayahs.size.coerceAtLeast(1)
    val masteryRatio = masteredCount.toFloat() / totalAyahs.toFloat()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("مختبر حفظ القرآن الذكي", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(
                            "إتقان • متابعة • اختبار فوري دون إنترنت",
                            fontSize = 11.sp,
                            color = Color(0xFFD8EBE0)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF10362B),
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF0E2B22), Color(0xFF133A2E), Color(0xFF0B211A))
                    )
                )
        ) {
            // شريط اختيار السورة والإحصائيات
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xE618473A))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box {
                            FilledTonalButton(
                                onClick = { surahMenuExpanded = true },
                                modifier = Modifier.testTag("hifz_surah_picker_button")
                            ) {
                                Text(
                                    currentSurah?.let { "سورة ${it.name} (${it.ayahCount} آية)" } ?: "اختر سورة",
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.width(4.dp))
                                Icon(Icons.Default.ExpandMore, contentDescription = null)
                            }
                            DropdownMenu(
                                expanded = surahMenuExpanded,
                                onDismissRequest = { surahMenuExpanded = false },
                                modifier = Modifier.heightIn(max = 360.dp)
                            ) {
                                surahs.forEach { s ->
                                    DropdownMenuItem(
                                        text = { Text("${s.number}. سورة ${s.name} (${s.ayahCount})") },
                                        onClick = {
                                            selectedSurahNumber = s.number
                                            surahMenuExpanded = false
                                            quizSeed += 1
                                        }
                                    )
                                }
                            }
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                "أعلى إتقان: ${snapshot.hifzBestScore}%",
                                color = Color(0xFFFFD36A),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "الاختبارات: ${snapshot.hifzSessions}",
                                color = Color(0xFFD8EBE0),
                                fontSize = 11.sp
                            )
                        }
                    }

                    // اختصارات سور المراجعة السريعة
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(1 to "الفاتحة", 18 to "الكهف", 36 to "يس", 55 to "الرحمن", 67 to "الملك", 78 to "النبأ", 112 to "الإخلاص").forEach { (num, label) ->
                            FilterChip(
                                selected = selectedSurahNumber == num,
                                onClick = {
                                    selectedSurahNumber = num
                                    quizSeed += 1
                                },
                                label = { Text(label, fontSize = 11.sp) }
                            )
                        }
                    }

                    if (selectedModeIdx != 1) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("نسبة التثبيت في الجلسة", color = Color(0xFFD8EBE0), fontSize = 11.sp)
                                Text("$masteredCount / ${ayahs.size}", color = Color(0xFFFFD36A), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            LinearProgressIndicator(
                                progress = { masteryRatio.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(8.dp)),
                                color = Color(0xFFFFD36A),
                                trackColor = Color(0x33FFFFFF)
                            )
                        }
                    }
                }
            }

            TabRow(
                selectedTabIndex = selectedModeIdx,
                containerColor = Color(0xFF103328),
                contentColor = Color(0xFFFFD36A)
            ) {
                HifzMode.entries.forEachIndexed { idx, mode ->
                    Tab(
                        selected = selectedModeIdx == idx,
                        onClick = { selectedModeIdx = idx },
                        text = { Text(mode.label, fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        modifier = Modifier.testTag("hifz_mode_tab_$idx")
                    )
                }
            }

            when (HifzMode.entries[selectedModeIdx.coerceIn(HifzMode.entries.indices)]) {
                HifzMode.SMART_MASK -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { ayahs.forEach { revealedMap[it.number] = false } },
                                    modifier = Modifier.weight(1f).testTag("hifz_hide_all_button")
                                ) {
                                    Icon(Icons.Default.VisibilityOff, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("إخفاء الكل", color = Color.White, fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = { ayahs.forEach { revealedMap[it.number] = true } },
                                    modifier = Modifier.weight(1f).testTag("hifz_reveal_all_button")
                                ) {
                                    Icon(Icons.Default.Visibility, contentDescription = null, tint = Color(0xFFFFD36A), modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("إظهار الكل", color = Color(0xFFFFD36A), fontSize = 12.sp)
                                }
                            }
                        }

                        items(ayahs, key = { it.key }) { ayah ->
                            val isRevealed = revealedMap[ayah.number] == true
                            val isMastered = masteredMap[ayah.number] == true
                            val firstWord = ayah.text.split(" ").firstOrNull().orEmpty()
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { revealedMap[ayah.number] = !isRevealed }
                                    .testTag("hifz_ayah_card_${ayah.number}"),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isMastered) Color(0xE6184F3C) else Color(0xE615382E)
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = Color(0x33FFD36A)
                                        ) {
                                            Text(
                                                "آية ${ayah.number}",
                                                color = Color(0xFFFFD36A),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            IconButton(
                                                onClick = { TtsManager.toggle(ayah.text) },
                                                modifier = Modifier.size(40.dp)
                                            ) {
                                                Icon(Icons.Default.VolumeUp, contentDescription = "استماع للآية", tint = Color.White)
                                            }
                                            IconButton(
                                                onClick = {
                                                    val nextVal = !isMastered
                                                    masteredMap[ayah.number] = nextVal
                                                    if (nextVal) {
                                                        val newMastered = masteredMap.values.count { it }
                                                        scope.launch {
                                                            prefs.recordHifzAttempt(newMastered, totalAyahs)
                                                        }
                                                    }
                                                },
                                                modifier = Modifier.size(40.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.CheckCircle,
                                                    contentDescription = "تحديد كمتقنة",
                                                    tint = if (isMastered) Color(0xFF7BE495) else Color(0x66FFFFFF)
                                                )
                                            }
                                        }
                                    }

                                    if (isRevealed) {
                                        Text(
                                            text = ayah.text,
                                            color = Color.White,
                                            fontSize = 18.sp,
                                            lineHeight = 30.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(Color(0x33000000))
                                                .padding(12.dp)
                                        ) {
                                            Text(
                                                text = "$firstWord ... (اضغط لإظهار الآية كاملة)",
                                                color = Color(0xFFBBD6C8),
                                                fontSize = 14.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HifzMode.NEXT_AYAH_QUIZ -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xE6153D31))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Quiz, contentDescription = null, tint = Color(0xFFFFD36A))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            "النتيجة: $quizCorrectCount / $quizAnsweredCount",
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        "سلسلة متتالية: $quizStreak 🔥",
                                        color = Color(0xFFFFD36A),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }

                        if (quizQuestion == null) {
                            item {
                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xE6184437))
                                ) {
                                    Text(
                                        "اختر سورة تحتوي على آيتين فأكثر للبدء في تحدي إكمال الآية.",
                                        color = Color.White,
                                        modifier = Modifier.padding(18.dp),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        } else {
                            item {
                                Card(
                                    shape = RoundedCornerShape(20.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xEE18493A))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            "أكمل الآية التالية بعد الآية رقم ${quizQuestion.promptAyah.number}:",
                                            color = Color(0xFFFFD36A),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                        Text(
                                            quizQuestion.promptAyah.text,
                                            color = Color.White,
                                            fontSize = 19.sp,
                                            lineHeight = 32.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        FilledTonalButton(
                                            onClick = { TtsManager.toggle(quizQuestion.promptAyah.text) }
                                        ) {
                                            Icon(Icons.Default.VolumeUp, contentDescription = null)
                                            Spacer(Modifier.width(6.dp))
                                            Text("استمع للآية")
                                        }
                                    }
                                }
                            }

                            items(quizQuestion.options, key = { it.key }) { option ->
                                val answered = selectedOptionKey != null
                                val isCorrect = option.key == quizQuestion.correctNextAyah.key
                                val isPicked = option.key == selectedOptionKey
                                val bgColor = when {
                                    !answered -> Color(0xE614352B)
                                    isCorrect -> Color(0xFF1E6E46)
                                    isPicked -> Color(0xFF7B2626)
                                    else -> Color(0x9914352B)
                                }

                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !answered) {
                                            selectedOptionKey = option.key
                                            quizAnsweredCount += 1
                                            if (isCorrect) {
                                                quizCorrectCount += 1
                                                quizStreak += 1
                                            } else {
                                                quizStreak = 0
                                            }
                                            scope.launch {
                                                prefs.recordHifzAttempt(quizCorrectCount, quizAnsweredCount)
                                            }
                                        }
                                        .testTag("hifz_quiz_option_${option.number}"),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = bgColor)
                                ) {
                                    Text(
                                        text = option.text,
                                        color = Color.White,
                                        fontSize = 16.sp,
                                        lineHeight = 27.sp,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            }

                            item {
                                AnimatedVisibility(visible = selectedOptionKey != null) {
                                    Button(
                                        onClick = { quizSeed += 1 },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                            .testTag("hifz_quiz_next_button"),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFFFFD36A),
                                            contentColor = Color(0xFF103127)
                                        ),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text("السؤال التالي", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }

                HifzMode.OPENING_WORDS -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xE6163E32))
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Psychology, contentDescription = null, tint = Color(0xFFFFD36A))
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        "يعرض مفتاح بداية كل آية (أول ٣ كلمات) لتدريب الذاكرة على تسلسل الآيات، واضغط للمعاينة الكاملة.",
                                        color = Color(0xFFDCEEE4),
                                        fontSize = 12.sp,
                                        lineHeight = 19.sp
                                    )
                                }
                            }
                        }

                        items(ayahs, key = { "cue_${it.key}" }) { ayah ->
                            val isRevealed = revealedMap[ayah.number] == true
                            val cue = ayah.text.split(" ").take(3).joinToString(" ")
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { revealedMap[ayah.number] = !isRevealed },
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xE614362C))
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(
                                        text = if (isRevealed) "${ayah.number}. ${ayah.text}" else "${ayah.number}. $cue ...",
                                        color = if (isRevealed) Color.White else Color(0xFFFFE59E),
                                        fontSize = if (isRevealed) 17.sp else 16.sp,
                                        lineHeight = 28.sp,
                                        fontWeight = FontWeight.SemiBold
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

private fun buildNextAyahQuiz(ayahs: List<Ayah>): HifzQuizQuestion? {
    if (ayahs.size < 2) return null
    val promptIdx = (0 until ayahs.size - 1).random()
    val promptAyah = ayahs[promptIdx]
    val correctNext = ayahs[promptIdx + 1]

    val sameSurahPool = ayahs.filter { it.key != correctNext.key }.shuffled()
    val globalPool = if (sameSurahPool.size >= 3) {
        emptyList()
    } else {
        QuranRepository.ayahs.filter { it.key != correctNext.key && it.key != promptAyah.key }
            .shuffled()
            .take(4)
    }
    val distractors = (sameSurahPool + globalPool)
        .distinctBy { it.key }
        .take(3)
    val options = (listOf(correctNext) + distractors).shuffled()

    return HifzQuizQuestion(
        promptAyah = promptAyah,
        correctNextAyah = correctNext,
        options = options
    )
}
