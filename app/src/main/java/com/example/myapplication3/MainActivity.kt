package com.example.dissertationapplication

import android.annotation.SuppressLint
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import android.widget.Toast
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.gson.annotations.SerializedName
import io.scanbot.sdk.ui_v2.barcode.BarcodeScannerActivity
import io.scanbot.sdk.ui_v2.barcode.configuration.*
import kotlinx.coroutines.launch
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import com.example.dissertationapplication.ui.theme.DissertationapplicationTheme
import androidx.compose.ui.graphics.Brush


interface OpenFoodFactsApi {
    @GET("api/v2/product/{barcode}.json")
    suspend fun getProduct(@Path("barcode") barcode: String): FoodResponse
}

data class FoodResponse(
    val product: Product?,
    val status: Int
)

data class Product(
    val product_name: String?,
    val nutriments: Nutriments?
)

data class Nutriments(
    @SerializedName("energy-kcal_100g") val calories: Double?,
    val proteins_100g: Double?,
    val fat_100g: Double?,
    val carbohydrates_100g: Double?
)

data class PendingScannedItem(
    val name: String,
    val caloriesPerPortion: Double,
    val date: String
)




class MainActivity : ComponentActivity() {

    private lateinit var dbhelper: DatabaseHelper
    private var scannedResults = mutableStateListOf<String>()
    private var pendingScannedItems = mutableStateListOf<PendingScannedItem>()
    private val requestNotificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

    private val api = Retrofit.Builder()
        .baseUrl("https://world.openfoodfacts.org/")
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(OpenFoodFactsApi::class.java)

    private val barcodeResultLauncher =
        registerForActivityResult(BarcodeScannerActivity.ResultContract()) { resultEntity ->
            val barcodeItems = resultEntity.result?.items
            if (barcodeItems != null) {
                for (item in barcodeItems) {
                    val barcode = item.barcode?.text ?: ""
                    if (barcode.isNotEmpty()) {
                        fetchFoodData(barcode)
                    }
                }
            }
        }

    private fun fetchFoodData(barcode: String) {
        lifecycleScope.launch {
            try {
                val response = api.getProduct(barcode)//scanned item is ran through the api and the response is returned
                if (response.status == 1 && response.product != null) {
                    val name = response.product.product_name ?: "Unknown Product"
                    val calories = response.product.nutriments?.calories ?: 0.0
                    val date = currentDateString()
                    dbhelper.upsertBarcodeHistoryItem(
                        barcode = barcode,
                        name = name,
                        caloriesPerPortion = calories,
                        date = date
                    )

                    pendingScannedItems.add(
                        PendingScannedItem(
                            name = name,
                            caloriesPerPortion = calories,
                            date = date
                        )
                    )

                    Toast.makeText(this@MainActivity, "Found $name. Set portions to save.", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(this@MainActivity, "Product not found. Please add manually.", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun addScannedItemToDatabase(
        name: String,
        portions: Double,
        caloriesPerPortion: Double,
        date: String
    ) {
        dbhelper.insertScannedItem(
            name = name,
            portions = portions,
            caloriesPerPortion = caloriesPerPortion,
            date = date
        )
        val resultText = "$name - $portions portion(s) - $caloriesPerPortion kcal/portion - $date"
        scannedResults.add(resultText)
    }

    private fun removePendingScannedItem() {
        if (pendingScannedItems.isNotEmpty()) {
            pendingScannedItems.removeAt(0)
        }
    }

    private fun savePendingScannedItem(portions: Double) {
        val pendingItem = pendingScannedItems.firstOrNull() ?: return
        addScannedItemToDatabase(
            name = pendingItem.name,
            portions = portions,
            caloriesPerPortion = pendingItem.caloriesPerPortion,
            date = pendingItem.date
        )
        removePendingScannedItem()
    }

    private fun addManualScannedItem(name: String, portions: Double, caloriesPerPortion: Double) {
        val date = currentDateString()
        addScannedItemToDatabase(
            name = name,
            portions = portions,
            caloriesPerPortion = caloriesPerPortion,
            date = date
        )
    }

    private fun addScannedItemWithDate(
        name: String,
        portions: Double,
        caloriesPerPortion: Double,
        date: String
    ) {
        addScannedItemToDatabase(
            name = name,
            portions = portions,
            caloriesPerPortion = caloriesPerPortion,
            date = date
        )
    }

    private fun currentDateString(): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            LocalDate.now().toString()
        } else {
            SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(java.util.Date())
        }
    }


    @RequiresApi(Build.VERSION_CODES.O)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        dbhelper = DatabaseHelper(this)
        TaskNotificationScheduler.createNotificationChannel(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        TaskNotificationScheduler.rescheduleAll(this, dbhelper.getAllTasks())
        enableEdgeToEdge()
        setContent {
            DissertationapplicationTheme {
                NavigationApp(
                    dbhelper = dbhelper,
                    barcodeResultLauncher = barcodeResultLauncher,
                    scannedResults = scannedResults,
                    pendingScannedItems = pendingScannedItems,
                    onSavePendingScannedItem = ::savePendingScannedItem,
                    onDismissPendingScannedItem = ::removePendingScannedItem,
                    onManualAddScannedItem = ::addManualScannedItem,
                    onQuickAddScannedItem = ::addScannedItemWithDate
                )
            }
        }
    }

}

@Composable
fun BottomNavigationBar(navController: NavController) {
    val items = listOf(
        Triple("home", "Home", Icons.Default.Home),
        Triple("tasks", "Tasks", Icons.Default.List),
        Triple("calendar", "Calendar", Icons.Default.CalendarToday),
        Triple("health", "Health", Icons.Default.Favorite)
    )

    NavigationBar(
        containerColor = Color.Black
    ) {
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry?.destination?.route

        items.forEach { (route, label, icon) ->
            NavigationBarItem(
                icon = { Icon(icon, contentDescription = label) },
                label = { Text(label) },
                selected = currentRoute == route,
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = Color(0xFFFFAA33),
                    unselectedIconColor = Color(0xFFFFAA33).copy(alpha = 0.6f),
                    selectedTextColor = Color(0xFFFFAA33),
                    indicatorColor = Color.Transparent // Hide the pill if preferred, or leave default
                ),
                onClick = {
                    if (currentRoute != route) {
                        navController.navigate(route) {
                            popUpTo(navController.graph.startDestinationId) {
                                saveState = false
                            }
                            launchSingleTop = true
                            restoreState = false
                        }
                    }
                }
            )
        }
    }
}

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun NavigationApp(
    dbhelper: DatabaseHelper,
    barcodeResultLauncher: ActivityResultLauncher<BarcodeScannerScreenConfiguration>,
    scannedResults: MutableList<String>,
    pendingScannedItems: MutableList<PendingScannedItem>,
    onSavePendingScannedItem: (Double) -> Unit,
    onDismissPendingScannedItem: () -> Unit,
    onManualAddScannedItem: (String, Double, Double) -> Unit,
    onQuickAddScannedItem: (String, Double, Double, String) -> Unit
){

    val navManager = rememberNavController()
    val navBackStackEntry by navManager.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    Scaffold(
        containerColor = Color.Black,
        bottomBar = {
            if (currentRoute != "scanScreen") {
                BottomNavigationBar(navManager)
            }
        }
    ) { paddingValues ->
        NavHost(
            navController = navManager, 
            startDestination = "home",
            modifier = Modifier.padding(paddingValues)
        )
        {
            composable("home") {
                HomeScreen(navManager, dbhelper)
            }
            composable("tasks")   {
                TaskScreen(navManager, dbhelper)
            }
            composable("calendar") {
                CalendarScreen(navManager, dbhelper)
            }
            composable("health")   {
                HealthScreen(navManager, dbhelper)
            }
            composable("scanScreen") {
                ScanScreen(
                    navManager = navManager,
                    dbhelper = dbhelper,
                    barcodeResultLauncher = barcodeResultLauncher,
                    scannedResults = scannedResults,
                    pendingScannedItems = pendingScannedItems,
                    onSavePendingScannedItem = onSavePendingScannedItem,
                    onDismissPendingScannedItem = onDismissPendingScannedItem,
                    onManualAddScannedItem = onManualAddScannedItem,
                    onQuickAddScannedItem = onQuickAddScannedItem
                )
            }

        }
    }
}



@Composable
private fun HomeSummaryStatCard(
    label: String,
    valueText: String,
    modifier: Modifier = Modifier,
    subLabel: String? = null,
    progressRing: Float? = null,
    onClick: (() -> Unit)? = null
) {
    val cardPurple = Color(0xFF9575CD)
    val cardCorner = 28.dp
    val cardBorder = 5.dp
    val shape = RoundedCornerShape(cardCorner)
    val gradientBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFFFFAA33),
            Color(0xFFFFCC80)
        )
    )
    Column(
        modifier = modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(gradientBrush)
            .border(cardBorder, cardPurple, shape)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = Color.Black,
            textAlign = TextAlign.Center,
            lineHeight = 13.sp
        )
        if (progressRing != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    progress = progressRing.coerceIn(0f, 1f),
                    strokeWidth = 5.dp,
                    modifier = Modifier.fillMaxWidth(0.78f)
                )
                Text(
                    text = valueText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.Black,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    lineHeight = 13.sp
                )
            }
        } else {
            Spacer(modifier = Modifier.height(8.dp))
            val valueSize = when {
                valueText.length > 8 -> 24.sp
                valueText.length > 4 -> 30.sp
                else -> 34.sp
            }
            Text(
                text = valueText,
                fontSize = valueSize,
                fontWeight = FontWeight.Bold,
                color = Color.Black,
                textAlign = TextAlign.Center
            )
        }
        if (subLabel != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subLabel,
                fontSize = 10.sp,
                color = Color.Black,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun WeeklySummaryCard(
    label: String,
    valueText: String,
    progress: Float,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val cardPurple = Color(0xFF9575CD)
    val cardCorner = 28.dp
    val cardBorder = 5.dp
    val shape = RoundedCornerShape(cardCorner)
    val gradientBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFFFFAA33),
            Color(0xFFFFCC80)
        )
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(gradientBrush)
            .border(cardBorder, cardPurple, shape)
            .clickable { onClick() }
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = label,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = Color.Black
        )
        Spacer(modifier = Modifier.height(16.dp))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(140.dp)
        ) {
            CircularProgressIndicator(
                progress = progress.coerceIn(0f, 1f),
                strokeWidth = 10.dp,
                modifier = Modifier.fillMaxSize()
            )
            Text(
                text = valueText,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.Black,
                textAlign = TextAlign.Center
            )
        }
    }
}

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun HomeScreen(navManager: NavController, dbhelper: DatabaseHelper){
    val weeklyTasks = remember { mutableStateListOf<userTasks>() }
    var showWeeklyTasksDialog by remember { mutableStateOf(false) }
    var refreshKey by remember { mutableStateOf(0) }
    var showWeeklyGoalDialog by remember { mutableStateOf(false) }
    var weeklyGoalInput by remember { mutableStateOf("") }
    var weeklyCaloriesConsumed by remember { mutableStateOf(0.0) }
    var weeklyCalorieGoal by remember { mutableStateOf(0.0) }
    var todayCalories by remember { mutableStateOf(0.0) }
    var dailyCalorieTarget by remember { mutableStateOf(0.0) }
    var tasksDueToday by remember { mutableStateOf<List<userTasks>>(emptyList()) }
    var mealLoggingStreak by remember { mutableStateOf(0) }
    var taskCompletionStreak by remember { mutableStateOf(0) }
    var showTasksDueTodayDialog by remember { mutableStateOf(false) }

    fun refreshWeeklyTasks() {
        weeklyTasks.clear()
        val allTasks = dbhelper.getAllTasks()
        val today = LocalDate.now()
        val startOfWeek = today.with(java.time.DayOfWeek.MONDAY)
        val endOfWeek = startOfWeek.plusDays(6)

        weeklyTasks.addAll(
            allTasks.filter { task ->
                try {
                    val dueDate = LocalDate.parse(task.taskDue)
                    !dueDate.isBefore(startOfWeek) && !dueDate.isAfter(endOfWeek)
                } catch (e: Exception) {
                    false
                }
            }
        )
    }

    fun refreshWeeklyCalories() {//handles the weekly calorie display
        val today = LocalDate.now()
        val startOfWeek = today.with(java.time.DayOfWeek.MONDAY)
        val endOfWeek = startOfWeek.plusDays(6)
        weeklyCalorieGoal = dbhelper.getWeeklyCalorieGoal()
        weeklyCaloriesConsumed = dbhelper.getWeeklyCaloriesConsumed(startOfWeek, endOfWeek)
        todayCalories = dbhelper.getCaloriesForDate(today)
        dailyCalorieTarget = weeklyCalorieGoal / 7.0
        tasksDueToday = dbhelper.getTasksDueToday()
        mealLoggingStreak = dbhelper.getMealLoggingStreak()
        taskCompletionStreak = dbhelper.getTaskCompletionStreak()
    }

    val navBackStackEntry by navManager.currentBackStackEntryAsState()
    LaunchedEffect(refreshKey, navBackStackEntry) {
        refreshWeeklyTasks()
        refreshWeeklyCalories()
    }

    val weeklyTotal = weeklyTasks.size
    val weeklyCompleted = weeklyTasks.count { it.taskComplete == "yes" }
    val weeklyProgress =
        if (weeklyTotal > 0) (weeklyCompleted.toFloat() / weeklyTotal.toFloat()).coerceIn(0f, 1f)
        else 0f

    val calorieProgress =
        if (weeklyCalorieGoal > 0.0) (weeklyCaloriesConsumed / weeklyCalorieGoal).toFloat().coerceIn(0f, 1f)
        else 0f

    val dailyCalorieProgress =
        if (dailyCalorieTarget > 0.0) (todayCalories / dailyCalorieTarget).toFloat().coerceIn(0f, 1f)
        else 0f

    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .verticalScroll(scrollState)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF2C2C2C)), // A nice dark gray
            shape = RoundedCornerShape(24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Top
            ) {
                Text(
                    text = "Weekly summary",
                    fontSize = 24.sp,
                    color = Color.White
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    WeeklySummaryCard(
                        label = "Weekly Tasks",
                        valueText = "${weeklyCompleted}/${weeklyTotal}",
                        progress = weeklyProgress,
                        onClick = { showWeeklyTasksDialog = true }
                    )

                    WeeklySummaryCard(
                        label = "Weekly Calories",
                        valueText = "${weeklyCaloriesConsumed.toInt()}/${weeklyCalorieGoal.toInt()} kcal",
                        progress = calorieProgress,
                        onClick = { showWeeklyGoalDialog = true }
                    )

                    Text(
                        text = "Today at a glance",
                        fontSize = 18.sp,
                        color = Color.White,
                        modifier = Modifier.padding(top = 8.dp, bottom = 8.dp)
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            HomeSummaryStatCard(
                                label = "Today calories",
                                valueText = "${todayCalories.toInt()}/${dailyCalorieTarget.toInt()}",
                                subLabel = "kcal (daily = weekly ÷ 7)",
                                progressRing = dailyCalorieProgress,
                                modifier = Modifier.weight(1f)
                            )
                            HomeSummaryStatCard(
                                label = "Meal logging streak",
                                valueText = "$mealLoggingStreak",
                                subLabel = "day(s)",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            HomeSummaryStatCard(
                                label = "Task completion streak",
                                valueText = "$taskCompletionStreak",
                                subLabel = "day(s)",
                                modifier = Modifier.weight(1f)
                            )
                            HomeSummaryStatCard(
                                label = "Tasks due today",
                                valueText = "${tasksDueToday.size}",
                                subLabel = "tap to view",
                                modifier = Modifier.weight(1f),
                                onClick = { showTasksDueTodayDialog = true }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showWeeklyGoalDialog) {
        AlertDialog(
            onDismissRequest = { showWeeklyGoalDialog = false },
            title = { Text("Weekly calorie goal") },
            text = {
                Column {
                    Text("Current goal: ${weeklyCalorieGoal.toInt()} kcal/week")
                    TextField(
                        value = weeklyGoalInput,
                        onValueChange = { weeklyGoalInput = it },
                        label = { Text("New goal (kcal/week)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val goal = weeklyGoalInput.toDoubleOrNull()
                        if (goal == null || goal <= 0.0) {
                        } else {
                            dbhelper.setWeeklyCalorieGoal(goal)
                            weeklyGoalInput = ""
                            showWeeklyGoalDialog = false
                            refreshKey++
                        }
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                Button(
                    onClick = {
                        weeklyGoalInput = ""
                        showWeeklyGoalDialog = false
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showTasksDueTodayDialog) {
        AlertDialog(
            onDismissRequest = { showTasksDueTodayDialog = false },
            containerColor = Color(0xFF2C2C2C),
            title = { Text("Tasks due today", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                if (tasksDueToday.isEmpty()) {
                    Text("No tasks due today.", color = Color.LightGray)
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(tasksDueToday) { task ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFF3D3D3D), RoundedCornerShape(12.dp))
                                    .padding(12.dp)
                            ) {
                                Text(text = task.taskName, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                if (task.taskNotes.isNotEmpty()) {
                                    Text(text = task.taskNotes, fontSize = 14.sp, color = Color.LightGray)
                                }
                                Text(
                                    text = if (task.taskComplete == "yes") "Done" else "Not done",
                                    fontSize = 12.sp,
                                    color = if (task.taskComplete == "yes") Color(0xFF4CAF50) else Color(0xFFFFAA33),
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showTasksDueTodayDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFAA33), contentColor = Color.Black)
                ) {
                    Text("Close", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showWeeklyTasksDialog) {
        val incompleteWeeklyTasks = weeklyTasks.filter { it.taskComplete == "no" }
        AlertDialog(
            onDismissRequest = { showWeeklyTasksDialog = false },
            containerColor = Color(0xFF2C2C2C),
            title = { Text("Outstanding tasks this week", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                if (incompleteWeeklyTasks.isEmpty()) {
                    Text("No outstanding tasks for this week.", color = Color.LightGray)
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(incompleteWeeklyTasks) { task ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFF3D3D3D), RoundedCornerShape(12.dp))
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(text = task.taskName, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                Text(text = task.taskDue, color = Color(0xFFFFAA33), fontSize = 12.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showWeeklyTasksDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFAA33), contentColor = Color.Black)
                ) {
                    Text("Close", fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun TaskScreen(navManager: NavController, dbhelper: DatabaseHelper){
    val context = LocalContext.current
    var showAddTask by remember { mutableStateOf(false) }
    var showDeleteTask by remember { mutableStateOf(false) }
    var selectedTask by remember { mutableStateOf<userTasks?>(null) }
    var taskName by remember { mutableStateOf("") }
    var taskNotes by remember { mutableStateOf("") }
    var taskDue by remember { mutableStateOf(LocalDate.now()) }
    var showDatePicker by remember { mutableStateOf(false) }
    val datePickerState = rememberDatePickerState()

    val tasks = remember { mutableStateListOf<userTasks>() }
    val upcomingTasks = remember { mutableStateListOf<userTasks>() }
    var showArchived by remember { mutableStateOf(false) }

    fun refreshTasks() {
        tasks.clear()
        tasks.addAll(dbhelper.getAllTasks())
        upcomingTasks.clear()
        // Filter tasks that are due today or in the future (both completed and incomplete)
        upcomingTasks.addAll(tasks.filter { t ->
            try {
                val dueOk = LocalDate.parse(t.taskDue) >= LocalDate.now()
                val archiveOk = if (showArchived) t.taskArchived == "yes" else t.taskArchived != "yes"
                dueOk && archiveOk
            } catch (e: Exception) {
                false
            }
        })
    }

    LaunchedEffect(Unit, showArchived) {
        refreshTasks()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(16.dp)
    ) {

        Button(
            onClick = { navManager.navigate("home") },
            modifier = Modifier.padding(bottom = 8.dp)
        ) {
            Text(text = "Back")
        }

        Card(
            modifier = Modifier.fillMaxSize(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF2C2C2C)),
            shape = RoundedCornerShape(24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = { showArchived = !showArchived }
                    ) {
                        Text(if (showArchived) "Show Active" else "Show Archived")
                    }
                }
                
                Button(
                    onClick = { showAddTask = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                ) {
                    Text(text = "Add Task")
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(upcomingTasks) { task ->
                        val dueDate = try {
                            LocalDate.parse(task.taskDue)
                        } catch (e: Exception) {
                            null
                        }
                        val statusText = when {
                            task.taskComplete == "yes" -> "Completed"
                            dueDate != null && dueDate < LocalDate.now() -> "Overdue"
                            dueDate == LocalDate.now() -> "Due Today"
                            else -> "Pending"
                        }
                        val statusColor = when {
                            task.taskComplete == "yes" -> Color(0xFF7ED957)
                            dueDate != null && dueDate < LocalDate.now() -> Color(0xFFFF6B6B)
                            dueDate == LocalDate.now() -> Color(0xFFFFAA33)
                            else -> Color(0xFF8AB4F8)
                        }

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF1F1F1F)),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, statusColor.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = task.taskName,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = statusText,
                                        color = statusColor,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp
                                    )
                                }
                                Text(
                                    text = "Due: ${task.taskDue}",
                                    color = Color(0xFFB8B8B8),
                                    fontSize = 13.sp
                                )
                                if (task.taskNotes.isNotEmpty()) {
                                    Text(
                                        text = "Notes: ${task.taskNotes}",
                                        color = Color(0xFFE6E6E6),
                                        fontSize = 14.sp
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (task.taskComplete != "yes") {
                                        Button(
                                            onClick = {
                                                val updatedTask = task.copy(taskComplete = "yes")
                                                dbhelper.updateTask(updatedTask)
                                                TaskNotificationScheduler.cancelReminder(context, updatedTask.id)
                                                refreshTasks()
                                            },
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50))
                                        ) {
                                            Text(text = "Done", fontSize = 12.sp)
                                        }
                                    }

                                    Button(
                                        onClick = {
                                            val updatedTask = if (task.taskArchived == "yes") {
                                                task.copy(taskArchived = "no")
                                            } else {
                                                task.copy(taskArchived = "yes")
                                            }
                                            dbhelper.updateTask(updatedTask)
                                            if (updatedTask.taskArchived == "yes") {
                                                TaskNotificationScheduler.cancelReminder(context, updatedTask.id)
                                            } else {
                                                TaskNotificationScheduler.scheduleReminder(context, updatedTask)
                                            }
                                            refreshTasks()
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(if (task.taskArchived == "yes") "Unarchive" else "Archive", fontSize = 12.sp)
                                    }

                                    Button(
                                        onClick = {
                                            selectedTask = task
                                            showDeleteTask = true
                                        },
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF44336))
                                    ) {
                                        Text(text = "Remove", fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

        // Add Task Dialog
        if (showAddTask) {
            AlertDialog(
                onDismissRequest = { showAddTask = false },
                title = { Text("Add New Task") },
                text = {
                    Column {
                        TextField(
                            value = taskName,
                            onValueChange = { taskName = it },
                            label = { Text("Task Name") },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Button(
                            onClick = { showDatePicker = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(text = "Due Date: ${taskDue.toString()}")
                        }

                        TextField(
                            value = taskNotes,
                            onValueChange = { taskNotes = it },
                            label = { Text("Notes (Optional)") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (taskName.isNotEmpty()) {
                                val newTask = userTasks(
                                    id = UUID.randomUUID().toString(),
                                    taskName = taskName,
                                    taskDue = taskDue.toString(),
                                    taskNotes = taskNotes,
                                    taskComplete = "no",
                                    taskArchived = "no"
                                )
                                dbhelper.insertTask(newTask)
                                TaskNotificationScheduler.scheduleReminder(context, newTask)
                                taskName = ""
                                taskNotes = ""
                                taskDue = LocalDate.now()
                                showAddTask = false
                                refreshTasks()
                            }
                        }
                    ) {
                        Text("Add")
                    }
                },
                dismissButton = {
                    Button(onClick = {
                        showAddTask = false
                        taskName = ""
                        taskNotes = ""
                        taskDue = LocalDate.now()
                    }) {
                        Text("Cancel")
                    }
                }
            )
        }

        // Date Picker Dialog
        if (showDatePicker) {
            DatePickerDialog(
                onDismissRequest = { showDatePicker = false },
                confirmButton = {
                    Button(
                        onClick = {
                            datePickerState.selectedDateMillis?.let { millis ->
                                taskDue = LocalDate.ofEpochDay(millis / (24 * 60 * 60 * 1000))
                            }
                            showDatePicker = false
                        }
                    ) {
                        Text("Confirm")
                    }
                },
                dismissButton = {
                    Button(
                        onClick = { showDatePicker = false }
                    ) {
                        Text("Cancel")
                    }
                }
            ) {
                DatePicker(state = datePickerState)
            }
        }

        // Delete Task Dialog
        if (showDeleteTask && selectedTask != null) {
            AlertDialog(
                onDismissRequest = { showDeleteTask = false },
                title = { Text("Remove Task") },
                text = {
                    Text("Are you sure you want to remove this task: ${selectedTask!!.taskName}?")
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val taskId = selectedTask!!.id
                            dbhelper.deleteTask(taskId)
                            TaskNotificationScheduler.cancelReminder(context, taskId)
                            showDeleteTask = false
                            selectedTask = null
                            refreshTasks()
                        }
                    ) {
                        Text("Remove")
                    }
                },
                dismissButton = {
                    Button(onClick = {
                        showDeleteTask = false
                        selectedTask = null
                    }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HealthScreen(navManager: NavController, dbhelper: DatabaseHelper){
    val scannedItems = remember { mutableStateListOf<ScannedItem>() }
    val todayDate = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()) }
    val context = LocalContext.current
    var itemToEdit by remember { mutableStateOf<ScannedItem?>(null) }
    var itemToDelete by remember { mutableStateOf<ScannedItem?>(null) }
    var editName by remember { mutableStateOf("") }
    var editPortions by remember { mutableStateOf("1") }
    var editCalories by remember { mutableStateOf("0") }
    var editDate by remember { mutableStateOf(todayDate) }
    var showEditDatePicker by remember { mutableStateOf(false) }
    val editDatePickerState = rememberDatePickerState()

    fun refreshScannedItems() {
        scannedItems.clear()
        scannedItems.addAll(dbhelper.getAllScannedItems())
    }

    LaunchedEffect(Unit) {
        refreshScannedItems()
    }
    val todaysScannedItems = scannedItems.filter { it.date == todayDate }
    val todaysTotalCalories = todaysScannedItems.sumOf { it.portions * it.caloriesPerPortion }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top
    ) {



        Card(
            modifier = Modifier.fillMaxSize(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF2C2C2C)),
            shape = RoundedCornerShape(24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Top
            ) {
                Text(
                    text = "Health", 
                    fontSize = 24.sp, 
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                
                Button(
                    onClick = { navManager.navigate("scanScreen") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp)
                ) {
                    Text("Go to Scan Screen")
                }

                Text(
                    text = "Today's total calories: ${"%.1f".format(todaysTotalCalories)} kcal",
                    fontSize = 18.sp,
                    color = Color.White,
                    modifier = Modifier.padding(top = 20.dp)
                )

                if (todaysScannedItems.isNotEmpty()) {
                    Text(
                        text = "Today's Products",
                        fontSize = 20.sp,
                        color = Color.White,
                        modifier = Modifier.padding(top = 24.dp, bottom = 12.dp)
                    )

                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(todaysScannedItems) { item ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        color = Color(0xFF3D3D3D),
                                        shape = RoundedCornerShape(16.dp)
                                    )
                                    .border(1.dp, Color.Gray.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                                    .padding(16.dp)
                            ) {
                                Text(text = item.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                Text(text = "Portions: ${item.portions}", color = Color.LightGray)
                                Text(text = "Calories/portion: ${item.caloriesPerPortion} kcal", color = Color.LightGray)
                                Text(text = "Date: ${item.date}", color = Color.LightGray)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            itemToEdit = item
                                            editName = item.name
                                            editPortions = item.portions.toString()
                                            editCalories = item.caloriesPerPortion.toString()
                                            editDate = item.date
                                            val parsed = try {
                                                SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).parse(item.date)?.time
                                            } catch (_: Exception) {
                                                null
                                            }
                                            if (parsed != null) {
                                                editDatePickerState.selectedDateMillis = parsed
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Edit", fontSize = 12.sp)
                                    }
                                    Button(
                                        onClick = { itemToDelete = item },
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFFB00020),
                                            contentColor = Color.White
                                        )
                                    ) {
                                        Text("Delete", fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No products scanned today yet.",
                            color = Color.Gray,
                            fontSize = 16.sp
                        )
                    }
                }
            }
        }
    }

    if (itemToEdit != null) {
        AlertDialog(
            onDismissRequest = { itemToEdit = null },
            title = { Text("Edit Logged Meal") },
            text = {
                Column {
                    TextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = { Text("Item Name") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextField(
                        value = editPortions,
                        onValueChange = { editPortions = it },
                        label = { Text("Portions") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextField(
                        value = editCalories,
                        onValueChange = { editCalories = it },
                        label = { Text("Calories per Portion") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { showEditDatePicker = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Date: $editDate")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val targetItem = itemToEdit
                        val portions = editPortions.toDoubleOrNull()
                        val calories = editCalories.toDoubleOrNull()
                        val parsedDate = try {
                            SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).apply { isLenient = false }.parse(editDate.trim())
                        } catch (_: Exception) {
                            null
                        }
                        if (targetItem == null || editName.isBlank() || portions == null || portions <= 0.0 || calories == null || calories < 0.0 || parsedDate == null) {
                            Toast.makeText(context, "Enter valid values and date format yyyy-MM-dd", Toast.LENGTH_SHORT).show()
                        } else {
                            dbhelper.updateScannedItem(
                                id = targetItem.id,
                                name = editName.trim(),
                                portions = portions,
                                caloriesPerPortion = calories,
                                date = editDate.trim()
                            )
                            itemToEdit = null
                            refreshScannedItems()
                            Toast.makeText(context, "Meal updated", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                Button(onClick = { itemToEdit = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showEditDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showEditDatePicker = false },
            confirmButton = {
                Button(
                    onClick = {
                        editDatePickerState.selectedDateMillis?.let { millis ->
                            editDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(millis))
                        }
                        showEditDatePicker = false
                    }
                ) {
                    Text("Confirm")
                }
            },
            dismissButton = {
                Button(onClick = { showEditDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = editDatePickerState)
        }
    }

    if (itemToDelete != null) {
        AlertDialog(
            onDismissRequest = { itemToDelete = null },
            title = { Text("Delete Logged Meal") },
            text = { Text("Remove ${itemToDelete?.name} from today's meals?") },
            confirmButton = {
                Button(
                    onClick = {
                        val targetItem = itemToDelete
                        if (targetItem != null) {
                            dbhelper.deleteScannedItem(targetItem.id)
                            refreshScannedItems()
                            Toast.makeText(context, "Meal deleted", Toast.LENGTH_SHORT).show()
                        }
                        itemToDelete = null
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                Button(onClick = { itemToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun CalendarScreen(navManager: NavController, dbhelper: DatabaseHelper) {
    var currentMonth by remember { mutableStateOf(YearMonth.now()) }
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    val tasks = remember { mutableStateListOf<userTasks>() }
    val calendarScrollState = rememberScrollState()
    var selectedDayCalories by remember { mutableStateOf(0.0) }

    fun refresh() {
        tasks.clear()
        tasks.addAll(dbhelper.getAllTasks())
    }

    LaunchedEffect(Unit) {
        refresh()
    }
    LaunchedEffect(selectedDate) {
        selectedDayCalories = dbhelper.getCaloriesForDate(selectedDate)
    }

    val monthName = currentMonth.month.getDisplayName(TextStyle.FULL, Locale.getDefault())
    val firstDay = currentMonth.atDay(1)
    val daysInMonth = currentMonth.lengthOfMonth()
    val startOffset = (firstDay.dayOfWeek.value % 7) // Sun=0 ... Sat=6

    val tasksForSelectedDay = tasks.filter {
        try {
            it.taskArchived != "yes" && LocalDate.parse(it.taskDue) == selectedDate
        } catch (e: Exception) {
            false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(16.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxSize(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF2C2C2C)),
            shape = RoundedCornerShape(24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(calendarScrollState)
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(onClick = { currentMonth = currentMonth.minusMonths(1) }) { Text("<") }
                    Text(text = "$monthName ${currentMonth.year}", fontSize = 20.sp, color = Color.White, fontWeight = FontWeight.Bold)
                    Button(onClick = { currentMonth = currentMonth.plusMonths(1) }) { Text(">") }
                }

                Text(
                    text = "Tap a day to view tasks", 
                    modifier = Modifier.padding(top = 12.dp, bottom = 12.dp), 
                    color = Color.LightGray,
                    fontSize = 14.sp
                )

                val weekdayHeaders = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    weekdayHeaders.forEach { day ->
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = day,
                                color = Color(0xFFFFAA33),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // 7-column month grid (as rows)
                val totalCells = startOffset + daysInMonth
                val rows = (totalCells + 6) / 7

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (row in 0 until rows) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            for (col in 0..6) {
                                val cellIndex = row * 7 + col
                                val dayNumber = cellIndex - startOffset + 1
                                if (dayNumber in 1..daysInMonth) {
                                    val date = currentMonth.atDay(dayNumber)
                                    val isSelected = date == selectedDate
                                    val count = tasks.count {
                                        try {
                                            it.taskArchived != "yes" && LocalDate.parse(it.taskDue) == date
                                        } catch (e: Exception) {
                                            false
                                        }
                                    }
                                    
                                    val buttonColor = if (isSelected) Color(0xFFFFAA33) else Color(0xFF3D3D3D)
                                    val textColor = if (isSelected) Color.Black else Color.White

                                    Button(
                                        onClick = { selectedDate = date },
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.buttonColors(containerColor = buttonColor),
                                        contentPadding = PaddingValues(0.dp),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(text = "$dayNumber", color = textColor, fontSize = 14.sp)
                                            if (count > 0) {
                                                Text(text = "($count)", color = textColor.copy(alpha = 0.7f), fontSize = 10.sp)
                                            }
                                        }
                                    }
                                } else {
                                    Box(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                Text(
                    text = "Tasks on ${selectedDate}",
                    fontSize = 18.sp,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 24.dp, bottom = 12.dp)
                )
                Text(
                    text = "Total calories: ${"%.1f".format(selectedDayCalories)} kcal",
                    color = Color(0xFFFFAA33),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                if (tasksForSelectedDay.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("No tasks due on this day.", color = Color.Gray)
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        tasksForSelectedDay.forEach { task ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF1F1F1F)),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, Color(0xFFFFAA33).copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = task.taskName,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = if (task.taskComplete == "yes") "Completed" else "Pending",
                                            color = if (task.taskComplete == "yes") Color(0xFF7ED957) else Color(0xFFFFAA33),
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp
                                        )
                                    }
                                    if (task.taskNotes.isNotEmpty()) {
                                        Text(
                                            text = "Notes: ${task.taskNotes}",
                                            color = Color(0xFFE6E6E6),
                                            fontSize = 14.sp
                                        )
                                    }
                                    Text(
                                        text = "Due: ${task.taskDue}",
                                        color = Color(0xFFB8B8B8),
                                        fontSize = 13.sp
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



@OptIn(ExperimentalMaterial3Api::class)



@Composable
fun ScanScreen(
    navManager: NavController,
    dbhelper: DatabaseHelper,
    barcodeResultLauncher: ActivityResultLauncher<BarcodeScannerScreenConfiguration>,
    scannedResults: MutableList<String>,
    pendingScannedItems: MutableList<PendingScannedItem>,
    onSavePendingScannedItem: (Double) -> Unit,
    onDismissPendingScannedItem: () -> Unit,
    onManualAddScannedItem: (String, Double, Double) -> Unit,
    onQuickAddScannedItem: (String, Double, Double, String) -> Unit
){
    val context = LocalContext.current
    var showManualAddDialog by remember { mutableStateOf(false) }
    var showPresetAddDialog by remember { mutableStateOf(false) }
    var manualName by remember { mutableStateOf("") }
    var manualPortions by remember { mutableStateOf("1") }
    var manualCalories by remember { mutableStateOf("") }
    var presetName by remember { mutableStateOf("") }
    var presetPortions by remember { mutableStateOf("1") }
    var presetCalories by remember { mutableStateOf("") }
    var pendingPortions by remember { mutableStateOf("1") }
    var showQuickAddDialog by remember { mutableStateOf(false) }
    var quickAddName by remember { mutableStateOf("") }
    var quickAddPortions by remember { mutableStateOf("1") }
    var quickAddCaloriesPerPortion by remember { mutableStateOf(0.0) }
    var quickAddDate by remember {
        mutableStateOf(SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()))
    }
    var showQuickAddDatePicker by remember { mutableStateOf(false) }
    val quickAddDatePickerState = rememberDatePickerState()
    val recentBarcodeHistory = remember { mutableStateListOf<BarcodeHistoryItem>() }
    val mealPresets = remember { mutableStateListOf<MealPreset>() }
    var hasCameraPermission by remember { 
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    fun refreshQuickAddData() {
        recentBarcodeHistory.clear()
        recentBarcodeHistory.addAll(dbhelper.getBarcodeHistory())
        mealPresets.clear()
        mealPresets.addAll(dbhelper.getMealPresets())
    }

    LaunchedEffect(Unit) {
        refreshQuickAddData()
    }

    LaunchedEffect(scannedResults.size, pendingScannedItems.size) {
        refreshQuickAddData()
    }
    
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasCameraPermission = isGranted
        if (isGranted) {
            // Launch scanner after permission is granted
            val config = BarcodeScannerScreenConfiguration().apply {
                this.useCase = MultipleScanningMode().apply {
                    this.arOverlay.visible = true
                    this.arOverlay.automaticSelectionEnabled = false
                }
            }
            barcodeResultLauncher.launch(config)
        }
    }
    
    fun launchScanner() {
        if (hasCameraPermission) {
            val config = BarcodeScannerScreenConfiguration().apply {
                this.useCase = MultipleScanningMode().apply {
                    this.arOverlay.visible = true
                    this.arOverlay.automaticSelectionEnabled = false
                }
            }
            barcodeResultLauncher.launch(config)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top
    ) {
        Button(
            onClick = { navManager.popBackStack() },
            modifier = Modifier.align(Alignment.Start).padding(bottom = 8.dp)
        ) {
            Text(text = "Back")
        }
        Card(
            modifier = Modifier.fillMaxSize(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF2C2C2C)),
            shape = RoundedCornerShape(24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Top
            ) {
                Text(
                    text = "Barcode Scanner",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(bottom = 24.dp)
                )
                
                Button(
                    onClick = { launchScanner() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFAA33), contentColor = Color.Black)
                ) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    Text("Scan Barcodes", fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = { showManualAddDialog = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Manual Add", fontSize = 12.sp)
                    }
                    Button(
                        onClick = { showPresetAddDialog = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Add Preset", fontSize = 12.sp)
                    }
                }
                
                if (!hasCameraPermission) {
                    Text(
                        text = "Camera permission required",
                        fontSize = 12.sp,
                        color = Color.Red,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }

                val scrollState = rememberScrollState()
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(top = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    if (scannedResults.isNotEmpty()) {
                        Button(
                            onClick = {
                                scannedResults.clear()
                                dbhelper.clearScannedItems()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.DarkGray)
                        ) {
                            Text("Clear Results")
                        }
                    }

                    if (mealPresets.isNotEmpty()) {
                        Text(text = "Preset Meals", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        mealPresets.forEach { preset ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFF3D3D3D), RoundedCornerShape(16.dp))
                                    .border(1.dp, Color.Gray.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                                    .padding(16.dp)
                            ) {
                                Text(text = preset.presetName, fontSize = 16.sp, color = Color.White, fontWeight = FontWeight.Bold)
                                Text(text = "${preset.portions} portions • ${preset.caloriesPerPortion} kcal", color = Color.LightGray)
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            quickAddName = preset.presetName
                                            quickAddPortions = preset.portions.toString()
                                            quickAddCaloriesPerPortion = preset.caloriesPerPortion
                                            quickAddDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                                            showQuickAddDialog = true
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Add", fontSize = 12.sp)
                                    }
                                    Button(
                                        onClick = {
                                            dbhelper.deleteMealPreset(preset.id)
                                            refreshQuickAddData()
                                        },
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = Color.Red)
                                    ) {
                                        Text("Delete", fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }

                    if (recentBarcodeHistory.isNotEmpty()) {
                        Text(text = "Recent Scans", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        recentBarcodeHistory.forEach { historyItem ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFF3D3D3D), RoundedCornerShape(16.dp))
                                    .border(1.dp, Color.Gray.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                                    .padding(16.dp)
                            ) {
                                Text(text = historyItem.name, fontSize = 16.sp, color = Color.White, fontWeight = FontWeight.Bold)
                                Text(text = "${historyItem.caloriesPerPortion} kcal/portion", color = Color.LightGray)
                                Button(
                                    onClick = {
                                        quickAddName = historyItem.name
                                        quickAddPortions = "1"
                                        quickAddCaloriesPerPortion = historyItem.caloriesPerPortion
                                        quickAddDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                                        showQuickAddDialog = true
                                    },
                                    modifier = Modifier.padding(top = 8.dp).fillMaxWidth()
                                ) {
                                    Text("Add Again", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                    
                    if (scannedResults.isNotEmpty()) {
                        Text(text = "Scanned Results", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        scannedResults.forEach { result ->
                            Text(
                                text = result,
                                color = Color.White,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFF3D3D3D), RoundedCornerShape(16.dp))
                                    .padding(16.dp),
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }
        }
    }

    if (pendingScannedItems.isNotEmpty()) {
        val pendingItem = pendingScannedItems.first()
        AlertDialog(
            onDismissRequest = {
                pendingPortions = "1"
                onDismissPendingScannedItem()
            },
            title = { Text("Set Portions") },
            text = {
                Column {
                    Text("${pendingItem.name}")
                    Text("Calories/portion: ${pendingItem.caloriesPerPortion} kcal")
                    Text("Date: ${pendingItem.date}")
                    TextField(
                        value = pendingPortions,
                        onValueChange = { pendingPortions = it },
                        label = { Text("Portions") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val portions = pendingPortions.toDoubleOrNull()
                        if (portions == null || portions <= 0.0) {
                            Toast.makeText(context, "Enter a valid portions value", Toast.LENGTH_SHORT).show()
                        } else {
                            onSavePendingScannedItem(portions)
                            pendingPortions = "1"
                        }
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                Button(
                    onClick = {
                        pendingPortions = "1"
                        onDismissPendingScannedItem()
                    }
                ) {
                    Text("Skip")
                }
            }
        )
    }

    if (showManualAddDialog) {
        AlertDialog(
            onDismissRequest = { showManualAddDialog = false },
            title = { Text("Manual Add Item") },
            text = {
                Column {
                    TextField(
                        value = manualName,
                        onValueChange = { manualName = it },
                        label = { Text("Item Name") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextField(
                        value = manualPortions,
                        onValueChange = { manualPortions = it },
                        label = { Text("Portions") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextField(
                        value = manualCalories,
                        onValueChange = { manualCalories = it },
                        label = { Text("Calories per Portion") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val portions = manualPortions.toDoubleOrNull()
                        val calories = manualCalories.toDoubleOrNull()
                        if (manualName.isBlank() || portions == null || portions <= 0.0 || calories == null || calories < 0.0) {
                            Toast.makeText(context, "Enter valid name, portions and calories", Toast.LENGTH_SHORT).show()
                        } else {
                            onManualAddScannedItem(manualName.trim(), portions, calories)
                            manualName = ""
                            manualPortions = "1"
                            manualCalories = ""
                            refreshQuickAddData()
                            showManualAddDialog = false
                        }
                    }
                ) {
                    Text("Add")
                }
            },
            dismissButton = {
                Button(
                    onClick = {
                        showManualAddDialog = false
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showPresetAddDialog) {
        AlertDialog(
            onDismissRequest = { showPresetAddDialog = false },
            title = { Text("Create Meal Preset") },
            text = {
                Column {
                    TextField(
                        value = presetName,
                        onValueChange = { presetName = it },
                        label = { Text("Preset Name") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextField(
                        value = presetPortions,
                        onValueChange = { presetPortions = it },
                        label = { Text("Default Portions") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextField(
                        value = presetCalories,
                        onValueChange = { presetCalories = it },
                        label = { Text("Calories per Portion") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val portions = presetPortions.toDoubleOrNull()
                        val calories = presetCalories.toDoubleOrNull()
                        if (presetName.isBlank() || portions == null || portions <= 0.0 || calories == null || calories < 0.0) {
                            Toast.makeText(context, "Enter valid preset values", Toast.LENGTH_SHORT).show()
                        } else {
                            dbhelper.insertMealPreset(
                                presetName = presetName.trim(),
                                portions = portions,
                                caloriesPerPortion = calories
                            )
                            presetName = ""
                            presetPortions = "1"
                            presetCalories = ""
                            refreshQuickAddData()
                            showPresetAddDialog = false
                        }
                    }
                ) {
                    Text("Save Preset")
                }
            },
            dismissButton = {
                Button(onClick = { showPresetAddDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showQuickAddDialog) {
        AlertDialog(
            onDismissRequest = { showQuickAddDialog = false },
            title = { Text("Quick Add Meal") },
            text = {
                Column {
                    Text(text = quickAddName)
                    Text(text = "Calories/portion: $quickAddCaloriesPerPortion kcal")
                    TextField(
                        value = quickAddPortions,
                        onValueChange = { quickAddPortions = it },
                        label = { Text("Portions") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { showQuickAddDatePicker = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Date: $quickAddDate")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val portions = quickAddPortions.toDoubleOrNull()
                        if (portions == null || portions <= 0.0) {
                            Toast.makeText(context, "Enter valid portions", Toast.LENGTH_SHORT).show()
                        } else {
                            onQuickAddScannedItem(
                                quickAddName,
                                portions,
                                quickAddCaloriesPerPortion,
                                quickAddDate
                            )
                            Toast.makeText(context, "Quick add saved", Toast.LENGTH_SHORT).show()
                            refreshQuickAddData()
                            showQuickAddDialog = false
                        }
                    }
                ) {
                    Text("Add")
                }
            },
            dismissButton = {
                Button(onClick = { showQuickAddDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showQuickAddDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showQuickAddDatePicker = false },
            confirmButton = {
                Button(
                    onClick = {
                        quickAddDatePickerState.selectedDateMillis?.let { millis ->
                            quickAddDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(millis))
                        }
                        showQuickAddDatePicker = false
                    }
                ) {
                    Text("Confirm")
                }
            },
            dismissButton = {
                Button(onClick = { showQuickAddDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = quickAddDatePickerState)
        }
    }
}

