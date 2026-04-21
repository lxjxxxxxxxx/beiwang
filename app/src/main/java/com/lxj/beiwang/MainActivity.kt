package com.lxj.beiwang

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lxj.beiwang.data.CategoryEntity
import com.lxj.beiwang.data.MemoWithCategory
import com.lxj.beiwang.ui.theme.BeiwangTheme
import com.lxj.beiwang.webdav.WebDavConfig
import com.lxj.beiwang.webdav.WebDavItem
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BeiwangTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val snackbarHostState = remember { SnackbarHostState() }

                LaunchedEffect(uiState.message) {
                    uiState.message?.let {
                        snackbarHostState.showSnackbar(it)
                        viewModel.clearMessage()
                    }
                }

                val importLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        viewModel.prepareImport(uri, queryDisplayName(uri))
                    }
                }
                val exportLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("application/octet-stream")
                ) { uri ->
                    if (uri != null) {
                        viewModel.exportDatabase(uri)
                    }
                }

                MainScreen(
                    uiState = uiState,
                    snackbarHostState = snackbarHostState,
                    onQuickInputChange = viewModel::updateQuickInput,
                    onQuickCategoryChange = viewModel::updateQuickCategory,
                    onQuickAdd = viewModel::addQuickMemo,
                    onSearchChange = viewModel::updateSearchQuery,
                    onCategorySelected = viewModel::selectCategory,
                    onOpenEditor = viewModel::openCreateMemo,
                    onOpenMemo = viewModel::openMemo,
                    onCloseViewer = viewModel::closeViewer,
                    onEditMemo = viewModel::editMemo,
                    onDeleteMemo = viewModel::promptDeleteMemo,
                    onDeleteEditingMemo = viewModel::promptDeleteEditingMemo,
                    onEditorChange = viewModel::updateEditor,
                    onEditorDismiss = viewModel::closeEditor,
                    onEditorSave = viewModel::saveEditor,
                    onConfirmDeleteMemo = viewModel::confirmDeleteMemo,
                    onDismissDeleteMemo = viewModel::dismissDeleteMemoConfirm,
                    onShowCategoryManager = { viewModel.showCategoryManager(true) },
                    onHideCategoryManager = { viewModel.showCategoryManager(false) },
                    onCreateCategory = viewModel::createCategory,
                    onRenameCategory = viewModel::renameCategory,
                    onDeleteCategory = viewModel::deleteCategory,
                    onImportClick = { importLauncher.launch(arrayOf("*/*")) },
                    onExportClick = {
                        exportLauncher.launch("beiwang_${System.currentTimeMillis()}.db")
                    },
                    onShowWebDav = { viewModel.showWebDav(true) },
                    onHideWebDav = { viewModel.showWebDav(false) },
                    onWebDavConfigChange = viewModel::updateWebDavConfig,
                    onRefreshWebDav = viewModel::refreshWebDavDirectory,
                    onOpenWebDavDirectory = viewModel::openWebDavDirectory,
                    onBackupWebDav = viewModel::backupToWebDav,
                    onWebDavFileNameChange = viewModel::updateWebDavFileName,
                    onClearWebDavMessage = viewModel::clearWebDavMessage,
                    onImportConfirm = viewModel::confirmImport,
                    onImportDismiss = viewModel::dismissImportConfirm,
                )
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String {
        DocumentFile.fromSingleUri(this, uri)?.name?.let { return it }
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIndex >= 0 && cursor.moveToFirst()) {
                return cursor.getString(nameIndex)
            }
        }
        return "导入数据库"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScreen(
    uiState: MainUiState,
    snackbarHostState: SnackbarHostState,
    onQuickInputChange: (String) -> Unit,
    onQuickCategoryChange: (Long) -> Unit,
    onQuickAdd: () -> Unit,
    onSearchChange: (String) -> Unit,
    onCategorySelected: (Long?) -> Unit,
    onOpenEditor: () -> Unit,
    onOpenMemo: (MemoWithCategory) -> Unit,
    onCloseViewer: () -> Unit,
    onEditMemo: (MemoWithCategory) -> Unit,
    onDeleteMemo: (MemoWithCategory) -> Unit,
    onDeleteEditingMemo: (MemoEditorState) -> Unit,
    onEditorChange: (MemoEditorState) -> Unit,
    onEditorDismiss: () -> Unit,
    onEditorSave: () -> Unit,
    onConfirmDeleteMemo: () -> Unit,
    onDismissDeleteMemo: () -> Unit,
    onShowCategoryManager: () -> Unit,
    onHideCategoryManager: () -> Unit,
    onCreateCategory: (String) -> Unit,
    onRenameCategory: (CategoryEntity, String) -> Unit,
    onDeleteCategory: (CategoryEntity) -> Unit,
    onImportClick: () -> Unit,
    onExportClick: () -> Unit,
    onShowWebDav: () -> Unit,
    onHideWebDav: () -> Unit,
    onWebDavConfigChange: (WebDavConfig) -> Unit,
    onRefreshWebDav: (String) -> Unit,
    onOpenWebDavDirectory: (String) -> Unit,
    onBackupWebDav: () -> Unit,
    onWebDavFileNameChange: (String) -> Unit,
    onClearWebDavMessage: () -> Unit,
    onImportConfirm: (String) -> Unit,
    onImportDismiss: () -> Unit,
) {
    var menuExpanded by rememberSaveable { mutableStateOf(false) }
    val selectedCategoryName = uiState.categories.firstOrNull { it.id == uiState.selectedCategoryId }?.name

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("备忘录") },
                actions = {
                    TextButton(onClick = onShowCategoryManager) {
                        Text("分类")
                    }
                    TextButton(onClick = { menuExpanded = true }) {
                        Text("更多")
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("导入数据库") },
                            onClick = {
                                menuExpanded = false
                                onImportClick()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("导出数据库") },
                            onClick = {
                                menuExpanded = false
                                onExportClick()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("WebDAV 备份") },
                            onClick = {
                                menuExpanded = false
                                onShowWebDav()
                            },
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onOpenEditor,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Text(
                    text = "+",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            QuickInputSection(
                quickInput = uiState.quickInput,
                quickCategoryId = uiState.quickCategoryId,
                categories = uiState.categories,
                onQuickInputChange = onQuickInputChange,
                onQuickCategoryChange = onQuickCategoryChange,
                onQuickAdd = onQuickAdd,
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("搜索标题或内容") },
                singleLine = true,
            )
            Spacer(modifier = Modifier.height(12.dp))
            CategoryFilterRow(
                categories = uiState.categories,
                selectedCategoryId = uiState.selectedCategoryId,
                onCategorySelected = onCategorySelected,
            )
            Spacer(modifier = Modifier.height(12.dp))
            if (uiState.isLoading) {
                Text(
                    text = "处理中...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
            MemoList(
                memos = uiState.memos,
                searchQuery = uiState.searchQuery,
                selectedCategoryName = selectedCategoryName,
                onOpenMemo = onOpenMemo,
            )
        }
    }

    uiState.viewer?.let { viewer ->
        MemoViewerDialog(
            memo = viewer.memo,
            onDismiss = onCloseViewer,
            onEdit = { onEditMemo(viewer.memo) },
            onDelete = { onDeleteMemo(viewer.memo) },
        )
    }

    uiState.editor?.let { editor ->
        MemoEditorDialog(
            editor = editor,
            categories = uiState.categories,
            onChange = onEditorChange,
            onDismiss = onEditorDismiss,
            onSave = onEditorSave,
            onDelete = { onDeleteEditingMemo(editor) },
        )
    }

    uiState.deleteMemoConfirm?.let { deleteState ->
        DeleteMemoConfirmDialog(
            displayTitle = deleteState.displayTitle,
            onDismiss = onDismissDeleteMemo,
            onConfirm = onConfirmDeleteMemo,
        )
    }

    if (uiState.showCategoryDialog) {
        CategoryManagerDialog(
            categories = uiState.categories,
            onDismiss = onHideCategoryManager,
            onCreateCategory = onCreateCategory,
            onRenameCategory = onRenameCategory,
            onDeleteCategory = onDeleteCategory,
        )
    }

    if (uiState.showWebDavDialog) {
        WebDavDialog(
            config = uiState.webDavConfig,
            currentDirectoryUrl = uiState.webDavDirectoryUrl,
            fileName = uiState.webDavFileName,
            items = uiState.webDavItems,
            isLoading = uiState.webDavLoading,
            message = uiState.webDavMessage,
            onDismiss = onHideWebDav,
            onConfigChange = onWebDavConfigChange,
            onRefresh = onRefreshWebDav,
            onOpenDirectory = onOpenWebDavDirectory,
            onBackup = onBackupWebDav,
            onFileNameChange = onWebDavFileNameChange,
            onClearMessage = onClearWebDavMessage,
        )
    }

    if (uiState.showImportConfirmDialog) {
        ImportConfirmDialog(
            displayName = uiState.pendingImportName.orEmpty(),
            onDismiss = onImportDismiss,
            onConfirm = onImportConfirm,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickInputSection(
    quickInput: String,
    quickCategoryId: Long?,
    categories: List<CategoryEntity>,
    onQuickInputChange: (String) -> Unit,
    onQuickCategoryChange: (Long) -> Unit,
    onQuickAdd: () -> Unit,
) {
    var categoryExpanded by rememberSaveable { mutableStateOf(false) }
    val selectedCategory = categories.firstOrNull { it.id == quickCategoryId }

    Text(
        text = "快速记录",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
    )
    Spacer(modifier = Modifier.height(8.dp))
    OutlinedTextField(
        value = quickInput,
        onValueChange = onQuickInputChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text("直接输入一条备忘") },
        minLines = 2,
    )
    Spacer(modifier = Modifier.height(8.dp))
    ExposedDropdownMenuBox(
        expanded = categoryExpanded,
        onExpandedChange = { categoryExpanded = !categoryExpanded },
    ) {
        OutlinedTextField(
            value = selectedCategory?.name ?: "",
            onValueChange = {},
            readOnly = true,
            label = { Text("快速添加到分类") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
            modifier = Modifier
                .menuAnchor()
                .fillMaxWidth(),
        )
        ExposedDropdownMenu(
            expanded = categoryExpanded,
            onDismissRequest = { categoryExpanded = false },
        ) {
            categories.forEach { category ->
                DropdownMenuItem(
                    text = { Text(category.name) },
                    onClick = {
                        categoryExpanded = false
                        onQuickCategoryChange(category.id)
                    },
                )
            }
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
    ) {
        Button(onClick = onQuickAdd, enabled = quickInput.isNotBlank() && quickCategoryId != null) {
            Text("添加")
        }
    }
}

@Composable
private fun CategoryFilterRow(
    categories: List<CategoryEntity>,
    selectedCategoryId: Long?,
    onCategorySelected: (Long?) -> Unit,
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            FilterChip(
                selected = selectedCategoryId == null,
                onClick = { onCategorySelected(null) },
                label = { Text("全部") },
            )
        }
        items(categories, key = { it.id }) { category ->
            FilterChip(
                selected = selectedCategoryId == category.id,
                onClick = { onCategorySelected(category.id) },
                label = { Text(category.name) },
            )
        }
    }
}

@Composable
private fun MemoList(
    memos: List<MemoWithCategory>,
    searchQuery: String,
    selectedCategoryName: String?,
    onOpenMemo: (MemoWithCategory) -> Unit,
) {
    if (memos.isEmpty()) {
        val emptyText = when {
            searchQuery.isNotBlank() -> "没有搜索到相关内容"
            selectedCategoryName != null -> "分类“$selectedCategoryName”下还没有备忘"
            else -> "还没有备忘，先记一条吧"
        }
        Text(
            text = emptyText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(memos, key = { it.memo.id }) { memo ->
            MemoCard(memo = memo, onClick = { onOpenMemo(memo) })
        }
    }
}

@Composable
private fun MemoCard(
    memo: MemoWithCategory,
    onClick: () -> Unit,
) {
    val displayTitle = memo.memo.title?.takeIf { it.isNotBlank() } ?: memo.memo.content.take(24).let {
        if (memo.memo.content.length > 24) "$it..." else it
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        ),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = memo.memo.content,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "分类：${memo.category.name}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = "创建时间：${formatTime(memo.memo.createdAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "更新时间：${formatTime(memo.memo.updatedAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MemoViewerDialog(
    memo: MemoWithCategory,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onDelete) {
                    Text("删除")
                }
                Button(onClick = onEdit) {
                    Text("编辑")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("关闭")
            }
        },
        title = {
            Text(memo.memo.title?.takeIf { it.isNotBlank() } ?: "无标题")
        },
        text = {
            Column {
                SelectionContainer {
                    Text(
                        text = memo.memo.content,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text("分类：${memo.category.name}", style = MaterialTheme.typography.labelMedium)
                Text("创建时间：${formatTime(memo.memo.createdAt)}", style = MaterialTheme.typography.labelSmall)
                Text("更新时间：${formatTime(memo.memo.updatedAt)}", style = MaterialTheme.typography.labelSmall)
            }
        },
    )
}

@Composable
private fun MemoEditorDialog(
    editor: MemoEditorState,
    categories: List<CategoryEntity>,
    onChange: (MemoEditorState) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (editor.id != null) {
                    TextButton(onClick = onDelete) {
                        Text("删除")
                    }
                }
                Button(onClick = onSave, enabled = editor.content.isNotBlank()) {
                    Text("保存")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
        title = {
            Text(if (editor.id == null) "新建备忘" else "编辑备忘")
        },
        text = {
            Column {
                OutlinedTextField(
                    value = editor.title,
                    onValueChange = { onChange(editor.copy(title = it)) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("标题（可选）") },
                    singleLine = true,
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = editor.content,
                    onValueChange = { onChange(editor.copy(content = it)) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("内容") },
                    minLines = 5,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text("分类", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(categories, key = { it.id }) { category ->
                        FilterChip(
                            selected = editor.categoryId == category.id,
                            onClick = { onChange(editor.copy(categoryId = category.id)) },
                            label = { Text(category.name) },
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun DeleteMemoConfirmDialog(
    displayTitle: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Button(onClick = onConfirm) {
                Text("确认删除")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
        title = {
            Text("删除备忘")
        },
        text = {
            Text("确认删除“$displayTitle”吗？删除后无法恢复。")
        },
    )
}

@Composable
private fun CategoryManagerDialog(
    categories: List<CategoryEntity>,
    onDismiss: () -> Unit,
    onCreateCategory: (String) -> Unit,
    onRenameCategory: (CategoryEntity, String) -> Unit,
    onDeleteCategory: (CategoryEntity) -> Unit,
) {
    var newCategoryName by rememberSaveable { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<CategoryEntity?>(null) }
    var renameValue by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("关闭")
            }
        },
        title = { Text("分类管理") },
        text = {
            Column {
                categories.forEach { category ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(category.name, fontWeight = FontWeight.SemiBold)
                            if (category.isDefault) {
                                Text(
                                    "默认分类不可删除",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        TextButton(
                            onClick = {
                                renameTarget = category
                                renameValue = category.name
                            },
                        ) {
                            Text("重命名")
                        }
                        if (!category.isDefault) {
                            TextButton(onClick = { onDeleteCategory(category) }) {
                                Text("删除")
                            }
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                }
                OutlinedTextField(
                    value = newCategoryName,
                    onValueChange = { newCategoryName = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("新增分类") },
                    singleLine = true,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        onCreateCategory(newCategoryName)
                        newCategoryName = ""
                    },
                    enabled = newCategoryName.isNotBlank(),
                ) {
                    Text("添加分类")
                }
            }
        },
    )

    renameTarget?.let { category ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameCategory(category, renameValue)
                        renameTarget = null
                    },
                    enabled = renameValue.isNotBlank(),
                ) {
                    Text("保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text("取消")
                }
            },
            title = { Text("重命名分类") },
            text = {
                OutlinedTextField(
                    value = renameValue,
                    onValueChange = { renameValue = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("分类名称") },
                    singleLine = true,
                )
            },
        )
    }
}

@Composable
private fun WebDavDialog(
    config: WebDavConfig,
    currentDirectoryUrl: String,
    fileName: String,
    items: List<WebDavItem>,
    isLoading: Boolean,
    message: String?,
    onDismiss: () -> Unit,
    onConfigChange: (WebDavConfig) -> Unit,
    onRefresh: (String) -> Unit,
    onOpenDirectory: (String) -> Unit,
    onBackup: () -> Unit,
    onFileNameChange: (String) -> Unit,
    onClearMessage: () -> Unit,
) {
    var baseUrl by rememberSaveable(config.baseUrl) { mutableStateOf(config.baseUrl) }
    var username by rememberSaveable(config.username) { mutableStateOf(config.username) }
    var password by rememberSaveable(config.password) { mutableStateOf(config.password) }

    AlertDialog(
        onDismissRequest = {
            onClearMessage()
            onDismiss()
        },
        confirmButton = {
            Button(
                onClick = {
                    val newConfig = WebDavConfig(baseUrl.trim(), username.trim(), password)
                    onConfigChange(newConfig)
                    onRefresh(newConfig.baseUrl)
                },
            ) {
                Text("连接")
            }
        },
        dismissButton = {
            TextButton(onClick = {
                onClearMessage()
                onDismiss()
            }) {
                Text("关闭")
            }
        },
        title = { Text("WebDAV 备份") },
        text = {
            Column {
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("根目录地址") },
                    singleLine = true,
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("用户名") },
                    singleLine = true,
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("密码") },
                    singleLine = true,
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = fileName,
                    onValueChange = onFileNameChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("上传文件名") },
                    singleLine = true,
                )
                if (isLoading) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "正在加载目录...",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (!message.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = message,
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "当前目录：${currentDirectoryUrl.ifBlank { "未连接" }}",
                    style = MaterialTheme.typography.labelMedium,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onRefresh(currentDirectoryUrl.ifBlank { baseUrl }) },
                        enabled = baseUrl.isNotBlank() && !isLoading,
                    ) {
                        Text("刷新")
                    }
                    Button(
                        onClick = onBackup,
                        enabled = currentDirectoryUrl.isNotBlank() && !isLoading,
                    ) {
                        Text("备份到此处")
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                if (currentDirectoryUrl.isNotBlank()) {
                    TextButton(
                        onClick = {
                            parentDirectory(currentDirectoryUrl)?.let(onOpenDirectory)
                        },
                        enabled = parentDirectory(currentDirectoryUrl) != null && !isLoading,
                    ) {
                        Text("上一级")
                    }
                }
                LazyColumn(
                    modifier = Modifier.height(220.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(items, key = { it.href }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = item.isDirectory && !isLoading) {
                                    if (item.isDirectory) {
                                        onOpenDirectory(item.href)
                                    }
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(if (item.isDirectory) "[目录]" else "[文件]")
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = item.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun ImportConfirmDialog(
    displayName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var confirmText by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Button(onClick = { onConfirm(confirmText) }) {
                Text("确认覆盖")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
        title = { Text("导入数据库") },
        text = {
            Column {
                Text("文件：$displayName")
                Spacer(modifier = Modifier.height(8.dp))
                Text("校验已通过。继续导入会覆盖当前数据库，请输入“确认覆盖”。")
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = confirmText,
                    onValueChange = { confirmText = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("输入确认内容") },
                    singleLine = true,
                )
            }
        },
    )
}

private fun parentDirectory(url: String): String? {
    val normalized = url.trimEnd('/')
    val index = normalized.lastIndexOf('/')
    if (index <= normalized.indexOf("://") + 2) {
        return null
    }
    return normalized.substring(0, index + 1)
}

private fun formatTime(timestamp: Long): String {
    return DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(timestamp))
}
