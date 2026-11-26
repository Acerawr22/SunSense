
package com.example.sunsense

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.DisposableEffect
import org.json.JSONObject

// ========================================
// 1. SUNSENSE COLOR PALETTE
// ========================================

val Navy = Color(0xFF151B35)
val PageBg = Color(0xFFEEF1F7)
val HeatOrange = Color(0xFFFF7417)
val UvPurple = Color(0xFF8B55F6)
val SafeGreen = Color(0xFF16A34A)
val DangerRed = Color(0xFFEF4444)
val CyanReminder = Color(0xFF20C5D8)
val MutedText = Color(0xFF718096)

// ========================================
// 2. SCREEN LIST
// ========================================

val screens = listOf(
    "Overview",
    "Exposure Charts",
    "Daily & Weekly",
    "Alert History",
    "Safer Outdoor Times",
    "Skin & UV Limit",
    "Account",
    "Settings"
)

// ========================================
// 3. MAIN ACTIVITY
// ========================================

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme {
                SunSenseNavigation()
            }
        }
    }
}

// ========================================
// 4. NAVIGATION DRAWER
// ========================================

@Composable
fun SunSenseNavigation() {

    var selectedScreen by remember {
        mutableStateOf("Overview")
    }

    val drawerState = rememberDrawerState(
        initialValue = DrawerValue.Closed
    )

    val scope = rememberCoroutineScope()

    ModalNavigationDrawer(
        drawerState = drawerState,

        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = Navy
            ) {

                Spacer(modifier = Modifier.height(30.dp))

                Text(
                    text = "🌞 SunSense",
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(20.dp)
                )

                HorizontalDivider(
                    color = Color.White.copy(alpha = 0.2f)
                )

                screens.forEach { screen ->

                    NavigationDrawerItem(
                        label = {
                            Text(
                                text = screen,
                                fontWeight = FontWeight.Medium
                            )
                        },

                        selected = selectedScreen == screen,

                        onClick = {
                            selectedScreen = screen

                            scope.launch {
                                drawerState.close()
                            }
                        },

                        colors = NavigationDrawerItemDefaults.colors(
                            selectedContainerColor = Color.White,
                            selectedTextColor = Navy,
                            unselectedTextColor = Color.White,
                            unselectedContainerColor = Navy
                        ),

                        modifier = Modifier.padding(
                            horizontal = 12.dp,
                            vertical = 3.dp
                        )
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                Text(
                    text = "SunSense User\nWrist Mode | Skin Type IV",
                    color = Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                )
            }
        }
    ) {

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(PageBg)
        ) {

            // TOP BAR

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White)
                    .padding(16.dp),

                verticalAlignment = Alignment.CenterVertically
            ) {

                TextButton(
                    onClick = {
                        scope.launch {
                            drawerState.open()
                        }
                    }
                ) {
                    Text(
                        text = "☰",
                        fontSize = 25.sp,
                        color = Navy
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = selectedScreen,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Navy
                )
            }

            // SCREEN CONTENT

            when (selectedScreen) {

                "Overview" -> OverviewScreen()

                "Exposure Charts" -> ExposureChartsScreen()

                "Daily & Weekly" -> DailyWeeklyScreen()

                "Alert History" -> AlertHistoryScreen()

                "Safer Outdoor Times" -> SaferTimesScreen()

                "Skin & UV Limit" -> SkinUVScreen()

                "Account" -> AccountScreen()

                "Settings" -> SettingsScreen()
            }
        }
    }
}

// ========================================
// 5. REUSABLE METRIC CARD
// ========================================

@Composable
fun MetricCard(
    title: String,
    value: String,
    description: String,
    color: Color,
    modifier: Modifier = Modifier
) {

    Column(
        modifier = modifier
            .background(
                Color.White,
                RoundedCornerShape(18.dp)
            )
            .padding(15.dp)
            .height(110.dp),

        verticalArrangement = Arrangement.SpaceBetween
    ) {

        Text(
            text = title,
            fontSize = 12.sp,
            color = MutedText
        )

        Text(
            text = value,
            fontSize = 23.sp,
            fontWeight = FontWeight.Bold,
            color = color
        )

        Text(
            text = description,
            fontSize = 11.sp,
            color = MutedText
        )
    }
}

// ========================================
// 6. REUSABLE PAGE TITLE
// ========================================

@Composable
fun PageTitle(title: String, subtitle: String) {

    Column(
        modifier = Modifier.padding(bottom = 18.dp)
    ) {

        Text(
            text = title,
            fontSize = 23.sp,
            fontWeight = FontWeight.Bold,
            color = Navy
        )

        Text(
            text = subtitle,
            fontSize = 13.sp,
            color = MutedText
        )
    }
}

// ========================================
// 7. OVERVIEW SCREEN
// ========================================

@Composable
fun OverviewScreen() {

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {

        PageTitle(
            "Hello, SunSense User",
            "Last reading --:-- | Wrist mode"
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(HeatOrange, UvPurple)
                    ),
                    RoundedCornerShape(20.dp)
                )
                .padding(20.dp)
        ) {

            Text(
                "CURRENT RISK: HEAT + UV",
                color = Color.White,
                fontSize = 12.sp
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                "Extreme caution",
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                "Limit time in the sun and rest in shade.",
                color = Color.White,
                fontSize = 13.sp
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {

            MetricCard(
                "Heat Index", "36.3°C",
                "Extreme caution",
                HeatOrange,
                Modifier.weight(1f)
            )

            MetricCard(
                "UV Index", "8",
                "Very high",
                UvPurple,
                Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {

            MetricCard(
                "UV Dose Used", "53%",
                "Personal limit",
                UvPurple,
                Modifier.weight(1f)
            )

            MetricCard(
                "Heat Strain", "3 / 6",
                "Heat + heart rate",
                DangerRed,
                Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        SunscreenReminderCard()

        Spacer(modifier = Modifier.height(12.dp))

        InfoCard(
            "Today's Activity",
            "Activity information will appear here."
        )
    }
}

// ========================================
// 8. EXPOSURE CHARTS SCREEN
// ========================================


@Composable
fun ExposureChartsScreen() {

    val hours = listOf(
        "8 AM", "10 AM", "12 PM",
        "2 PM", "4 PM", "6 PM"
    )

    val heatValues = listOf(
        25f, 29f, 34f, 36f, 33f, 29f
    )

    val uvValues = listOf(
        2f, 5f, 9f, 8f, 6f, 3f
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {

        PageTitle(
            "Exposure Charts",
            "Sample heat and UV exposure throughout the day."
        )

        Text(
            "Heat Index",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = Navy
        )

        Spacer(modifier = Modifier.height(12.dp))

        heatValues.forEachIndexed { index, value ->

            ExposureBar(
                label = hours[index],
                value = value,
                maximum = 45f,
                color = HeatOrange,
                unit = "°C"
            )
        }

        Spacer(modifier = Modifier.height(25.dp))

        Text(
            "UV Index",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = Navy
        )

        Spacer(modifier = Modifier.height(12.dp))

        uvValues.forEachIndexed { index, value ->

            ExposureBar(
                label = hours[index],
                value = value,
                maximum = 11f,
                color = UvPurple,
                unit = ""
            )
        }

        Spacer(modifier = Modifier.height(15.dp))

        InfoCard(
            "Chart Information",
            "These are demonstration values. Actual charts will use ESP32 readings stored in the SunSense database."
        )
    }
}

@Composable
fun ExposureBar(
    label: String,
    value: Float,
    maximum: Float,
    color: Color,
    unit: String
) {

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 13.dp)
    ) {

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {

            Text(
                label,
                color = MutedText,
                fontSize = 12.sp
            )

            Text(
                "${value.toInt()}$unit",
                color = color,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(5.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .background(
                    Color(0xFFE2E6EF),
                    RoundedCornerShape(10.dp)
                )
        ) {

            Box(
                modifier = Modifier
                    .fillMaxWidth(
                        (value / maximum).coerceIn(0f, 1f)
                    )
                    .fillMaxHeight()
                    .background(
                        color,
                        RoundedCornerShape(10.dp)
                    )
            )
        }
    }
}

// ========================================
// 9. DAILY AND WEEKLY SCREEN
// ========================================

@Composable
fun DailyWeeklyScreen() {

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {

        PageTitle(
            "Daily & Weekly Summary",
            "Review your exposure records."
        )

        MetricCard(
            "Today's Highest UV",
            "8",
            "Very high",
            UvPurple,
            Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))

        MetricCard(
            "Today's Heat Index",
            "36.3°C",
            "Sample reading",
            HeatOrange,
            Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))

        InfoCard(
            "Daily Summary",
            "Total UV exposure, highest heat index, and time spent outdoors."
        )

        InfoCard(
            "Weekly Summary",
            "Your weekly heat and UV exposure trends."
        )
    }
}

// ========================================
// 10. ALERT HISTORY SCREEN
// ========================================

@Composable
fun AlertHistoryScreen() {

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {

        PageTitle(
            "Alert History",
            "Review previous SunSense warnings."
        )

        InfoCard(
            "🟠 Heat Warning",
            "Example: Level 2 caution."
        )

        InfoCard(
            "🟣 UV Warning",
            "Example: Level 3 extreme caution."
        )

        InfoCard(
            "🔴 Dangerous Condition",
            "Example: Level 4 danger."
        )

        InfoCard(
            "Emergency Notifications",
            "Emergency alert records will appear here."
        )
    }
}

// ========================================
// 11. SAFER OUTDOOR TIMES SCREEN
// ========================================

@Composable
fun SaferTimesScreen() {

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {

        PageTitle(
            "Safer Outdoor Times",
            "Review suggested times for outdoor activities."
        )

        InfoCard(
            "Outdoor Recommendations",
            "Suggested safer outdoor times will be based on available heat and UV information."
        )

        InfoCard(
            "Current Conditions",
            "Heat and UV conditions will be shown here."
        )
    }
}

// ========================================
// 12. SKIN AND UV LIMIT SCREEN
// ========================================



@Composable
fun SkinUVScreen() {

    var selectedSkin by remember {
        mutableStateOf("Type IV")
    }

    var uvLimit by remember {
        mutableIntStateOf(600)
    }

    data class SkinOption(
        val name: String,
        val tone: Color,
        val description: String,
        val reaction: String
    )

    val skinTypes = listOf(

        SkinOption(
            "Type I",
            Color(0xFFF9DFC8),
            "Very fair skin",
            "Always burns, never tans."
        ),

        SkinOption(
            "Type II",
            Color(0xFFEFC49E),
            "Fair skin",
            "Usually burns, tans minimally."
        ),

        SkinOption(
            "Type III",
            Color(0xFFD9A477),
            "Light to medium skin",
            "Sometimes burns, gradually tans."
        ),

        SkinOption(
            "Type IV",
            Color(0xFFB97B50),
            "Olive to medium brown skin",
            "Rarely burns, tans easily."
        ),

        SkinOption(
            "Type V",
            Color(0xFF80502F),
            "Brown skin",
            "Very rarely burns, tans very easily."
        ),

        SkinOption(
            "Type VI",
            Color(0xFF452719),
            "Deeply pigmented brown skin",
            "Typically does not burn."
        )
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {

        PageTitle(
            "Skin & UV Limit",
            "Discover your skin type and personalize your settings."
        )

        Text(
            "Select Your Skin Type",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = Navy
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            "Choose the description that best matches " +
                    "how your skin usually reacts to sunlight.",
            fontSize = 13.sp,
            color = MutedText
        )

        Spacer(modifier = Modifier.height(18.dp))

        // SKIN TYPE SELECTION CARDS

        skinTypes.forEach { skin ->

            val isSelected = selectedSkin == skin.name

            Card(
                onClick = {
                    selectedSkin = skin.name
                },

                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),

                shape = RoundedCornerShape(15.dp),

                colors = CardDefaults.cardColors(
                    containerColor = if (isSelected)
                        Color(0xFFF0E8FF)
                    else
                        Color.White
                ),

                border = if (isSelected)
                    androidx.compose.foundation.BorderStroke(
                        2.dp,
                        UvPurple
                    )
                else
                    null
            ) {

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),

                    verticalAlignment = Alignment.CenterVertically
                ) {

                    // SKIN TONE CIRCLE

                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(
                                skin.tone,
                                androidx.compose.foundation.shape.CircleShape
                            )
                            .padding(2.dp)
                    )

                    Spacer(
                        modifier = Modifier.width(14.dp)
                    )

                    // DESCRIPTION

                    Column(
                        modifier = Modifier.weight(1f)
                    ) {

                        Text(
                            skin.name,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = Navy
                        )

                        Text(
                            skin.description,
                            fontSize = 13.sp,
                            color = Navy
                        )

                        Spacer(
                            modifier = Modifier.height(4.dp)
                        )

                        Text(
                            skin.reaction,
                            fontSize = 11.sp,
                            color = MutedText
                        )
                    }

                    // SELECTION INDICATOR

                    if (isSelected) {

                        Text(
                            "✓",
                            color = UvPurple,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // SELECTED SKIN TYPE

        InfoCard(
            "Your Selected Skin Type",
            selectedSkin
        )

        // UV LIMIT

        Text(
            "Personal UV Limit (Demo Setting)",
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            color = Navy
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            "$uvLimit",
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = UvPurple
        )

        Slider(
            value = uvLimit.toFloat(),

            onValueChange = {
                uvLimit = it.toInt()
            },

            valueRange = 100f..1000f
        )

        Text(
            "Demonstration setting only. This value " +
                    "is not a medically validated safe UV exposure limit.",
            fontSize = 12.sp,
            color = MutedText
        )

        Spacer(modifier = Modifier.height(20.dp))

        InfoCard(
            "💡 SunSense Tip",
            "Skin type is based on how your skin responds " +
                    "to sunlight, including burning and tanning. " +
                    "Skin color is only a visual reference."
        )
    }
}


// ========================================
// 13. ACCOUNT SCREEN
// ========================================

@Composable
fun AccountScreen() {

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {

        PageTitle(
            "My Account",
            "Manage your SunSense profile."
        )

        InfoCard(
            "User Profile",
            "SunSense User"
        )

        InfoCard(
            "Device Mode",
            "Wrist Mode"
        )

        InfoCard(
            "Skin Type",
            "Type IV"
        )
    }
}

// ========================================
// 14. SETTINGS SCREEN
// ========================================


@Composable
fun SettingsScreen() {

    var selectedMode by remember {
        mutableStateOf("Wrist Mode")
    }

    var notificationsEnabled by remember {
        mutableStateOf(true)
    }

    var demoConnected by remember {
        mutableStateOf(false)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {

        PageTitle(
            "Settings",
            "Manage your SunSense application."
        )

        // DEVICE MODE

        Text(
            "Device Mode",
            fontWeight = FontWeight.Bold,
            color = Navy,
            fontSize = 17.sp
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {

            FilterChip(
                selected = selectedMode == "Wrist Mode",
                onClick = {
                    selectedMode = "Wrist Mode"
                },
                label = {
                    Text("⌚ Wrist")
                }
            )

            FilterChip(
                selected = selectedMode == "Clip Mode",
                onClick = {
                    selectedMode = "Clip Mode"
                },
                label = {
                    Text("📎 Clip")
                }
            )
        }

        InfoCard(
            "Selected Device Mode",
            selectedMode
        )

        Spacer(modifier = Modifier.height(12.dp))

        // NOTIFICATIONS

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Color.White,
                    RoundedCornerShape(18.dp)
                )
                .padding(18.dp)
        ) {

            Text(
                "🔔 Notifications",
                fontWeight = FontWeight.Bold,
                color = Navy,
                fontSize = 16.sp
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {

                Text(
                    "Enable notifications",
                    color = Navy
                )

                Switch(
                    checked = notificationsEnabled,
                    onCheckedChange = {
                        notificationsEnabled = it
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // BLUETOOTH PREVIEW

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Color.White,
                    RoundedCornerShape(18.dp)
                )
                .padding(18.dp)
        ) {

            Text(
                "Bluetooth Device",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = Navy
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                if (demoConnected)
                    "Demo connection state: Connected"
                else
                    "Status: Not connected",
                color = if (demoConnected)
                    SafeGreen else MutedText
            )

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = {
                    demoConnected = !demoConnected
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = Navy
                )
            ) {
                Text(
                    if (demoConnected)
                        "Reset Demo Status"
                    else
                        "Test Connection Interface"
                )
            }

            Text(
                "This is a UI demonstration only. Actual ESP32 Bluetooth communication will be implemented in a later lesson.",
                fontSize = 11.sp,
                color = MutedText
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        InfoCard(
            "Data Synchronization",
            "Wi-Fi synchronization will be configured when we connect the app to the server."
        )

        InfoCard(
            "CSV Export",
            "Your exposure records will be available for export after database integration."
        )
    }
}

// ========================================
// 15. REUSABLE INFORMATION CARD
// ========================================

@Composable
fun InfoCard(
    title: String,
    description: String
) {

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .background(
                Color.White,
                RoundedCornerShape(18.dp)
            )
            .padding(18.dp)
    ) {

        Text(
            text = title,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            color = Navy
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = description,
            color = MutedText,
            fontSize = 13.sp
        )
    }
}


@Composable
fun SunscreenReminderCard() {

    var remainingSeconds by remember {
        mutableIntStateOf(7200)
    }

    var timerRunning by remember {
        mutableStateOf(false)
    }

    // Countdown timer
    LaunchedEffect(timerRunning, remainingSeconds) {

        if (timerRunning && remainingSeconds > 0) {

            delay(1000)

            remainingSeconds--

        } else if (remainingSeconds == 0) {

            timerRunning = false
        }
    }

    val hours = remainingSeconds / 3600
    val minutes = (remainingSeconds % 3600) / 60
    val seconds = remainingSeconds % 60

    val timeText = String.format(
        "%02d:%02d:%02d",
        hours,
        minutes,
        seconds
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Color.White,
                RoundedCornerShape(18.dp)
            )
            .padding(18.dp)
    ) {

        Text(
            "🧴 Sunscreen Reminder",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = Navy
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = timeText,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            color = UvPurple
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = when {
                remainingSeconds == 0 ->
                    "Reminder time reached. Check your sunscreen instructions."

                timerRunning ->
                    "Your sunscreen reminder is counting down."

                else ->
                    "Apply sunscreen to start your reminder."
            },
            fontSize = 13.sp,
            color = MutedText
        )

        Spacer(modifier = Modifier.height(15.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {

            Button(
                onClick = {
                    remainingSeconds = 7200
                    timerRunning = true
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = Navy
                )
            ) {
                Text("Applied Sunscreen")
            }

            OutlinedButton(
                onClick = {
                    timerRunning = false
                    remainingSeconds = 7200
                }
            ) {
                Text("Reset")
            }
        }
    }
}

@Composable
fun SunSenseBleCard() {

    val context = LocalContext.current

    var connectionStatus by remember {
        mutableStateOf("Not connected")
    }

    var temperature by remember {
        mutableStateOf("--")
    }

    var humidity by remember {
        mutableStateOf("--")
    }

    var uvIndex by remember {
        mutableStateOf("--")
    }

    var heartRate by remember {
        mutableStateOf("--")
    }

    val bleManager = remember(context) {

        SunSenseBle(
            context = context,

            onStatus = {
                connectionStatus = it
            },

            onData = { json ->

                temperature =
                    json.optString("temperature", "--")

                humidity =
                    json.optString("humidity", "--")

                uvIndex =
                    json.optString("uv_index", "--")

                heartRate =
                    json.optString("heart_rate", "--")
            }
        )
    }

    DisposableEffect(bleManager) {

        onDispose {
            bleManager.disconnect()
        }
    }

    val requiredPermissions = remember {

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {

            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )

        } else {

            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        }
    }

    val permissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { results ->

            if (results.values.all { it }) {

                bleManager.startScan()

            } else {

                connectionStatus =
                    "Bluetooth permissions were not granted."
            }
        }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Color.White,
                RoundedCornerShape(18.dp)
            )
            .padding(18.dp)
    ) {

        Text(
            "📡 SunSense Bluetooth",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = Navy
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            "Device: SunSense_ESP32",
            color = MutedText,
            fontSize = 13.sp
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            "Status: $connectionStatus",
            color = if (
                connectionStatus.contains("connected", true)
                && !connectionStatus.contains("Not connected", true)
                && !connectionStatus.contains("Disconnected", true)
            ) SafeGreen else UvPurple,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = {

                val permissionsGranted =
                    requiredPermissions.all { permission ->

                        ContextCompat.checkSelfPermission(
                            context,
                            permission
                        ) == PackageManager.PERMISSION_GRANTED
                    }

                if (permissionsGranted) {

                    bleManager.startScan()

                } else {

                    permissionLauncher.launch(
                        requiredPermissions
                    )
                }
            },

            modifier = Modifier.fillMaxWidth(),

            colors = ButtonDefaults.buttonColors(
                containerColor = Navy
            )
        ) {

            Icon(
                imageVector = androidx.compose.material.icons.Icons.Default.Bluetooth,
                contentDescription = null
            )

            Spacer(modifier = Modifier.width(8.dp))

            Text("Scan and Connect")
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            "LIVE SENSOR READINGS",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MutedText
        )

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {

            MetricCard(
                "Temperature",
                "$temperature°C",
                "Heat reading",
                HeatOrange,
                Modifier.weight(1f)
            )

            MetricCard(
                "Humidity",
                "$humidity%",
                "Relative humidity",
                UvPurple,
                Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {

            MetricCard(
                "UV Index",
                uvIndex,
                "UV reading",
                UvPurple,
                Modifier.weight(1f)
            )

            MetricCard(
                "Heart Rate",
                heartRate,
                "BPM",
                DangerRed,
                Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedButton(
            onClick = {
                bleManager.disconnect()

                temperature = "--"
                humidity = "--"
                uvIndex = "--"
                heartRate = "--"
            },

            modifier = Modifier.fillMaxWidth()
        ) {

            Text("Disconnect Device")
        }
    }
}