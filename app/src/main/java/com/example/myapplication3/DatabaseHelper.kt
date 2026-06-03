package com.example.dissertationapplication

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Build
import androidx.annotation.RequiresApi
import java.time.LocalDate

data class userTasks(
    val id: String,
    val taskName: String,
    val taskDue: String,
    val taskNotes: String,
    val taskComplete: String, // "no" or "yes"
    val taskArchived: String // "no" or "yes"
)

data class ScannedItem(
    val id: Long,
    val name: String,
    val portions: Double,
    val caloriesPerPortion: Double,
    val date: String
)

data class BarcodeHistoryItem(
    val id: Long,
    val barcode: String,
    val name: String,
    val caloriesPerPortion: Double,
    val date: String
)

data class MealPreset(
    val id: Long,
    val presetName: String,
    val portions: Double,
    val caloriesPerPortion: Double
)

class DatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    companion object {
        val DATABASE_NAME = "user_database.db"
        val DATABASE_VERSION = 6

        val taskTable = "userTasks"//user tasks table
        const val task_id = "task_id"
        const val taskName = "taskName"
        const val taskDue = "taskDue"
        const val taskNotes = "taskNotes"
        const val taskComplete = "taskComplete"
        const val taskArchived = "taskArchived"

        const val scannedItemsTable = "scannedItems"
        const val scannedItemId = "scan_id"
        const val scannedItemName = "name"
        const val scannedItemPortions = "portions"
        const val scannedItemCaloriesPerPortion = "calories_per_portion"
        const val scannedItemDate = "date"

        const val barcodeHistoryTable = "barcodeHistory"
        const val barcodeHistoryId = "history_id"
        const val barcodeHistoryBarcode = "barcode"
        const val barcodeHistoryName = "name"
        const val barcodeHistoryCaloriesPerPortion = "calories_per_portion"
        const val barcodeHistoryDate = "date"

        const val mealPresetsTable = "mealPresets"
        const val mealPresetId = "preset_id"
        const val mealPresetName = "preset_name"
        const val mealPresetPortions = "portions"
        const val mealPresetCaloriesPerPortion = "calories_per_portion"

        const val userSettingsTable = "userSettings"
        const val settingKey = "key"
        const val settingValue = "value"
        const val weeklyCalorieGoalKey = "weeklyCalorieGoal"
    }

    override fun onCreate(db: SQLiteDatabase?) {//creates all tables
        val taskQuery =
            "CREATE TABLE ${taskTable} (" +
                    "$task_id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "$taskName TEXT, " +
                    "$taskDue TEXT, " +
                    "$taskNotes TEXT, " +
                    "$taskComplete TEXT DEFAULT 'no', " +
                    "$taskArchived TEXT DEFAULT 'no'" +
                    ")";

        val scannedItemsQuery =
            "CREATE TABLE $scannedItemsTable (" +
                    "$scannedItemId INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "$scannedItemName TEXT NOT NULL, " +
                    "$scannedItemPortions REAL NOT NULL, " +
                    "$scannedItemCaloriesPerPortion REAL NOT NULL, " +
                    "$scannedItemDate TEXT NOT NULL" +
                    ");"

        val barcodeHistoryQuery =
            "CREATE TABLE $barcodeHistoryTable (" +
                    "$barcodeHistoryId INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "$barcodeHistoryBarcode TEXT NOT NULL, " +
                    "$barcodeHistoryName TEXT NOT NULL, " +
                    "$barcodeHistoryCaloriesPerPortion REAL NOT NULL, " +
                    "$barcodeHistoryDate TEXT NOT NULL" +
                    ");"

        val mealPresetsQuery =
            "CREATE TABLE $mealPresetsTable (" +
                    "$mealPresetId INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "$mealPresetName TEXT NOT NULL, " +
                    "$mealPresetPortions REAL NOT NULL, " +
                    "$mealPresetCaloriesPerPortion REAL NOT NULL" +
                    ");"

        val userSettingsQuery =
            "CREATE TABLE $userSettingsTable (" +
                    "$settingKey TEXT PRIMARY KEY, " +
                    "$settingValue TEXT NOT NULL" +
                    ");"

        db?.execSQL(taskQuery)
        db?.execSQL(scannedItemsQuery)
        db?.execSQL(barcodeHistoryQuery)
        db?.execSQL(mealPresetsQuery)
        db?.execSQL(userSettingsQuery)
    }

    override fun onUpgrade(db: SQLiteDatabase?, oldVersion: Int, newVersion: Int) {
        db?.execSQL("DROP TABLE IF EXISTS $userSettingsTable")
        db?.execSQL("DROP TABLE IF EXISTS $mealPresetsTable")
        db?.execSQL("DROP TABLE IF EXISTS $barcodeHistoryTable")
        db?.execSQL("DROP TABLE IF EXISTS $scannedItemsTable")
        db?.execSQL("DROP TABLE IF EXISTS ${taskTable}")
        onCreate(db)
    }


    fun insertTask(task: userTasks): Long {
        val db = this.writableDatabase
        val contentValues = ContentValues()
        contentValues.put(taskName, task.taskName)
        contentValues.put(taskDue, task.taskDue)
        contentValues.put(taskNotes, task.taskNotes)
        contentValues.put(taskComplete, task.taskComplete)
        contentValues.put(taskArchived, task.taskArchived)
        val result = db.insert(taskTable, null, contentValues)
        db.close()
        return result
    }


    fun getAllTasks(): List<userTasks> {
        val taskList = mutableListOf<userTasks>()
        val db = this.readableDatabase
        val cursor: Cursor = db.rawQuery("SELECT * FROM $taskTable", null)

        if (cursor.moveToFirst()) {
            do {
                val id = cursor.getString(cursor.getColumnIndexOrThrow(task_id))
                val name = cursor.getString(cursor.getColumnIndexOrThrow(taskName))
                val due = cursor.getString(cursor.getColumnIndexOrThrow(taskDue))
                val notes = cursor.getString(cursor.getColumnIndexOrThrow(taskNotes))
                val complete = cursor.getString(cursor.getColumnIndexOrThrow(taskComplete))
                val archived = cursor.getString(cursor.getColumnIndexOrThrow(taskArchived))
                val task = userTasks(id, name, due, notes, complete, archived)
                taskList.add(task)
            } while (cursor.moveToNext())
        }
        cursor.close()
        db.close()
        return taskList
    }

    // Update a task
    fun updateTask(task: userTasks): Int {
        val db = this.writableDatabase
        val contentValues = ContentValues()
        contentValues.put(taskName, task.taskName)
        contentValues.put(taskDue, task.taskDue)
        contentValues.put(taskNotes, task.taskNotes)
        contentValues.put(taskComplete, task.taskComplete)
        contentValues.put(taskArchived, task.taskArchived)
        val result = db.update(taskTable, contentValues, "$task_id = ?", arrayOf(task.id))
        db.close()
        return result
    }

    // Delete a task
    fun deleteTask(taskId: String): Int {
        val db = this.writableDatabase
        val result = db.delete(taskTable, "$task_id = ?", arrayOf(taskId))
        db.close()
        return result
    }

    fun insertScannedItem(
        name: String,
        portions: Double,
        caloriesPerPortion: Double,
        date: String
    ): Long {
        val db = this.writableDatabase
        val contentValues = ContentValues().apply {
            put(scannedItemName, name)
            put(scannedItemPortions, portions)
            put(scannedItemCaloriesPerPortion, caloriesPerPortion)
            put(scannedItemDate, date)
        }
        val result = db.insert(scannedItemsTable, null, contentValues)
        db.close()
        return result
    }

    fun getAllScannedItems(): List<ScannedItem> {
        val items = mutableListOf<ScannedItem>()
        val db = this.readableDatabase
        val cursor: Cursor = db.rawQuery(
            "SELECT * FROM $scannedItemsTable ORDER BY $scannedItemDate DESC, $scannedItemId DESC",
            null
        )

        if (cursor.moveToFirst()) {
            do {
                items.add(
                    ScannedItem(
                        id = cursor.getLong(cursor.getColumnIndexOrThrow(scannedItemId)),
                        name = cursor.getString(cursor.getColumnIndexOrThrow(scannedItemName)),
                        portions = cursor.getDouble(cursor.getColumnIndexOrThrow(scannedItemPortions)),
                        caloriesPerPortion = cursor.getDouble(cursor.getColumnIndexOrThrow(scannedItemCaloriesPerPortion)),
                        date = cursor.getString(cursor.getColumnIndexOrThrow(scannedItemDate))
                    )
                )
            } while (cursor.moveToNext())
        }

        cursor.close()
        db.close()
        return items
    }

    fun clearScannedItems(): Int {
        val db = this.writableDatabase
        val deletedCount = db.delete(scannedItemsTable, null, null)
        db.close()
        return deletedCount
    }

    fun updateScannedItem(
        id: Long,
        name: String,
        portions: Double,
        caloriesPerPortion: Double,
        date: String
    ): Int {
        val db = this.writableDatabase
        val values = ContentValues().apply {
            put(scannedItemName, name)
            put(scannedItemPortions, portions)
            put(scannedItemCaloriesPerPortion, caloriesPerPortion)
            put(scannedItemDate, date)
        }
        val result = db.update(
            scannedItemsTable,
            values,
            "$scannedItemId = ?",
            arrayOf(id.toString())
        )
        db.close()
        return result
    }

    fun deleteScannedItem(id: Long): Int {
        val db = this.writableDatabase
        val result = db.delete(
            scannedItemsTable,
            "$scannedItemId = ?",
            arrayOf(id.toString())
        )
        db.close()
        return result
    }

    fun upsertBarcodeHistoryItem(
        barcode: String,
        name: String,
        caloriesPerPortion: Double,
        date: String
    ) {
        val db = this.writableDatabase
        val contentValues = ContentValues().apply {
            put(barcodeHistoryName, name)
            put(barcodeHistoryCaloriesPerPortion, caloriesPerPortion)
            put(barcodeHistoryDate, date)
        }
        val updatedRows = db.update(
            barcodeHistoryTable,
            contentValues,
            "$barcodeHistoryBarcode = ?",
            arrayOf(barcode)
        )
        if (updatedRows == 0) {
            val insertValues = ContentValues().apply {
                put(barcodeHistoryBarcode, barcode)
                put(barcodeHistoryName, name)
                put(barcodeHistoryCaloriesPerPortion, caloriesPerPortion)
                put(barcodeHistoryDate, date)
            }
            db.insert(barcodeHistoryTable, null, insertValues)
        }
        db.close()
    }

    fun getBarcodeHistory(limit: Int = 20): List<BarcodeHistoryItem> {
        val items = mutableListOf<BarcodeHistoryItem>()
        val db = this.readableDatabase
        val cursor: Cursor = db.rawQuery(
            "SELECT * FROM $barcodeHistoryTable ORDER BY $barcodeHistoryDate DESC, $barcodeHistoryId DESC LIMIT ?",
            arrayOf(limit.toString())
        )
        if (cursor.moveToFirst()) {
            do {
                items.add(
                    BarcodeHistoryItem(
                        id = cursor.getLong(cursor.getColumnIndexOrThrow(barcodeHistoryId)),
                        barcode = cursor.getString(cursor.getColumnIndexOrThrow(barcodeHistoryBarcode)),
                        name = cursor.getString(cursor.getColumnIndexOrThrow(barcodeHistoryName)),
                        caloriesPerPortion = cursor.getDouble(cursor.getColumnIndexOrThrow(barcodeHistoryCaloriesPerPortion)),
                        date = cursor.getString(cursor.getColumnIndexOrThrow(barcodeHistoryDate))
                    )
                )
            } while (cursor.moveToNext())
        }
        cursor.close()
        db.close()
        return items
    }

    fun insertMealPreset(
        presetName: String,
        portions: Double,
        caloriesPerPortion: Double
    ): Long {
        val db = this.writableDatabase
        val values = ContentValues().apply {
            put(mealPresetName, presetName)
            put(mealPresetPortions, portions)
            put(mealPresetCaloriesPerPortion, caloriesPerPortion)
        }
        val result = db.insert(mealPresetsTable, null, values)
        db.close()
        return result
    }

    fun getMealPresets(): List<MealPreset> {
        val presets = mutableListOf<MealPreset>()
        val db = this.readableDatabase
        val cursor: Cursor = db.rawQuery(
            "SELECT * FROM $mealPresetsTable ORDER BY $mealPresetName ASC",
            null
        )
        if (cursor.moveToFirst()) {
            do {
                presets.add(
                    MealPreset(
                        id = cursor.getLong(cursor.getColumnIndexOrThrow(mealPresetId)),
                        presetName = cursor.getString(cursor.getColumnIndexOrThrow(mealPresetName)),
                        portions = cursor.getDouble(cursor.getColumnIndexOrThrow(mealPresetPortions)),
                        caloriesPerPortion = cursor.getDouble(cursor.getColumnIndexOrThrow(mealPresetCaloriesPerPortion))
                    )
                )
            } while (cursor.moveToNext())
        }
        cursor.close()
        db.close()
        return presets
    }

    fun deleteMealPreset(presetId: Long): Int {
        val db = this.writableDatabase
        val result = db.delete(mealPresetsTable, "$mealPresetId = ?", arrayOf(presetId.toString()))
        db.close()
        return result
    }

    fun setWeeklyCalorieGoal(goalCalories: Double) {
        val db = this.writableDatabase
        val values = ContentValues().apply {
            put(settingKey, weeklyCalorieGoalKey)
            put(settingValue, goalCalories.toString())
        }
        db.insertWithOnConflict(userSettingsTable, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        db.close()
    }

    fun getWeeklyCalorieGoal(defaultGoalCalories: Double = 14000.0): Double {
        val db = this.readableDatabase
        val cursor = db.rawQuery(
            "SELECT $settingValue FROM $userSettingsTable WHERE $settingKey = ?",
            arrayOf(weeklyCalorieGoalKey)
        )
        val goal = if (cursor.moveToFirst()) {
            cursor.getString(cursor.getColumnIndexOrThrow(settingValue)).toDoubleOrNull()
        } else {
            null
        }
        cursor.close()
        db.close()
        return goal ?: defaultGoalCalories
    }

    @RequiresApi(Build.VERSION_CODES.O)
    fun getWeeklyCaloriesConsumed(weekStart: LocalDate, weekEnd: LocalDate): Double {
        val items = getAllScannedItems()
        var total = 0.0
        for (item in items) {
            val d = try {
                LocalDate.parse(item.date)
            } catch (_: Exception) {
                null
            }
            if (d != null && !d.isBefore(weekStart) && !d.isAfter(weekEnd)) {
                total += item.portions * item.caloriesPerPortion
            }
        }
        return total
    }

    @RequiresApi(Build.VERSION_CODES.O)
    fun getCaloriesForDate(date: LocalDate): Double {
        val items = getAllScannedItems()
        var total = 0.0
        for (item in items) {
            val d = try {
                LocalDate.parse(item.date)
            } catch (_: Exception) {
                null
            }
            if (d == date) {
                total += item.portions * item.caloriesPerPortion
            }
        }
        return total
    }

    @RequiresApi(Build.VERSION_CODES.O)
    fun getTasksDueToday(): List<userTasks> {
        val today = LocalDate.now()
        return getAllTasks().filter { task ->
            if (task.taskArchived == "yes") return@filter false
            try {
                LocalDate.parse(task.taskDue) == today
            } catch (_: Exception) {
                false
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun hasCompletedTaskDueOn(date: LocalDate): Boolean {
        return getAllTasks().any { task ->
            if (task.taskArchived == "yes" || task.taskComplete != "yes") return@any false
            try {
                LocalDate.parse(task.taskDue) == date
            } catch (_: Exception) {
                false
            }
        }
    }

    //Consecutive days (ending today or yesterday if today is empty) with at least one logged meal (calories > 0)
    @RequiresApi(Build.VERSION_CODES.O)
    fun getMealLoggingStreak(): Int {
        var streak = 0
        var d = LocalDate.now()
        if (getCaloriesForDate(d) == 0.0) d = d.minusDays(1)
        while (getCaloriesForDate(d) > 0.0) {
            streak++
            d = d.minusDays(1)
        }
        return streak
    }

    //Consecutive days with at least one completed task due that day.
    @RequiresApi(Build.VERSION_CODES.O)
    fun getTaskCompletionStreak(): Int {
        var streak = 0
        var d = LocalDate.now()
        if (!hasCompletedTaskDueOn(d)) d = d.minusDays(1)
        while (hasCompletedTaskDueOn(d)) {
            streak++
            d = d.minusDays(1)
        }
        return streak
    }
}