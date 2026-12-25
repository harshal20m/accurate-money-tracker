package com.androidwalesir.accuratemoneytracker.data.db.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.androidwalesir.accuratemoneytracker.data.db.entity.HabitCheckinEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.HabitEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.LendBorrowEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.LendStatus
import com.androidwalesir.accuratemoneytracker.data.db.entity.PersonEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.ProjectEntity
import kotlinx.coroutines.flow.Flow

/** A project with its totals in the base currency (loan payments excluded, unconverted rows counted). */
data class ProjectSummary(
    @Embedded val project: ProjectEntity,
    val spentMinor: Long,
    val unconverted: Int,
    val txCount: Int,
)

@Dao
interface ProjectDao {
    @Query(
        """
        SELECT p.*,
          COALESCE(SUM(CASE WHEN t.type = 'EXPENSE' THEN t.baseAmountMinor END), 0) AS spentMinor,
          COALESCE(SUM(CASE WHEN t.type = 'EXPENSE' AND t.baseAmountMinor IS NULL THEN 1 ELSE 0 END), 0) AS unconverted,
          COUNT(t.id) AS txCount
        FROM projects p
        LEFT JOIN transactions t ON t.projectId = p.id AND t.isDeleted = 0 AND t.lendBorrowId IS NULL
        GROUP BY p.id
        ORDER BY CASE p.status WHEN 'ACTIVE' THEN 0 WHEN 'COMPLETED' THEN 1 ELSE 2 END, p.startDate DESC, p.id DESC
        """
    )
    fun observeSummaries(): Flow<List<ProjectSummary>>

    @Query("SELECT * FROM projects ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<ProjectEntity>>

    @Query("SELECT COUNT(*) FROM projects")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM projects WHERE id = :id")
    fun observe(id: Long): Flow<ProjectEntity?>

    @Query("SELECT * FROM projects WHERE id = :id")
    suspend fun get(id: Long): ProjectEntity?

    /** The newest active project whose dates contain [day]: the add sheet pre-selects it. */
    @Query(
        "SELECT * FROM projects WHERE status = 'ACTIVE' AND startDate <= :day AND (endDate IS NULL OR endDate >= :day) " +
            "ORDER BY startDate DESC, id DESC LIMIT 1"
    )
    suspend fun activeOn(day: Int): ProjectEntity?

    @Insert
    suspend fun insert(p: ProjectEntity): Long

    @Update
    suspend fun update(p: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun delete(id: Long)
}

/** A loan with its person and how much has been paid back so far (from linked transactions). */
data class LoanRow(
    @Embedded val loan: LendBorrowEntity,
    val personName: String,
    /** Sum of linked payments in the settling direction (repayments to you for LENT, by you for BORROWED). */
    val settledMinor: Long,
)

@Dao
interface LendDao {
    @Query(
        """
        SELECT lb.*, pe.name AS personName,
          COALESCE((SELECT SUM(t.amountMinor) FROM transactions t
                    WHERE t.lendBorrowId = lb.id AND t.isDeleted = 0
                      AND t.type = CASE lb.direction WHEN 'LENT' THEN 'INCOME' ELSE 'EXPENSE' END), 0) AS settledMinor
        FROM lend_borrow lb JOIN people pe ON pe.id = lb.personId
        WHERE (lb.splitTxId IS NULL
            OR EXISTS (SELECT 1 FROM transactions s WHERE s.id = lb.splitTxId AND s.isDeleted = 0)
            OR EXISTS (SELECT 1 FROM transactions r WHERE r.lendBorrowId = lb.id AND r.isDeleted = 0))
        ORDER BY settledMinor >= lb.amountMinor, COALESCE(lb.dueDate, 99999999), lb.localDate DESC, lb.id DESC
        """
    )
    fun observeLoans(): Flow<List<LoanRow>>

    @Query(
        """
        SELECT lb.*, pe.name AS personName,
          COALESCE((SELECT SUM(t.amountMinor) FROM transactions t
                    WHERE t.lendBorrowId = lb.id AND t.isDeleted = 0
                      AND t.type = CASE lb.direction WHEN 'LENT' THEN 'INCOME' ELSE 'EXPENSE' END), 0) AS settledMinor
        FROM lend_borrow lb JOIN people pe ON pe.id = lb.personId WHERE lb.id = :id
          AND (lb.splitTxId IS NULL
            OR EXISTS (SELECT 1 FROM transactions s WHERE s.id = lb.splitTxId AND s.isDeleted = 0)
            OR EXISTS (SELECT 1 FROM transactions r WHERE r.lendBorrowId = lb.id AND r.isDeleted = 0))
        """
    )
    suspend fun loanRow(id: Long): LoanRow?

    @Query("SELECT * FROM people ORDER BY name COLLATE NOCASE")
    fun observePeople(): Flow<List<PersonEntity>>

    @Query("SELECT * FROM people WHERE id = :id")
    suspend fun person(id: Long): PersonEntity?

    @Query("SELECT * FROM people WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun personByName(name: String): PersonEntity?

    @Insert
    suspend fun insertPerson(p: PersonEntity): Long

    @Update
    suspend fun updatePerson(p: PersonEntity)

    @Query("DELETE FROM people WHERE id = :id")
    suspend fun deletePerson(id: Long)

    @Query("SELECT * FROM lend_borrow WHERE id = :id")
    suspend fun loan(id: Long): LendBorrowEntity?

    @Insert
    suspend fun insertLoan(l: LendBorrowEntity): Long

    @Update
    suspend fun updateLoan(l: LendBorrowEntity)

    @Query("UPDATE lend_borrow SET status = :status WHERE id = :id")
    suspend fun setStatus(id: Long, status: LendStatus)

    @Query("UPDATE lend_borrow SET isRemoved = :removed WHERE id IN (:ids)")
    suspend fun setRemoved(ids: List<Long>, removed: Boolean)

    @Query("DELETE FROM lend_borrow WHERE id = :id")
    suspend fun deleteLoan(id: Long)

    @Query("SELECT COUNT(*) FROM lend_borrow WHERE personId = :personId")
    suspend fun loanCount(personId: Long): Int

    /** Loans not fully paid back that are due on or before [day] (for reminders). */
    @Query(
        """
        SELECT lb.*, pe.name AS personName, COALESCE((SELECT SUM(t.amountMinor) FROM transactions t
                    WHERE t.lendBorrowId = lb.id AND t.isDeleted = 0
                      AND t.type = CASE lb.direction WHEN 'LENT' THEN 'INCOME' ELSE 'EXPENSE' END), 0) AS settledMinor
        FROM lend_borrow lb JOIN people pe ON pe.id = lb.personId
        WHERE lb.dueDate IS NOT NULL AND lb.dueDate <= :day AND settledMinor < lb.amountMinor
          AND (lb.splitTxId IS NULL
            OR EXISTS (SELECT 1 FROM transactions s WHERE s.id = lb.splitTxId AND s.isDeleted = 0)
            OR EXISTS (SELECT 1 FROM transactions r WHERE r.lendBorrowId = lb.id AND r.isDeleted = 0))
        """
    )
    suspend fun due(day: Int): List<LoanRow>

    /** The entry that recorded the loan itself: the money that left (LENT) or came in (BORROWED). */
    @Query(
        """
        SELECT t.id FROM transactions t JOIN lend_borrow lb ON lb.id = t.lendBorrowId
        WHERE lb.id = :loanId AND t.isDeleted = 0 AND t.type = CASE lb.direction WHEN 'LENT' THEN 'EXPENSE' ELSE 'INCOME' END
        ORDER BY t.id LIMIT 1
        """
    )
    suspend fun openingEntry(loanId: Long): Long?

    /** The people a split entry is shared with. */
    @Query("SELECT pe.name FROM lend_borrow lb JOIN people pe ON pe.id = lb.personId WHERE lb.splitTxId = :txId ORDER BY lb.id")
    suspend fun splitWith(txId: Long): List<String>

    /**
     * Deletes or brings back what a split entry recorded for the others, together with the entry. A share that was
     * already (partly) paid back stays: that money really moved.
     */
    @Query(
        """
        UPDATE transactions SET isDeleted = :deleted, updatedAt = :now
        WHERE lendBorrowId IN (
            SELECT lb.id FROM lend_borrow lb WHERE lb.splitTxId = :txId AND NOT EXISTS (
                SELECT 1 FROM transactions p WHERE p.lendBorrowId = lb.id AND p.isDeleted = 0
                  AND p.type = CASE lb.direction WHEN 'LENT' THEN 'INCOME' ELSE 'EXPENSE' END))
          AND type = (SELECT CASE lb.direction WHEN 'LENT' THEN 'EXPENSE' ELSE 'INCOME' END FROM lend_borrow lb WHERE lb.id = transactions.lendBorrowId)
        """
    )
    suspend fun setSplitDeleted(txId: Long, deleted: Boolean, now: Long)

    @Query("SELECT id FROM lend_borrow")
    suspend fun allIds(): List<Long>

    /** Soft-deletes the payments linked to a loan (when the loan itself is deleted). */
    @Query("UPDATE transactions SET isDeleted = 1, updatedAt = :now WHERE lendBorrowId = :loanId")
    suspend fun deletePayments(loanId: Long, now: Long)
}

@Dao
interface HabitDao {
    @Query("SELECT * FROM habits WHERE isArchived = 0 ORDER BY createdAt, id")
    fun observeActive(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habits WHERE isArchived = 0")
    suspend fun active(): List<HabitEntity>

    @Query("SELECT * FROM habits WHERE id = :id")
    suspend fun get(id: Long): HabitEntity?

    @Upsert
    suspend fun upsert(h: HabitEntity): Long

    @Query("DELETE FROM habits WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM habit_checkins WHERE localDate >= :fromDay")
    fun observeCheckins(fromDay: Int): Flow<List<HabitCheckinEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putCheckin(c: HabitCheckinEntity)

    @Query("DELETE FROM habit_checkins WHERE habitId = :habitId AND localDate = :day")
    suspend fun clearCheckin(habitId: Long, day: Int)
}
