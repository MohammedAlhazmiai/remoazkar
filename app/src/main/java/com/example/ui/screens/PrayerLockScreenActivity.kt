package com.example.ui.screens

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.HijriCalendar
import com.example.data.PrayerStore
import com.example.data.PrayerType
import com.example.service.AudioAzkarPlaybackService
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * شاشة قفل الصلاة الكاملة: تظهر عند حلول وقت كل صلاة بالصورة المخصصة لوقتها
 * مع عرض التاريخ الهجري، ودعاء الأذان، والتحكم في صوت الأذان وتعيين خلفية قفل الشاشة.
 */
class PrayerLockScreenActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureLockScreenWindow()

        HijriCalendar.initOffset(applicationContext)

        val prayerId = intent.getStringExtra(EXTRA_PRAYER_TYPE_ID)
        val prayerType = PrayerType.entries.firstOrNull { it.id == prayerId }
            ?: PrayerStore.currentActivePrayer(applicationContext)
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, prayerType.requestCode)
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "حان موعد ${prayerType.notificationTitle}"
        val body = intent.getStringExtra(EXTRA_BODY) ?: prayerType.notificationBody

        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MyApplicationTheme(darkTheme = true) {
                    PrayerLockScreenContent(
                        prayerType = prayerType,
                        title = title,
                        body = body,
                        onMuteAdhan = {
                            stopAdhanAudio()
                        },
                        onDismiss = {
                            stopAdhanAudio()
                            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                            nm?.cancel(notificationId)
                            finish()
                        }
                    )
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun configureLockScreenWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun stopAdhanAudio() {
        runCatching {
            startService(
                Intent(this, AudioAzkarPlaybackService::class.java).apply {
                    action = AudioAzkarPlaybackService.ACTION_STOP
                }
            )
        }
    }

    companion object {
        const val EXTRA_PRAYER_TYPE_ID = "extra_prayer_type_id"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val EXTRA_TITLE = "extra_prayer_title"
        const val EXTRA_BODY = "extra_prayer_body"

        fun createIntent(
            context: Context,
            prayerType: PrayerType,
            notificationId: Int,
            title: String,
            body: String
        ): Intent = Intent(context, PrayerLockScreenActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_PRAYER_TYPE_ID, prayerType.id)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_BODY, body)
        }
    }
}

@Composable
private fun PrayerLockScreenContent(
    prayerType: PrayerType,
    title: String,
    body: String,
    onMuteAdhan: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawableRes = remember(prayerType) { PrayerStore.drawableForPrayer(prayerType) }
    val locationName = remember { PrayerStore.locationName(context) }
    val hijriToday = remember { HijriCalendar.today().formatted }

    var timeText by remember { mutableStateOf("") }
    var muted by remember { mutableStateOf(false) }
    var settingWallpaper by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val fmt = SimpleDateFormat("hh:mm a", Locale("ar"))
        while (true) {
            timeText = fmt.format(Date())
            delay(1000L)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = drawableRes),
            contentDescription = prayerType.notificationTitle,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color(0x9906120D),
                        0.42f to Color(0x3D06120D),
                        1f to Color(0xE6050F0B)
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0x88102A20),
                    contentColor = Color(0xFFFFE082)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Default.LocationOn,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            "$hijriToday • $locationName",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = timeText,
                    fontSize = 48.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(Color(0x55FFD36A)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Mosque,
                        contentDescription = null,
                        tint = Color(0xFFFFD36A),
                        modifier = Modifier.size(38.dp)
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = title,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = body,
                    fontSize = 15.sp,
                    color = Color(0xFFE7F2EC),
                    textAlign = TextAlign.Center,
                    lineHeight = 24.sp
                )
                Spacer(Modifier.height(16.dp))
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xAA0E261E))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "دعاء ما بعد الأذان",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFFD36A)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "اللَّهُمَّ رَبَّ هَذِهِ الدَّعْوَةِ التَّامَّةِ، وَالصَّلَاةِ الْقَائِمَةِ، آتِ مُحَمَّدًا الْوَسِيلَةَ وَالْفَضِيلَةَ، وَابْعَثْهُ مَقَامًا مَحْمُودًا الَّذِي وَعَدْتَهُ.",
                            fontSize = 13.sp,
                            color = Color.White,
                            lineHeight = 22.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("prayer_lock_dismiss_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFFFD36A),
                        contentColor = Color(0xFF10241C)
                    )
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("حيّ على الصلاة — إغلاق", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            muted = true
                            onMuteAdhan()
                        },
                        enabled = !muted,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("prayer_lock_mute_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                    ) {
                        Icon(Icons.Default.VolumeOff, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (muted) "تم الكتم" else "كتم الأذان", fontSize = 13.sp)
                    }

                    OutlinedButton(
                        onClick = {
                            if (!settingWallpaper) {
                                settingWallpaper = true
                                scope.launch {
                                    val ok = withContext(Dispatchers.IO) {
                                        PrayerStore.applySystemLockWallpaper(context, prayerType)
                                    }
                                    settingWallpaper = false
                                    Toast.makeText(
                                        context,
                                        if (ok) "تم تعيين صورة ${prayerType.notificationTitle} لخلفية قفل الشاشة"
                                        else "تعذّر تعيين خلفية النظام على هذا الجهاز",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("prayer_lock_set_wallpaper_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFFD36A))
                    ) {
                        Icon(Icons.Default.Wallpaper, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("تثبيت بالقفل", fontSize = 13.sp)
                    }
                }
            }
        }
    }
}
