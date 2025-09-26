package com.example.myapplication.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.Priority
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.BitmapDescriptor
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.util.TypedValue
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.tasks.await

// Basit bir emoji tabanlı otobüs sticker'ı üretir (file-level helper)
private fun createBusEmojiDescriptor(context: android.content.Context, sizeDp: Int = 36): com.google.android.gms.maps.model.BitmapDescriptor {
    val sizePx = android.util.TypedValue.applyDimension(
        android.util.TypedValue.COMPLEX_UNIT_DIP,
        sizeDp.toFloat(),
        context.resources.displayMetrics
    ).toInt()
    val bitmap = android.graphics.Bitmap.createBitmap(sizePx, sizePx, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    val bgPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#F59E0B") // amber
        style = android.graphics.Paint.Style.FILL
    }
    val textPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sizePx * 0.7f
        textAlign = android.graphics.Paint.Align.LEFT
    }
    canvas.drawCircle(sizePx / 2f, sizePx / 2f, sizePx / 2.0f, bgPaint)
    val emoji = "🚌"
    val bounds = android.graphics.Rect()
    textPaint.getTextBounds(emoji, 0, emoji.length, bounds)
    val x = (sizePx - bounds.width()) / 2f - bounds.left
    val y = (sizePx + bounds.height()) / 2f - bounds.bottom
    canvas.drawText(emoji, x, y, textPaint)
    return com.google.android.gms.maps.model.BitmapDescriptorFactory.fromBitmap(bitmap)
}

// Color Scheme
object BusTrackerColors {
    val primaryGradient = Brush.linearGradient(
        colors = listOf(Color(0xFF667eea), Color(0xFF764ba2))
    )
    val surfaceGradient = Brush.linearGradient(
        colors = listOf(Color(0xFFffffff), Color(0xFFf8faff))
    )
    val cardGradient = Brush.linearGradient(
        colors = listOf(Color(0xFFffffff), Color(0xFFf1f5f9))
    )
    val busIconGradient = Brush.linearGradient(
        colors = listOf(Color(0xFF3b82f6), Color(0xFF1d4ed8))
    )
    val locationIconGradient = Brush.linearGradient(
        colors = listOf(Color(0xFFef4444), Color(0xFFdc2626))
    )
    val mapGradient = Brush.linearGradient(
        colors = listOf(Color(0xFF10b981), Color(0xFF059669))
    )
}

// Data Classes
data class BusStop(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double
)

data class BusArrival(
    val lineName: String,
    val direction: String,
    val etaMinutes: Int,
    val busNumber: String
)

data class LineMovement(
    val step: String,
    val status: MovementStatus,
    val timeInfo: String
)

data class BusLine(
    val number: String,
    val title: String,
    val from: String,
    val to: String,
    val weekdayTimes: List<String>,
    val saturdayTimes: List<String>,
    val sundayTimes: List<String>
)

enum class MovementStatus {
    COMPLETED, CURRENT, UPCOMING
}

// Main App Composable
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModernBusTrackerApp() {
    var currentScreen by remember { mutableStateOf(Screen.Search) }
    var selectedStop by remember { mutableStateOf<String?>(null) }
    var pendingScreen by remember { mutableStateOf<Screen?>(null) }
    var selectedLine by remember { mutableStateOf<BusLine?>(null) }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFF3b82f6),
            secondary = Color(0xFF8b5cf6),
            surface = Color(0xFFffffff),
            background = Color(0xFFf8faff)
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BusTrackerColors.primaryGradient)
        ) {
            LaunchedEffect(pendingScreen) {
                val target = pendingScreen ?: return@LaunchedEffect
                kotlinx.coroutines.delay(300)
                currentScreen = target
                pendingScreen = null
            }
            when (currentScreen) {
                Screen.Search -> ModernSearchScreen(
                    onOpenStop = { stopId ->
                        selectedStop = stopId
                        currentScreen = Screen.StopDetail
                    },
                    onOpenMap = { pendingScreen = Screen.Map },
                    onOpenLines = { currentScreen = Screen.LineMovements },
                    onOpenStops = { currentScreen = Screen.StopsList },
                    onOpenCardPurchase = { currentScreen = Screen.CardPurchase },
                    onOpenTopUp = { pendingScreen = Screen.BalanceTopUp }
                )
                Screen.Map -> ModernMapScreen(
                    onBack = { currentScreen = Screen.Search }
                )
                Screen.StopDetail -> selectedStop?.let { stopId ->
                    ModernStopDetailScreen(
                        stopId = stopId,
                        onBack = { currentScreen = Screen.Search }
                    )
                }
                Screen.LineMovements -> LinesListScreen(
                    onBack = { currentScreen = Screen.Search },
                    onOpenLine = { line ->
                        selectedLine = line
                        currentScreen = Screen.LineSchedule
                    }
                )
                Screen.Stops -> ModernStopsScreen(
                    onBack = { currentScreen = Screen.Search }
                )
                Screen.CardPurchase -> CardPurchaseScreen(
                    onBack = { currentScreen = Screen.Search }
                )
                Screen.BalanceTopUp -> BalanceTopUpScreen(
                    onBack = { currentScreen = Screen.Search }
                )
                Screen.StopsList -> com.example.myapplication.ui.StopsListScreen(
                    onBack = { currentScreen = Screen.Search },
                    onOpenStop = { id ->
                        selectedStop = id.toString()
                        currentScreen = Screen.StopDetail
                    }
                )
                Screen.LineSchedule -> selectedLine?.let { line ->
                    LineScheduleScreen(
                        line = line,
                        onBack = { currentScreen = Screen.LineMovements }
                    )
                }
            }
        }
    }
}








enum class Screen {
    Search, Map, StopDetail, LineMovements, LineSchedule, Stops, CardPurchase, BalanceTopUp, StopsList
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinesListScreen(
    onBack: () -> Unit,
    onOpenLine: (BusLine) -> Unit
) {
    val lines = remember {
        listOf(
            BusLine(
                number = "1",
                title = "ABDULLAHPAŞA",
                from = "Apasa",
                to = "Hastane",
                weekdayTimes = (6..22).flatMap { h -> listOf("%02d:00".format(h), "%02d:30".format(h)).take(2) },
                saturdayTimes = (6..22).map { "%02d:30".format(it) },
                sundayTimes = (7..21).map { "%02d:00".format(it) }
            ),
            BusLine(
                number = "10",
                title = "DOĞUKENT",
                from = "Doğukent",
                to = "Hayır Çarşısı",
                weekdayTimes = (6..20).flatMap { listOf("%02d:00".format(it), "%02d:30".format(it)) },
                saturdayTimes = (7..20).map { "%02d:30".format(it) },
                sundayTimes = (8..20).map { "%02d:00".format(it) }
            ),
            BusLine(
                number = "103",
                title = "DOĞUKENT HİLALKENT",
                from = "Şehir Hastanesi",
                to = "Şehir Hastanesi",
                weekdayTimes = (6..20).map { "%02d:00".format(it) },
                saturdayTimes = (7..19).map { "%02d:30".format(it) },
                sundayTimes = (8..18).map { "%02d:00".format(it) }
            ),
            BusLine(
                number = "104",
                title = "HİLALKENT DOĞUKENT",
                from = "İletişim Fakültesi",
                to = "İletişim Fakültesi",
                weekdayTimes = (6..20).map { "%02d:15".format(it) },
                saturdayTimes = (7..19).map { "%02d:45".format(it) },
                sundayTimes = (8..18).map { "%02d:15".format(it) }
            ),
            BusLine(
                number = "11",
                title = "ULUKENT",
                from = "Ulukent",
                to = "Temizer Parkı",
                weekdayTimes = (6..22).map { "%02d:10".format(it) },
                saturdayTimes = (7..22).map { "%02d:40".format(it) },
                sundayTimes = (8..21).map { "%02d:10".format(it) }
            ),
            BusLine(
                number = "12",
                title = "HASTANELER",
                from = "Hastaneler",
                to = "Harput Devlet Arş Eğt",
                weekdayTimes = (6..22).map { "%02d:20".format(it) },
                saturdayTimes = (7..22).map { "%02d:50".format(it) },
                sundayTimes = (8..21).map { "%02d:20".format(it) }
            ),
            BusLine(
                number = "13",
                title = "KARŞIYAKA",
                from = "Karşıyaka",
                to = "Sebze Hali",
                weekdayTimes = (6..22).map { "%02d:05".format(it) },
                saturdayTimes = (7..22).map { "%02d:35".format(it) },
                sundayTimes = (8..21).map { "%02d:05".format(it) }
            ),
            BusLine(
                number = "14",
                title = "SİTELER",
                from = "Siteler",
                to = "Çıraklık Okulu",
                weekdayTimes = (6..22).map { "%02d:25".format(it) },
                saturdayTimes = (7..22).map { "%02d:55".format(it) },
                sundayTimes = (8..21).map { "%02d:25".format(it) }
            ),
            BusLine(
                number = "15",
                title = "ZAFRAN",
                from = "Zafran",
                to = "Yeni Araştırma",
                weekdayTimes = (6..22).map { "%02d:15".format(it) },
                saturdayTimes = (7..22).map { "%02d:45".format(it) },
                sundayTimes = (8..21).map { "%02d:15".format(it) }
            )
        )
    }

    var searchQuery by remember { mutableStateOf("") }
    val filtered = remember(searchQuery, lines) {
        if (searchQuery.isBlank()) lines else lines.filter {
            it.number.contains(searchQuery.trim(), ignoreCase = true) ||
            it.title.contains(searchQuery.trim(), ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BusTrackerColors.surfaceGradient)
    ) {
        TopAppBar(
            title = {
                Text(
                    "Hatlar",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            },
            navigationIcon = { ModernIconButton(icon = Icons.Filled.ArrowBack, onClick = onBack) },
            modifier = Modifier
                .shadow(8.dp)
                .background(BusTrackerColors.primaryGradient),
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
        )

        // Arama kutusu
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .shadow(12.dp, RoundedCornerShape(20.dp)),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF111827))
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Hat ara (numara veya ad)") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                shape = RoundedCornerShape(16.dp)
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Başlık: Favori Hatlar 0
            item {
                Text("Favori Hatlar  0", color = Color(0xFFcbd5e1), fontSize = 14.sp)
                Spacer(Modifier.height(8.dp))
                Text("Henüz eklenmedi", color = Color(0xFF94a3b8), fontSize = 12.sp)
                Spacer(Modifier.height(12.dp))
            }

            items(filtered) { line ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(6.dp, RoundedCornerShape(20.dp))
                        .clickable { onOpenLine(line) },
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF111827))
                ) {
                    Row(
                        modifier = Modifier
                            .padding(16.dp)
                            .fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LineNumberBadge(number = line.number)
                            Spacer(modifier = Modifier.width(16.dp))
                            Column {
                                Text("${line.title}", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color(0xFFe2e8f0))
                                Spacer(Modifier.height(2.dp))
                                Text("${line.from}  ➝  ${line.to}", fontSize = 12.sp, color = Color(0xFF94a3b8))
                            }
                        }
                        Icon(Icons.Filled.ArrowForward, contentDescription = null, tint = Color(0xFF64748b))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LineScheduleScreen(
    line: BusLine,
    onBack: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(0) }
    val tabs = listOf("Hafta içi", "Cumartesi", "Pazar")
    val times = when (selectedTab) {
        0 -> line.weekdayTimes
        1 -> line.saturdayTimes
        else -> line.sundayTimes
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BusTrackerColors.surfaceGradient)
    ) {
        TopAppBar(
            title = {
                Column {
                    Text("${line.title} ( Gidiş )", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("${line.from}  ${line.to}", fontSize = 12.sp, color = Color.White.copy(alpha = 0.9f))
                }
            },
            navigationIcon = { ModernIconButton(icon = Icons.Filled.ArrowBack, onClick = onBack) },
            modifier = Modifier
                .shadow(8.dp)
                .background(BusTrackerColors.primaryGradient),
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
        )

        TabRow(selectedTabIndex = selectedTab) {
            tabs.forEachIndexed { index, title ->
                Tab(selected = selectedTab == index, onClick = { selectedTab = index }, text = { Text(title) })
            }
        }

        // Saatler - akış düzeninde çipler
        androidx.compose.foundation.layout.FlowRow(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            times.forEach { t -> ScheduleChip(time = t) }
        }
    }
}

@Composable
private fun LineNumberBadge(number: String) {
    Box(
        modifier = Modifier
            .size(52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(BusTrackerColors.busIconGradient),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Filled.DirectionsBus,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.height(2.dp))
            Text(number, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ScheduleChip(time: String) {
    AssistChip(
        onClick = {},
        label = { Text(time) },
        colors = AssistChipDefaults.assistChipColors(
            containerColor = Color(0xFF1f2937),
            labelColor = Color(0xFFe5e7eb)
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardPurchaseScreen(onBack: () -> Unit) {
    var fullName by remember { mutableStateOf("") }
    var idNumber by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var accepted by remember { mutableStateOf(false) }
    var submitted by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun canSubmit(): Boolean =
        fullName.isNotBlank() && idNumber.length >= 8 && email.contains("@") && phone.length >= 10 && accepted

    val submitApplication: () -> Unit = {
        println("DEBUG: Buton tıklandı!")
        loading = true
        errorText = null
        submitted = false
        scope.launch {
            try {
                println("DEBUG: Firebase gönderimi başlatılıyor...")
                val app = com.example.myapplication.data.CardApplication(
                    fullName = fullName,
                    idNumber = idNumber,
                    email = email,
                    phone = phone,
                    acceptedKvkk = accepted
                )
                val result = withContext(kotlinx.coroutines.Dispatchers.IO) {
                    com.example.myapplication.data.FirebaseRepository.submitApplication(app)
                }
                loading = false
                result.onSuccess {
                    println("DEBUG: Başarılı!")
                    submitted = true
                }.onFailure {
                    println("DEBUG: Hata: ${it.message}")
                    errorText = it.message
                }
            } catch (e: Exception) {
                println("DEBUG: Exception: ${e.message}")
                loading = false
                errorText = "Beklenmeyen hata: ${e.message}"
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BusTrackerColors.surfaceGradient)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                title = {
                    Text(
                        "Otobüs Kartı Başvuru",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                },
                navigationIcon = {
                    ModernIconButton(icon = Icons.Filled.ArrowBack, onClick = onBack)
                },
                modifier = Modifier
                    .shadow(8.dp)
                    .background(BusTrackerColors.primaryGradient),
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            OutlinedTextField(
                                value = fullName,
                                onValueChange = { fullName = it },
                                label = { Text("Ad Soyad") },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedTextField(
                                value = idNumber,
                                onValueChange = { idNumber = it },
                                label = { Text("TC Kimlik No") },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedTextField(
                                value = email,
                                onValueChange = { email = it },
                                label = { Text("E-posta") },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedTextField(
                                value = phone,
                                onValueChange = { phone = it },
                                label = { Text("Telefon") },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = accepted,
                                    onCheckedChange = { accepted = it })
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("KVKK ve kullanım şartlarını kabul ediyorum")
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = submitApplication,
                                enabled = canSubmit(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF3b82f6)
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.CreditCard, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Başvuruyu Gönder")
                            }
                        }
                    }
                }

                if (loading) {
                    item {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }

                if (errorText != null) {
                    item {
                        Text(text = errorText ?: "", color = Color(0xFFdc2626))
                    }
                }

                if (submitted) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    "Başvurunuz alınmıştır!",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1e293b)
                                )
                                Text(
                                    "Onay sonrası kartınız adresinize gönderilecektir.",
                                    color = Color(0xFF64748b)
                                )
                            }
                        }
                    }
                }
            }
        }


    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModernStopDetailScreen(stopId: String, onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BusTrackerColors.surfaceGradient)
    ) {
        TopAppBar(
            title = {
                Text(
                    "Durak: $stopId",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            },
            navigationIcon = {
                ModernIconButton(
                    icon = Icons.Filled.ArrowBack,
                    onClick = onBack
                )
            },
            modifier = Modifier
                .shadow(8.dp)
                .background(BusTrackerColors.primaryGradient),
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent
            )
        )
        // İçerik basit bırakıldı; alt taraftaki tam sürüm de mevcut olabilir
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModernLineMovementsScreen(lineName: String, onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BusTrackerColors.surfaceGradient)
    ) {
        TopAppBar(
            title = {
                Text(
                    "Hat Hareketleri - $lineName",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            },
            navigationIcon = {
                ModernIconButton(
                    icon = Icons.Filled.ArrowBack,
                    onClick = onBack
                )
            },
            modifier = Modifier
                .shadow(8.dp)
                .background(BusTrackerColors.primaryGradient),
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent
            )
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModernStopsScreen(onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BusTrackerColors.surfaceGradient)
    ) {
        TopAppBar(
            title = {
                Text(
                    "Duraklar",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            },
            navigationIcon = {
                ModernIconButton(
                    icon = Icons.Filled.ArrowBack,
                    onClick = onBack
                )
            },
            modifier = Modifier
                .shadow(8.dp)
                .background(BusTrackerColors.primaryGradient),
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent
            )
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModernSearchScreen(
    onOpenStop: (String) -> Unit,
    onOpenMap: () -> Unit,
    onOpenLines: () -> Unit,
    onOpenStops: () -> Unit,
    onOpenCardPurchase: () -> Unit,
    onOpenTopUp: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BusTrackerColors.surfaceGradient)
    ) {
        TopAppBar(
            title = {
                Text(
                    "Otobüs Takip",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            },
            actions = {
                ModernIconButton(
                    icon = Icons.Filled.Map,
                    onClick = onOpenMap
                )
            },
            modifier = Modifier
                .shadow(8.dp)
                .background(BusTrackerColors.primaryGradient),
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent
            )
        )

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .shadow(12.dp, RoundedCornerShape(20.dp)),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Durak veya hat ara") },
                leadingIcon = {
                    Icon(
                        Icons.Filled.Search,
                        contentDescription = null,
                        tint = Color(0xFF3b82f6)
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFF3b82f6),
                    unfocusedBorderColor = Color(0xFFe2e8f0)
                )
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                ModernFeatureCard(
                    title = "Hat Hareketleri",
                    subtitle = "Seçilen hattın durağa yaklaşım adımları",
                    icon = Icons.Filled.List,
                    onClick = onOpenLines
                )
            }
            
            item {
                ModernFeatureCard(
                    title = "Duraklar",
                    subtitle = "Yakındaki durakları haritada görüntüle",
                    icon = Icons.Filled.LocationOn,
                    onClick = onOpenStops
                )
            }
            
            item {
                ModernFeatureCard(
                    title = "Otobüs Kartı",
                    subtitle = "Yeni kart başvurusu veya kart satın al",
                    icon = Icons.Filled.CreditCard,
                    onClick = onOpenCardPurchase
                )
            }

            item {
                ModernFeatureCard(
                    title = "Bakiye Yükleme",
                    subtitle = "Kartına bakiye ekle",
                    icon = Icons.Filled.AttachMoney,
                    onClick = onOpenTopUp
                )
            }

            // Durak listesi artık ana sayfada gösterilmiyor. Ayrı StopsListScreen'e taşındı.
        }
    }
}

@Composable
fun ModernFeatureCard(title: String, subtitle: String, icon: ImageVector, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .shadow(8.dp, RoundedCornerShape(20.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(BusTrackerColors.busIconGradient),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column {
                Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1e293b))
                Text(subtitle, fontSize = 14.sp, color = Color(0xFF64748b), modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
fun ModernIconButton(icon: ImageVector, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.2f))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BalanceTopUpScreen(onBack: () -> Unit) {
    var amountText by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var balance by remember { mutableStateOf<Double?>(null) }
    val scope = rememberCoroutineScope()

    fun canSendCode(): Boolean = amountText.toDoubleOrNull()?.let { it > 0.0 } == true && email.contains("@")
    fun canTopUp(): Boolean = code.length >= 4 && email.contains("@")

    LaunchedEffect(email) {
        if (email.contains("@")) {
            val res = com.example.myapplication.data.FirebaseRepository.getBalance(email)
            res.onSuccess { balance = it }.onFailure { balance = 0.0 }
        } else {
            balance = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BusTrackerColors.surfaceGradient)
    ) {
        TopAppBar(
            title = {
                Text(
                    "Bakiye Yükleme",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            },
            navigationIcon = {
                ModernIconButton(icon = Icons.Filled.ArrowBack, onClick = onBack)
            },
            modifier = Modifier
                .shadow(8.dp)
                .background(BusTrackerColors.primaryGradient),
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                // Balance card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            "Bakiyeniz",
                            fontSize = 14.sp,
                            color = Color(0xFF64748b)
                        )
                        Text(
                            text = balance?.let { "₺ %.2f".format(it) } ?: "E-posta giriniz",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1e293b)
                        )
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { Text("E-posta") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { amountText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("Yüklenecek Tutar (₺)") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(
                                onClick = {
                                    loading = true
                                    message = null
                                    val amount = amountText.toDoubleOrNull() ?: 0.0
                                    scope.launch {
                                        val res = com.example.myapplication.data.FirebaseRepository.requestTopUpCode(email, amount)
                                        loading = false
                                        res.onSuccess {
                                            message = "Kod gönderildi (demo: $it)"
                                        }.onFailure { message = it.message }
                                    }
                                },
                                enabled = canSendCode(),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3b82f6)),
                                shape = RoundedCornerShape(12.dp)
                            ) { Text("Kod Gönder") }

                            OutlinedTextField(
                                value = code,
                                onValueChange = { code = it },
                                label = { Text("Kod") },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = {
                                loading = true
                                message = null
                                scope.launch {
                                    val res = com.example.myapplication.data.FirebaseRepository.confirmTopUp(email, code)
                                    loading = false
                                    res.onSuccess {
                                        message = "Yükleme tamamlandı"
                                        // refresh balance
                                        val bal = com.example.myapplication.data.FirebaseRepository.getBalance(email)
                                        bal.onSuccess { balance = it }
                                    }.onFailure { message = it.message }
                                }
                            },
                            enabled = canTopUp(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10b981)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Bakiye Yükle") }
                    }
                }
            }

            if (loading) {
                item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            }

            if (message != null) {
                item { Text(text = message ?: "", color = Color(0xFF1e293b)) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModernMapScreen(onBack: () -> Unit) {
    val aydin = LatLng(37.8444, 27.8458)
    val cameraPositionState = rememberCameraPositionState()
    var mapReady by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val activity = context as? Activity
    var locationGranted by remember { mutableStateOf(false) }
    var demoBusPositions by remember { mutableStateOf(listOf<LatLng>()) }
    var busIcon by remember { mutableStateOf<BitmapDescriptor?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        locationGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    }

    val mockBuses = listOf(
        LatLng(37.8444, 27.8458),  // Aydın Merkez
        LatLng(37.8500, 27.8400),  // Efeler civarı
        LatLng(37.8350, 27.8500),  // Aydın Üniversitesi civarı
        LatLng(37.8550, 27.8300)   // Otogar civarı
    )

    val stopMarkers = remember {
        listOf(
            BusStop("1", "Aydın Otogar", 37.8500, 27.8300),
            BusStop("2", "Efeler Belediyesi", 37.8444, 27.8458),
            BusStop("3", "Aydın Üniversitesi", 37.8350, 27.8500),
            BusStop("4", "Aydın Devlet Hastanesi", 37.8400, 27.8400),
            BusStop("5", "Aydın Merkez Camii", 37.8444, 27.8458),
            BusStop("6", "Efeler Pazarı", 37.8480, 27.8480),
            BusStop("7", "Aydın Tren Garı", 37.8380, 27.8380),
            BusStop("8", "Aydın Şehir Stadı", 37.8520, 27.8520)
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BusTrackerColors.surfaceGradient)
    ) {
        TopAppBar(
            title = {
                Text(
                    "Canlı Harita",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            },
            navigationIcon = {
                ModernIconButton(
                    icon = Icons.Filled.ArrowBack,
                    onClick = onBack
                )
            },
            modifier = Modifier
                .shadow(8.dp)
                .background(BusTrackerColors.primaryGradient),
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent
            )
        )

        Card(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .shadow(16.dp, RoundedCornerShape(24.dp)),
            shape = RoundedCornerShape(24.dp)
        ) {
            if (mapReady) {
                GoogleMap(
                    modifier = Modifier.fillMaxSize(),
                    cameraPositionState = cameraPositionState,
                    properties = MapProperties(isMyLocationEnabled = locationGranted),
                    uiSettings = MapUiSettings(myLocationButtonEnabled = true)
                ) {
                    mockBuses.forEachIndexed { index, pos ->
                        val hue = when (index % 4) {
                            0 -> BitmapDescriptorFactory.HUE_RED
                            1 -> BitmapDescriptorFactory.HUE_BLUE
                            2 -> BitmapDescriptorFactory.HUE_GREEN
                            else -> BitmapDescriptorFactory.HUE_ORANGE
                        }
                        Marker(
                            state = MarkerState(position = pos),
                            title = "Otobüs ${index + 1}",
                            snippet = "Canlı",
                            icon = BitmapDescriptorFactory.defaultMarker(hue)
                        )
                    }

                    // Durakları harita üzerinde işaretle
                    stopMarkers.forEach { stop ->
                        Marker(
                            state = MarkerState(position = LatLng(stop.latitude, stop.longitude)),
                            title = stop.name
                        )
                    }

                    // Demo hareketli otobüs marker'ları
                    demoBusPositions.forEachIndexed { idx, pos ->
                        Marker(
                            state = MarkerState(position = pos),
                            title = "Demo Otobüs ${idx + 1}",
                            snippet = "Görsel amaçlı",
                            icon = busIcon ?: BitmapDescriptorFactory.defaultMarker(
                                BitmapDescriptorFactory.HUE_YELLOW
                            )
                        )
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        // İlk frame sonrası haritayı hazırla
        kotlinx.coroutines.yield()
        cameraPositionState.position = CameraPosition.fromLatLngZoom(aydin, 12f)
        mapReady = true

        // Konum izni kontrol ve istek
        val fineGranted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (fineGranted || coarseGranted) {
            locationGranted = true
        } else {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }

        // İzin varsa mevcut konuma yakınlaştır
        if (locationGranted) {
            try {
                val fused = LocationServices.getFusedLocationProviderClient(context)
                val last = fused.lastLocation.await()
                if (last != null) {
                    cameraPositionState.position = CameraPosition.fromLatLngZoom(
                        LatLng(last.latitude, last.longitude), 14f
                    )
                    // Demo otobüslerini kullanıcının yakınında başlat
                    if (demoBusPositions.isEmpty()) {
                        demoBusPositions = listOf(
                            LatLng(last.latitude + 0.001, last.longitude),
                            LatLng(last.latitude - 0.001, last.longitude - 0.001),
                            LatLng(last.latitude + 0.0005, last.longitude - 0.0015)
                        )
                    }
                }
                // Yüksek doğruluklu tek seferlik güncelleme iste
                val request = LocationRequest.Builder(5_000)
                    .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
                    .setMinUpdateIntervalMillis(2_000)
                    .setMaxUpdates(1)
                    .build()
                val callback = object : LocationCallback() {
                    override fun onLocationResult(result: LocationResult) {
                        val loc = result.lastLocation ?: return
                        cameraPositionState.position = CameraPosition.fromLatLngZoom(
                            LatLng(loc.latitude, loc.longitude), 15f
                        )
                        if (demoBusPositions.isEmpty()) {
                            demoBusPositions = listOf(
                                LatLng(loc.latitude + 0.001, loc.longitude),
                                LatLng(loc.latitude - 0.001, loc.longitude - 0.001),
                                LatLng(loc.latitude + 0.0005, loc.longitude - 0.0015)
                            )
                        }
                        fused.removeLocationUpdates(this)
                    }
                }
                fused.requestLocationUpdates(request, callback, android.os.Looper.getMainLooper())
            } catch (e: Exception) {
                // Sessizce geç: konum olmayabilir
            }
        } else {
            // İzin yoksa Aydın merkez çevresinde başlat
            if (demoBusPositions.isEmpty()) {
                demoBusPositions = listOf(
                    LatLng(aydin.latitude + 0.001, aydin.longitude),
                    LatLng(aydin.latitude - 0.001, aydin.longitude - 0.001),
                    LatLng(aydin.latitude + 0.0005, aydin.longitude - 0.0015)
                )
            }
        }

        // Bus icon bitmap (emoji sticker) hazırla
        if (busIcon == null) {
            busIcon = createBusEmojiDescriptor(context)
        }
    }

    // Demo otobüsler için her 1 saniyede küçük hareketler (farklı yönlerde)
    LaunchedEffect(demoBusPositions) {
        while (true) {
            kotlinx.coroutines.delay(1000)
            if (demoBusPositions.isNotEmpty()) {
                val moved = demoBusPositions.mapIndexed { idx, p ->
                    when (idx % 3) {
                        0 -> LatLng(p.latitude, p.longitude + 0.001) // doğu
                        1 -> LatLng(p.latitude + 0.0007, p.longitude + 0.0005) // kuzeydoğu
                        else -> LatLng(p.latitude - 0.0006, p.longitude + 0.0008) // güneydoğu
                    }
                }
                demoBusPositions = moved
            }
        }
    }


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModernStopDetailScreen(stopId: String, onBack: () -> Unit) {
    val arrivals = remember {
        listOf(
            BusArrival("25E", "Eminönü - Sarıyer", 3, "34 AK 1234"),
            BusArrival("40", "Taksim - Beşiktaş", 7, "34 BK 5678"),
            BusArrival("DT1", "Dolmuş Hattı", 12, "34 CK 9012")
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BusTrackerColors.surfaceGradient)
    ) {
        TopAppBar(
            title = {
                Text(
                    "Durak: $stopId",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            },
            navigationIcon = {
                ModernIconButton(
                    icon = Icons.Filled.ArrowBack,
                    onClick = onBack
                )
            },
            modifier = Modifier
                .shadow(8.dp)
                .background(BusTrackerColors.primaryGradient),
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent
            )
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(arrivals) { arrival ->
                ModernArrivalCard(arrival = arrival)
            }
        }
    }
}



@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModernLineMovementsScreen(lineName: String, onBack: () -> Unit) {
    val movements = remember {
        listOf(
            LineMovement("Eminönü çıkışı yapıldı", MovementStatus.COMPLETED, "Tamamlandı"),
            LineMovement("Karaköy durağında", MovementStatus.CURRENT, "Şu anda"),
            LineMovement("Galataköy durağına yaklaşım", MovementStatus.UPCOMING, "2 dk"),
            LineMovement("Beşiktaş durağına varış", MovementStatus.UPCOMING, "5 dk")
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BusTrackerColors.surfaceGradient)
    ) {
        TopAppBar(
            title = {
                Text(
                    "Hat Hareketleri - $lineName",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            },
            navigationIcon = {
                ModernIconButton(
                    icon = Icons.Filled.ArrowBack,
                    onClick = onBack
                )
            },
            modifier = Modifier
                .shadow(8.dp)
                .background(BusTrackerColors.primaryGradient),
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent
            )
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(movements) { movement ->
                ModernMovementCard(movement = movement)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModernStopsScreen(onBack: () -> Unit) {
        val aydin = LatLng(37.8444, 27.8458)
    val cameraPositionState = rememberCameraPositionState {
            position = CameraPosition.fromLatLngZoom(aydin, 12f)
    }

    val stops = remember {
        listOf(
                BusStop("1", "Aydın Otogar", 37.8500, 27.8300),
                BusStop("2", "Efeler Belediyesi", 37.8444, 27.8458),
                BusStop("3", "Aydın Üniversitesi", 37.8350, 27.8500),
                BusStop("4", "Aydın Devlet Hastanesi", 37.8400, 27.8400),
                BusStop("5", "Aydın Merkez Camii", 37.8444, 27.8458),
                BusStop("6", "Efeler Pazarı", 37.8480, 27.8480),
                BusStop("7", "Aydın Tren Garı", 37.8380, 27.8380),
                BusStop("8", "Aydın Şehir Stadı", 37.8520, 27.8520)
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BusTrackerColors.surfaceGradient)
    ) {
        TopAppBar(
            title = {
                Text(
                    "Duraklar",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            },
            navigationIcon = {
                ModernIconButton(
                    icon = Icons.Filled.ArrowBack,
                    onClick = onBack
                )
            },
            modifier = Modifier
                .shadow(8.dp)
                .background(BusTrackerColors.primaryGradient),
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent
            )
        )

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .shadow(12.dp, RoundedCornerShape(20.dp)),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Text(
                text = "Durakları haritada görmek için marker'lara dokunabilirsiniz.",
                modifier = Modifier.padding(16.dp),
                color = Color(0xFF1e293b),
                fontSize = 14.sp
            )
        }

        Card(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .shadow(16.dp, RoundedCornerShape(24.dp)),
            shape = RoundedCornerShape(24.dp)
        ) {
            GoogleMap(
                modifier = Modifier.fillMaxSize(),
                cameraPositionState = cameraPositionState,
                uiSettings = MapUiSettings(myLocationButtonEnabled = true)
            ) {
                stops.forEach { stop ->
                    Marker(
                        state = MarkerState(position = LatLng(stop.latitude, stop.longitude)),
                        title = stop.name
                    )
                }
            }
        }
    }
}

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun StopsListScreen(
        onBack: () -> Unit,
        onOpenStop: (String) -> Unit
    ) {
        val stops = remember {
            listOf(
                BusStop("1", "Aydın Otogar", 37.8500, 27.8300),
                BusStop("2", "Efeler Belediyesi", 37.8444, 27.8458),
                BusStop("3", "Aydın Üniversitesi", 37.8350, 27.8500),
                BusStop("4", "Aydın Devlet Hastanesi", 37.8400, 27.8400),
                BusStop("5", "Aydın Merkez Camii", 37.8444, 27.8458),
                BusStop("6", "Efeler Pazarı", 37.8480, 27.8480),
                BusStop("7", "Aydın Tren Garı", 37.8380, 27.8380),
                BusStop("8", "Aydın Şehir Stadı", 37.8520, 27.8520)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(BusTrackerColors.surfaceGradient)
        ) {
            TopAppBar(
                title = {
                    Text(
                        "Durak Listesi",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                },
                navigationIcon = {
                    ModernIconButton(icon = Icons.Filled.ArrowBack, onClick = onBack)
                },
                modifier = Modifier
                    .shadow(8.dp)
                    .background(BusTrackerColors.primaryGradient),
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(stops) { stop ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(6.dp, RoundedCornerShape(20.dp))
                            .clickable { onOpenStop(stop.id) },
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White)
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(16.dp)
                                .fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(BusTrackerColors.locationIconGradient),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Filled.LocationOn,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(16.dp))
                                Column {
                                    Text(
                                        stop.name,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF1e293b)
                                    )
                                    Text(
                                        "${
                                            String.format(
                                                "%.4f",
                                                stop.latitude
                                            )
                                        }, ${String.format("%.4f", stop.longitude)}",
                                        fontSize = 12.sp,
                                        color = Color(0xFF64748b)
                                    )
                                }
                            }
                            Icon(
                                Icons.Filled.ArrowForward,
                                contentDescription = null,
                                tint = Color(0xFF94a3b8)
                            )
                        }
                    }
                }
            }
        }
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardPurchaseScreen(onBack: () -> Unit) {
    var fullName by remember { mutableStateOf("") }
    var idNumber by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var accepted by remember { mutableStateOf(false) }
    var submitted by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    // Shared submit action used by both buttons (in-form and bottom fixed)
    fun canSubmit(): Boolean =
        fullName.isNotBlank() && idNumber.length >= 8 && email.contains("@") && phone.length >= 10 && accepted

    val submitApplication: () -> Unit = {
        println("DEBUG: Buton tıklandı!")
        loading = true
        errorText = null
        submitted = false
        scope.launch {
            try {
                println("DEBUG: Firebase gönderimi başlatılıyor...")
                val app = com.example.myapplication.data.CardApplication(
                    fullName = fullName,
                    idNumber = idNumber,
                    email = email,
                    phone = phone,
                    acceptedKvkk = accepted
                )
                val result = withContext(kotlinx.coroutines.Dispatchers.IO) {
                    com.example.myapplication.data.FirebaseRepository.submitApplication(app)
                }
                loading = false
                result.onSuccess { 
                    println("DEBUG: Başarılı!")
                    submitted = true 
                }.onFailure { 
                    println("DEBUG: Hata: ${it.message}")
                    errorText = it.message 
                }
            } catch (e: Exception) {
                println("DEBUG: Exception: ${e.message}")
                loading = false
                errorText = "Beklenmeyen hata: ${e.message}"
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BusTrackerColors.surfaceGradient)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
            title = {
                Text(
                    "Otobüs Kartı Başvuru",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            },
            navigationIcon = {
                ModernIconButton(icon = Icons.Filled.ArrowBack, onClick = onBack)
            },
            modifier = Modifier
                .shadow(8.dp)
                .background(BusTrackerColors.primaryGradient),
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        OutlinedTextField(
                            value = fullName,
                            onValueChange = { fullName = it },
                            label = { Text("Ad Soyad") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = idNumber,
                            onValueChange = { idNumber = it },
                            label = { Text("TC Kimlik No") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { Text("E-posta") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = { Text("Telefon") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = accepted,
                                        onCheckedChange = { accepted = it })
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("KVKK ve kullanım şartlarını kabul ediyorum")
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = submitApplication,
                            enabled = canSubmit(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(
                                            0xFF3b82f6
                                        )
                                    ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.CreditCard, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Başvuruyu Gönder")
                        }
                    }
                }
            }

            if (loading) {
                item {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }

            if (errorText != null) {
                item {
                    Text(text = errorText ?: "", color = Color(0xFFdc2626))
                }
            }

            if (submitted) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                "Başvurunuz alınmıştır!",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1e293b)
                            )
                            Text(
                                "Onay sonrası kartınız adresinize gönderilecektir.",
                                color = Color(0xFF64748b)
                            )
                        }
                    }
                }
            }
            }
        }


    }
}

// Custom Composables
@Composable
fun ModernIconButton(
    icon: ImageVector,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.2f))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
fun ModernFeatureCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .shadow(8.dp, RoundedCornerShape(20.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(BusTrackerColors.busIconGradient),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column {
                Text(
                    title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1e293b)
                )
                Text(
                    subtitle,
                    fontSize = 14.sp,
                    color = Color(0xFF64748b),
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

@Composable
fun ModernStopCard(
    stop: BusStop,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(6.dp, RoundedCornerShape(16.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(BusTrackerColors.locationIconGradient),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.LocationOn,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Text(
                stop.name,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF1e293b)
            )
        }
    }
}

@Composable
fun ModernArrivalCard(arrival: BusArrival) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(4.dp, RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Color(0xFF8b5cf6), Color(0xFF7c3aed))
                            )
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        arrival.lineName,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column {
                    Text(
                        arrival.direction,
                        fontWeight = FontWeight.Medium,
                        fontSize = 16.sp,
                        color = Color(0xFF1e293b)
                    )
                    Text(
                        arrival.busNumber,
                        fontSize = 12.sp,
                        color = Color(0xFF64748b)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF10b981), Color(0xFF059669))
                        )
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "${arrival.etaMinutes} dk",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
    }
}

@Composable
fun ModernMovementCard(movement: LineMovement) {
    val statusColor = when (movement.status) {
        MovementStatus.COMPLETED -> Color(0xFF10b981)
        MovementStatus.CURRENT -> Color(0xFFf59e0b)
        MovementStatus.UPCOMING -> Color(0xFF6b7280)
    }

    val alpha = if (movement.status == MovementStatus.UPCOMING) 0.6f else 1f

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(4.dp, RoundedCornerShape(12.dp)),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color.White.copy(alpha = alpha)
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                movement.step,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF1e293b)
            )

            Text(
                movement.timeInfo,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = statusColor
            )
        }
    }
}

@Composable
fun AnimatedBusMarker(modifier: Modifier = Modifier) {
    var isVisible by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(2000)
            isVisible = !isVisible
            kotlinx.coroutines.delay(2000)
            isVisible = !isVisible
        }
    }

    AnimatedVisibility(
        visible = isVisible,
        enter = fadeIn(animationSpec = tween(1000)),
        exit = fadeOut(animationSpec = tween(1000)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(Color(0xFFfbbf24)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.DirectionsBus,
                contentDescription = "Bus",
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
            }
        }
    }
}


