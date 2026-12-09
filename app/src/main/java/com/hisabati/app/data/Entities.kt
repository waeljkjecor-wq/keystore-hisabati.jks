package com.hisabati.app.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "categories")
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val color: Int,
    val budget: Long = 0,
    val sortOrder: Int = 0,
    val archived: Boolean = false
)

@Entity(tableName = "income_sources")
data class IncomeSource(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val recurring: Boolean = true,
    val amount: Long = 0,
    val dayOfMonth: Int = 1,
    val isSalary: Boolean = false,
    val archived: Boolean = false
)

@Entity(
    tableName = "transactions",
    indices = [Index("day"), Index("categoryId"), Index("sourceId")]
)
data class Txn(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: Int,
    val amount: Long,
    val day: Long,
    val categoryId: Long? = null,
    val sourceId: Long? = null,
    val note: String = "",
    val receipt: String? = null
) {
    companion object {
        const val EXPENSE = 0
        const val INCOME = 1
    }
}

@Entity(tableName = "debts")
data class Debt(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val person: String,
    val direction: Int,
    val amount: Long,
    val startDay: Long,
    val dueDay: Long? = null,
    val note: String = ""
) {
    companion object {
        const val OWED_TO_ME = 0
        const val I_OWE = 1
    }
}

@Entity(tableName = "debt_payments", indices = [Index("debtId")])
data class DebtPayment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val debtId: Long,
    val amount: Long,
    val day: Long,
    val note: String = ""
)

@Entity(tableName = "reminders")
data class Reminder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val kind: Int,
    val amount: Long,
    val dueDay: Long,
    val repeatMonthly: Boolean = true,
    val totalCount: Int = 0,
    val paidCount: Int = 0,
    val daysBefore: Int = 2,
    val categoryId: Long? = null,
    val active: Boolean = true
) {
    companion object {
        const val BILL = 0
        const val INSTALLMENT = 1
        const val OTHER = 2
    }
}

@Entity(tableName = "goals")
data class Goal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val target: Long,
    val deadline: Long? = null,
    val color: Int
)

@Entity(tableName = "goal_deposits", indices = [Index("goalId")])
data class GoalDeposit(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val goalId: Long,
    val amount: Long,
    val day: Long
)

// ---- نتائج الاستعلامات ----

data class TxRow(
    @Embedded val tx: Txn,
    val catName: String?,
    val catColor: Int?,
    val srcName: String?
)

data class CatSpend(
    val id: Long,
    val name: String,
    val color: Int,
    val budget: Long,
    val spent: Long
)

data class NameTotal(val name: String?, val total: Long)

data class DebtRow(
    @Embedded val debt: Debt,
    val paid: Long
) {
    fun remaining(): Long = (debt.amount - paid).coerceAtLeast(0)
    fun closed(): Boolean = paid >= debt.amount
}

data class GoalRow(
    @Embedded val goal: Goal,
    val saved: Long
)
