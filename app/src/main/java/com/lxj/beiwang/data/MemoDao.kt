package com.lxj.beiwang.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MemoDao {
    @Query(
        """
        SELECT * FROM categories
        ORDER BY CASE WHEN isDefault THEN 0 ELSE 1 END, name COLLATE NOCASE
        """
    )
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Transaction
    @Query(
        """
        SELECT * FROM memos
        WHERE (:categoryId IS NULL OR categoryId = :categoryId)
          AND (
            :searchQuery = '' OR
            IFNULL(title, '') LIKE '%' || :searchQuery || '%' OR
            content LIKE '%' || :searchQuery || '%'
          )
        ORDER BY updatedAt DESC, id DESC
        """
    )
    fun observeMemos(searchQuery: String, categoryId: Long?): Flow<List<MemoWithCategory>>

    @Query("SELECT * FROM categories WHERE isDefault = 1 LIMIT 1")
    suspend fun getDefaultCategory(): CategoryEntity?

    @Query("SELECT * FROM memos WHERE id = :memoId LIMIT 1")
    suspend fun getMemoById(memoId: Long): MemoEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategory(category: CategoryEntity): Long

    @Update
    suspend fun updateCategory(category: CategoryEntity)

    @Delete
    suspend fun deleteCategory(category: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMemo(memo: MemoEntity): Long

    @Update
    suspend fun updateMemo(memo: MemoEntity)

    @Delete
    suspend fun deleteMemo(memo: MemoEntity)

    @Query("UPDATE memos SET categoryId = :targetCategoryId WHERE categoryId = :fromCategoryId")
    suspend fun moveMemosToCategory(fromCategoryId: Long, targetCategoryId: Long)
}
