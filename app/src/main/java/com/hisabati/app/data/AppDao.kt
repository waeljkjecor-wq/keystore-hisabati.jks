package com.hisabati.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

private const val TX_SELECT =
    "SELECT t.*, c.name AS catName, c.color AS catColor, s.name AS srcName FROM transactions t " +
        "LEFT JOIN categories c ON c.id = t.categoryId " +
        "LEFT JOIN income_sources s ON s.id = t.sourceId"

@Dao
interface AppDao {

    // يتغيّر عند أي تعديل في أي جدول، تستخدمه الشاشات لتحديث نفسها
    @Query(
        "SELECT (SELECT COUNT(*) FROM transactions) + (SELECT COUNT(*) FROM categories) + " +
            "(SELECT COUNT(*) FROM income_sources) + (SELECT COUNT(*) FROM debts) + " +
            "(SELECT COUNT(*) FROM debt_payments) + (SELECT COUNT(*) FROM reminders) + " +
            "(SELECT COUNT(*) FROM goals) + (SELECT COUNT(*) FROM goal_deposits)"
    )
    fun changes(): Flow<Long>

    // ---------- التصنيفات ----------
    @Query("SELECT * FROM categories WHERE archived = 0 ORDER BY sortOrder, id")
    suspend fun categories(): List<Category>

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun category(id: Long): Category?

    @Insert
    suspend fun insertCategory(c: Category): Long

    @Update
    suspend fun updateCategory(c: Category)

    // ---------- مصادر الدخل ----------
    @Query("SELECT * FROM income_sources WHERE archived = 0 ORDER BY isSalary DESC, id")
    suspend fun sources(): List<IncomeSource>

    @Insert
    suspend fun insertSource(s: IncomeSource): Long

    @Update
    suspend fun updateSource(s: IncomeSource)

    @Query("UPDATE income_sources SET isSalary = 0 WHERE id != :id")
    suspend fun clearSalaryExcept(id: Long)

    @Query("SELECT * FROM income_sources WHERE isSalary = 1 AND archived = 0 LIMIT 1")
    suspend fun salarySource(): IncomeSource?

    @Query(
        "SELECT t.day FROM transactions t INNER JOIN income_sources s ON s.id = t.sourceId " +
            "WHERE t.type = 1 AND s.isSalary = 1 ORDER BY t.day"
    )
    suspend fun salaryDays(): List<Long>

    @Query("SELECT COUNT(*) FROM transactions WHERE sourceId = :src AND type = 1 AND day BETWEEN :from AND :to")
    suspend fun countFromSource(src: Long, from: Long, to: Long): Int

    // ---------- المعاملات ----------
    @Insert
    suspend fun insertTxn(t: Txn): Long

    @Update
    suspend fun updateTxn(t: Txn)

    @Delete
    suspend fun deleteTxn(t: Txn)

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun txn(id: Long): Txn?

    @Query("$TX_SELECT WHERE t.day BETWEEN :from AND :to ORDER BY t.day DESC, t.id DESC")
    suspend fun txRows(from: Long, to: Long): List<TxRow>

    @Query("$TX_SELECT ORDER BY t.day DESC, t.id DESC LIMIT :n")
    suspend fun recent(n: Int): List<TxRow>

    @Query("SELECT COALESCE(SUM(amount), 0) FROM transactions WHERE type = :type AND day BETWEEN :from AND :to")
    suspend fun sum(type: Int, from: Long, to: Long): Long

    @Query(
        "SELECT c.id AS id, c.name AS name, c.color AS color, c.budget AS budget, " +
            "COALESCE(SUM(t.amount), 0) AS spent FROM categories c " +
            "LEFT JOIN transactions t ON t.categoryId = c.id AND t.type = 0 AND t.day BETWEEN :from AND :to " +
            "WHERE c.archived = 0 OR t.id IS NOT NULL " +
            "GROUP BY c.id ORDER BY spent DESC"
    )
    suspend fun catSpend(from: Long, to: Long): List<CatSpend>

    @Query("SELECT COALESCE(SUM(amount), 0) FROM transactions WHERE type = 0 AND categoryId = :cat AND day BETWEEN :from AND :to")
    suspend fun catSpent(cat: Long, from: Long, to: Long): Long

    @Query(
        "SELECT s.name AS name, SUM(t.amount) AS total FROM transactions t " +
            "LEFT JOIN income_sources s ON s.id = t.sourceId " +
            "WHERE t.type = 1 AND t.day BETWEEN :from AND :to GROUP BY t.sourceId ORDER BY total DESC"
    )
    suspend fun incomeBySource(from: Long, to: Long): List<NameTotal>

    // ---------- الديون ----------
    @Insert
    suspend fun insertDebt(d: Debt): Long

    @Update
    suspend fun updateDebt(d: Debt)

    @Delete
    suspend fun deleteDebt(d: Debt)

    @Query("DELETE FROM debt_payments WHERE debtId = :id")
    suspend fun deletePaymentsOf(id: Long)

    @Query(
        "SELECT d.*, COALESCE((SELECT SUM(p.amount) FROM debt_payments p WHERE p.debtId = d.id), 0) AS paid " +
            "FROM debts d ORDER BY d.id DESC"
    )
    suspend fun debtRows(): List<DebtRow>

    @Insert
    suspend fun insertPayment(p: DebtPayment): Long

    @Delete
    suspend fun deletePayment(p: DebtPayment)

    @Query("SELECT * FROM debt_payments WHERE debtId = :id ORDER BY day DESC, id DESC")
    suspend fun payments(id: Long): List<DebtPayment>

    // ---------- التذكيرات ----------
    @Insert
    suspend fun insertReminder(r: Reminder): Long

    @Update
    suspend fun updateReminder(r: Reminder)

    @Delete
    suspend fun deleteReminder(r: Reminder)

    @Query("SELECT * FROM reminders ORDER BY active DESC, dueDay")
    suspend fun reminders(): List<Reminder>

    @Query("SELECT * FROM reminders WHERE active = 1 ORDER BY dueDay")
    suspend fun activeReminders(): List<Reminder>

    // ---------- أهداف الادخار ----------
    @Insert
    suspend fun insertGoal(g: Goal): Long

    @Update
    suspend fun updateGoal(g: Goal)

    @Delete
    suspend fun deleteGoal(g: Goal)

    @Query("DELETE FROM goal_deposits WHERE goalId = :id")
    suspend fun deleteDepositsOf(id: Long)

    @Query(
        "SELECT g.*, COALESCE((SELECT SUM(d.amount) FROM goal_deposits d WHERE d.goalId = g.id), 0) AS saved " +
            "FROM goals g ORDER BY g.id"
    )
    suspend fun goalRows(): List<GoalRow>

    @Insert
    suspend fun insertDeposit(d: GoalDeposit): Long

    @Query("SELECT COALESCE(SUM(amount), 0) FROM goal_deposits WHERE day BETWEEN :from AND :to")
    suspend fun savedIn(from: Long, to: Long): Long
}
