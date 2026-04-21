package com.lxj.beiwang.data

import android.database.sqlite.SQLiteDatabase
import java.io.File

object DatabaseImportValidator {
    private data class TableSchema(
        val columns: Map<String, String>,
    )

    private val requiredSchemas = mapOf(
        "categories" to TableSchema(
            columns = mapOf(
                "id" to "INTEGER",
                "name" to "TEXT",
                "isDefault" to "INTEGER",
                "createdAt" to "INTEGER",
                "updatedAt" to "INTEGER",
            )
        ),
        "memos" to TableSchema(
            columns = mapOf(
                "id" to "INTEGER",
                "title" to "TEXT",
                "content" to "TEXT",
                "categoryId" to "INTEGER",
                "createdAt" to "INTEGER",
                "updatedAt" to "INTEGER",
            )
        ),
    )

    fun validate(file: File): Result<Unit> {
        if (!file.exists() || file.length() == 0L) {
            return Result.failure(IllegalArgumentException("文件为空或不存在"))
        }

        return runCatching {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery("PRAGMA integrity_check(1)", null).use { cursor ->
                    check(cursor.moveToFirst() && cursor.getString(0).equals("ok", ignoreCase = true)) {
                        "SQLite 完整性校验失败"
                    }
                }

                requiredSchemas.forEach { (tableName, schema) ->
                    val actualColumns = mutableMapOf<String, String>()
                    db.rawQuery("PRAGMA table_info($tableName)", null).use { cursor ->
                        check(cursor.count > 0) { "缺少数据表：$tableName" }
                        val nameIndex = cursor.getColumnIndexOrThrow("name")
                        val typeIndex = cursor.getColumnIndexOrThrow("type")
                        while (cursor.moveToNext()) {
                            actualColumns[cursor.getString(nameIndex)] =
                                cursor.getString(typeIndex).uppercase()
                        }
                    }

                    schema.columns.forEach { (columnName, columnType) ->
                        val actualType = actualColumns[columnName]
                        check(actualType == columnType) {
                            "表 $tableName 的字段 $columnName 与当前应用不匹配"
                        }
                    }
                }
            }
        }
    }
}
