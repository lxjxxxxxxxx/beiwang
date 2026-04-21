package com.lxj.beiwang.data

import androidx.room.Embedded
import androidx.room.Relation

data class MemoWithCategory(
    @Embedded val memo: MemoEntity,
    @Relation(parentColumn = "categoryId", entityColumn = "id")
    val category: CategoryEntity,
)
