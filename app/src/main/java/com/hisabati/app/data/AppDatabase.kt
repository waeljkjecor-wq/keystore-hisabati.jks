package com.hisabati.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.hisabati.app.util.Palette

@Database(
    entities = [
        Category::class, IncomeSource::class, Txn::class, Debt::class, DebtPayment::class,
        Reminder::class, Goal::class, GoalDeposit::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AppDao

    companion object {
        const val NAME = "hisabati.db"

        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: build(context.applicationContext).also { instance = it }
            }

        fun closeInstance() {
            synchronized(this) {
                instance?.close()
                instance = null
            }
        }

        private fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, NAME)
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        seed(db)
                    }
                })
                .build()

        private fun seed(db: SupportSQLiteDatabase) {
            val cats = listOf(
                "الطعام والسوق", "المواصلات والوقود", "الفواتير والمولّدة", "الإيجار والسكن",
                "الصحة والعلاج", "التعليم والمدارس", "الملابس", "المناسبات والهدايا", "الترفيه", "أخرى"
            )
            cats.forEachIndexed { i, name ->
                db.execSQL(
                    "INSERT INTO categories(name, color, budget, sortOrder, archived) VALUES(?, ?, 0, ?, 0)",
                    arrayOf<Any>(name, Palette.colors[i % Palette.colors.size], i)
                )
            }
            db.execSQL(
                "INSERT INTO income_sources(name, recurring, amount, dayOfMonth, isSalary, archived) VALUES(?, 1, 0, 1, 1, 0)",
                arrayOf<Any>("الراتب")
            )
        }
    }
}
