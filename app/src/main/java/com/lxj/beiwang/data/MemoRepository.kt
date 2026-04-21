package com.lxj.beiwang.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import java.io.File
import kotlinx.coroutines.flow.Flow

class MemoRepository(
    private val context: Context,
) {
    private val appContext = context.applicationContext

    fun observeCategories(): Flow<List<CategoryEntity>> {
        return AppDatabase.getInstance(appContext).memoDao().observeCategories()
    }

    fun observeMemos(searchQuery: String, categoryId: Long?): Flow<List<MemoWithCategory>> {
        return AppDatabase.getInstance(appContext).memoDao().observeMemos(searchQuery.trim(), categoryId)
    }

    suspend fun ensureDefaultCategory(): CategoryEntity {
        val dao = AppDatabase.getInstance(appContext).memoDao()
        return dao.getDefaultCategory() ?: run {
            val now = System.currentTimeMillis()
            dao.insertCategory(
                CategoryEntity(
                    name = DEFAULT_CATEGORY_NAME,
                    isDefault = true,
                    createdAt = now,
                    updatedAt = now,
                )
            )
            requireNotNull(dao.getDefaultCategory())
        }
    }

    suspend fun addQuickMemo(content: String, categoryId: Long?) {
        val trimmed = content.trim()
        require(trimmed.isNotEmpty()) { "内容不能为空" }
        val dao = AppDatabase.getInstance(appContext).memoDao()
        val targetCategory = categoryId ?: ensureDefaultCategory().id
        val now = System.currentTimeMillis()
        dao.insertMemo(
            MemoEntity(
                title = null,
                content = trimmed,
                categoryId = targetCategory,
                createdAt = now,
                updatedAt = now,
            )
        )
    }

    suspend fun saveMemo(
        id: Long?,
        title: String,
        content: String,
        categoryId: Long,
    ) {
        val normalizedTitle = title.trim().ifEmpty { null }
        val normalizedContent = content.trim()
        require(normalizedContent.isNotEmpty()) { "备忘内容不能为空" }
        val dao = AppDatabase.getInstance(appContext).memoDao()
        val now = System.currentTimeMillis()
        val existing = id?.let { dao.getMemoById(it) }
        if (existing == null) {
            dao.insertMemo(
                MemoEntity(
                    title = normalizedTitle,
                    content = normalizedContent,
                    categoryId = categoryId,
                    createdAt = now,
                    updatedAt = now,
                )
            )
        } else {
            dao.updateMemo(
                existing.copy(
                    title = normalizedTitle,
                    content = normalizedContent,
                    categoryId = categoryId,
                    updatedAt = now,
                )
            )
        }
    }

    suspend fun deleteMemo(memoId: Long) {
        val dao = AppDatabase.getInstance(appContext).memoDao()
        val existing = dao.getMemoById(memoId) ?: error("备忘不存在或已被删除")
        dao.deleteMemo(existing)
    }

    suspend fun createCategory(name: String) {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "分类名称不能为空" }
        val dao = AppDatabase.getInstance(appContext).memoDao()
        val now = System.currentTimeMillis()
        dao.insertCategory(
            CategoryEntity(
                name = trimmed,
                createdAt = now,
                updatedAt = now,
            )
        )
    }

    suspend fun renameCategory(category: CategoryEntity, name: String) {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "分类名称不能为空" }
        val dao = AppDatabase.getInstance(appContext).memoDao()
        dao.updateCategory(category.copy(name = trimmed, updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteCategory(category: CategoryEntity) {
        require(!category.isDefault) { "默认分类不能删除" }
        val db = AppDatabase.getInstance(appContext)
        val dao = db.memoDao()
        val defaultCategory = ensureDefaultCategory()
        db.withTransaction {
            dao.moveMemosToCategory(category.id, defaultCategory.id)
            dao.deleteCategory(category)
        }
    }

    suspend fun exportDatabase(targetUri: Uri) {
        val sourceFile = appContext.getDatabasePath(AppDatabase.DATABASE_NAME)
        require(sourceFile.exists()) { "数据库文件不存在" }
        appContext.contentResolver.openOutputStream(targetUri)?.use { output ->
            sourceFile.inputStream().use { input ->
                input.copyTo(output)
            }
        } ?: error("无法写入目标文件")
    }

    suspend fun copyImportFileToCache(sourceUri: Uri): File {
        val cacheFile = File(appContext.cacheDir, "import_${System.currentTimeMillis()}.db")
        appContext.contentResolver.openInputStream(sourceUri)?.use { input ->
            cacheFile.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: error("无法读取导入文件")
        return cacheFile
    }

    suspend fun validateImportFile(file: File): Result<Unit> {
        return DatabaseImportValidator.validate(file)
    }

    suspend fun importDatabase(validatedFile: File) {
        validateImportFile(validatedFile).getOrThrow()
        AppDatabase.resetInstance()
        val targetFile = appContext.getDatabasePath(AppDatabase.DATABASE_NAME)
        targetFile.parentFile?.mkdirs()
        validatedFile.copyTo(targetFile, overwrite = true)
        ensureDefaultCategory()
    }

    fun getDatabaseFile(): File {
        return appContext.getDatabasePath(AppDatabase.DATABASE_NAME)
    }

    companion object {
        const val DEFAULT_CATEGORY_NAME = "默认分类"
    }
}
