package com.lxj.beiwang

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lxj.beiwang.data.CategoryEntity
import com.lxj.beiwang.data.MemoRepository
import com.lxj.beiwang.data.MemoWithCategory
import com.lxj.beiwang.webdav.WebDavClient
import com.lxj.beiwang.webdav.WebDavConfig
import com.lxj.beiwang.webdav.WebDavItem
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val KEY_WEBDAV_FILE_NAME = "webdav_file_name"
private const val DEFAULT_WEBDAV_FILE_NAME = "beiwang_backup.db"

data class MemoEditorState(
    val id: Long? = null,
    val title: String = "",
    val content: String = "",
    val categoryId: Long? = null,
)

data class MemoViewerState(
    val memo: MemoWithCategory,
)

data class DeleteMemoConfirmState(
    val memoId: Long,
    val displayTitle: String,
)

data class MainUiState(
    val quickInput: String = "",
    val quickCategoryId: Long? = null,
    val searchQuery: String = "",
    val selectedCategoryId: Long? = null,
    val categories: List<CategoryEntity> = emptyList(),
    val memos: List<MemoWithCategory> = emptyList(),
    val isLoading: Boolean = false,
    val webDavLoading: Boolean = false,
    val message: String? = null,
    val webDavMessage: String? = null,
    val viewer: MemoViewerState? = null,
    val editor: MemoEditorState? = null,
    val deleteMemoConfirm: DeleteMemoConfirmState? = null,
    val showCategoryDialog: Boolean = false,
    val webDavConfig: WebDavConfig = WebDavConfig(),
    val webDavDirectoryUrl: String = "",
    val webDavFileName: String = DEFAULT_WEBDAV_FILE_NAME,
    val webDavItems: List<WebDavItem> = emptyList(),
    val showWebDavDialog: Boolean = false,
    val pendingImportFile: File? = null,
    val pendingImportName: String? = null,
    val showImportConfirmDialog: Boolean = false,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = MemoRepository(application)
    private val webDavClient = WebDavClient()
    private val prefs = application.getSharedPreferences("beiwang_prefs", 0)

    private val quickInput = MutableStateFlow("")
    private val quickCategoryId = MutableStateFlow<Long?>(null)
    private val searchQuery = MutableStateFlow("")
    private val selectedCategoryId = MutableStateFlow<Long?>(null)
    private val reloadToken = MutableStateFlow(0)
    private val loading = MutableStateFlow(false)
    private val webDavLoading = MutableStateFlow(false)
    private val message = MutableStateFlow<String?>(null)
    private val webDavMessage = MutableStateFlow<String?>(null)
    private val viewer = MutableStateFlow<MemoViewerState?>(null)
    private val editor = MutableStateFlow<MemoEditorState?>(null)
    private val deleteMemoConfirm = MutableStateFlow<DeleteMemoConfirmState?>(null)
    private val showCategoryDialog = MutableStateFlow(false)
    private val showWebDavDialog = MutableStateFlow(false)
    private val webDavItems = MutableStateFlow<List<WebDavItem>>(emptyList())
    private val webDavDirectoryUrl = MutableStateFlow(loadWebDavConfig().baseUrl)
    private val webDavConfig = MutableStateFlow(loadWebDavConfig())
    private val webDavFileName = MutableStateFlow(loadWebDavFileName())
    private val pendingImportFile = MutableStateFlow<File?>(null)
    private val pendingImportName = MutableStateFlow<String?>(null)
    private val showImportConfirmDialog = MutableStateFlow(false)

    private val categoriesFlow = reloadToken.flatMapLatest {
        repository.observeCategories()
    }

    private val memosFlow = combine(searchQuery, selectedCategoryId, reloadToken) { query, categoryId, _ ->
        query to categoryId
    }.flatMapLatest { (query, categoryId) ->
        repository.observeMemos(query, categoryId)
    }

    val uiState: StateFlow<MainUiState> = combine(
        quickInput,
        quickCategoryId,
        searchQuery,
        selectedCategoryId,
        categoriesFlow,
        memosFlow,
        loading,
        webDavLoading,
        message,
        webDavMessage,
        viewer,
        editor,
        deleteMemoConfirm,
        showCategoryDialog,
        webDavConfig,
        webDavDirectoryUrl,
        webDavFileName,
        webDavItems,
        showWebDavDialog,
        pendingImportFile,
        pendingImportName,
        showImportConfirmDialog,
    ) { values ->
        MainUiState(
            quickInput = values[0] as String,
            quickCategoryId = values[1] as Long?,
            searchQuery = values[2] as String,
            selectedCategoryId = values[3] as Long?,
            categories = values[4] as List<CategoryEntity>,
            memos = values[5] as List<MemoWithCategory>,
            isLoading = values[6] as Boolean,
            webDavLoading = values[7] as Boolean,
            message = values[8] as String?,
            webDavMessage = values[9] as String?,
            viewer = values[10] as MemoViewerState?,
            editor = values[11] as MemoEditorState?,
            deleteMemoConfirm = values[12] as DeleteMemoConfirmState?,
            showCategoryDialog = values[13] as Boolean,
            webDavConfig = values[14] as WebDavConfig,
            webDavDirectoryUrl = values[15] as String,
            webDavFileName = values[16] as String,
            webDavItems = values[17] as List<WebDavItem>,
            showWebDavDialog = values[18] as Boolean,
            pendingImportFile = values[19] as File?,
            pendingImportName = values[20] as String?,
            showImportConfirmDialog = values[21] as Boolean,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MainUiState())

    init {
        viewModelScope.launch {
            val defaultCategory = repository.ensureDefaultCategory()
            quickCategoryId.value = defaultCategory.id
            reloadData()
        }
    }

    fun updateQuickInput(value: String) {
        quickInput.value = value
    }

    fun updateQuickCategory(categoryId: Long) {
        quickCategoryId.value = categoryId
    }

    fun updateSearchQuery(value: String) {
        searchQuery.value = value
    }

    fun selectCategory(categoryId: Long?) {
        selectedCategoryId.value = categoryId
    }

    fun clearMessage() {
        message.value = null
    }

    fun clearWebDavMessage() {
        webDavMessage.value = null
    }

    fun updateWebDavFileName(value: String) {
        webDavFileName.value = value
        prefs.edit().putString(KEY_WEBDAV_FILE_NAME, value).apply()
    }

    fun addQuickMemo() {
        execute("已添加备忘") {
            val targetCategoryId = quickCategoryId.value ?: repository.ensureDefaultCategory().id
            repository.addQuickMemo(quickInput.value, targetCategoryId)
            quickInput.value = ""
        }
    }

    fun openCreateMemo() {
        val categories = uiState.value.categories
        val fallbackCategoryId = selectedCategoryId.value
            ?: quickCategoryId.value
            ?: categories.firstOrNull { it.isDefault }?.id
            ?: categories.firstOrNull()?.id
        editor.value = MemoEditorState(categoryId = fallbackCategoryId)
    }

    fun openMemo(memo: MemoWithCategory) {
        viewer.value = MemoViewerState(memo)
    }

    fun closeViewer() {
        viewer.value = null
    }

    fun editMemo(memo: MemoWithCategory) {
        viewer.value = null
        editor.value = MemoEditorState(
            id = memo.memo.id,
            title = memo.memo.title.orEmpty(),
            content = memo.memo.content,
            categoryId = memo.memo.categoryId,
        )
    }

    fun updateEditor(editorState: MemoEditorState) {
        editor.value = editorState
    }

    fun closeEditor() {
        editor.value = null
    }

    fun promptDeleteMemo(memo: MemoWithCategory) {
        deleteMemoConfirm.value = DeleteMemoConfirmState(
            memoId = memo.memo.id,
            displayTitle = memo.memo.title?.takeIf { it.isNotBlank() }
                ?: memo.memo.content.take(24).let {
                    if (memo.memo.content.length > 24) "$it..." else it
                },
        )
    }

    fun promptDeleteEditingMemo(editorState: MemoEditorState) {
        val memoId = editorState.id ?: return
        val displayTitle = editorState.title.takeIf { it.isNotBlank() }
            ?: editorState.content.take(24).let {
                if (editorState.content.length > 24) "$it..." else it
            }
        deleteMemoConfirm.value = DeleteMemoConfirmState(
            memoId = memoId,
            displayTitle = displayTitle,
        )
    }

    fun dismissDeleteMemoConfirm() {
        deleteMemoConfirm.value = null
    }

    fun confirmDeleteMemo() {
        val pendingDelete = deleteMemoConfirm.value ?: return
        execute("备忘已删除") {
            repository.deleteMemo(pendingDelete.memoId)
            if (viewer.value?.memo?.memo?.id == pendingDelete.memoId) {
                viewer.value = null
            }
            if (editor.value?.id == pendingDelete.memoId) {
                editor.value = null
            }
            deleteMemoConfirm.value = null
        }
    }

    fun saveEditor() {
        val current = editor.value ?: return
        execute("已保存备忘") {
            val categoryId = current.categoryId ?: repository.ensureDefaultCategory().id
            repository.saveMemo(
                id = current.id,
                title = current.title,
                content = current.content,
                categoryId = categoryId,
            )
            editor.value = null
        }
    }

    fun showCategoryManager(show: Boolean) {
        showCategoryDialog.value = show
    }

    fun createCategory(name: String) {
        execute("分类已创建") {
            repository.createCategory(name)
        }
    }

    fun renameCategory(category: CategoryEntity, name: String) {
        execute("分类已更新") {
            repository.renameCategory(category, name)
        }
    }

    fun deleteCategory(category: CategoryEntity) {
        execute("分类已删除，原备忘已移到默认分类") {
            repository.deleteCategory(category)
            val defaultCategoryId = repository.ensureDefaultCategory().id
            if (selectedCategoryId.value == category.id) {
                selectedCategoryId.value = null
            }
            if (quickCategoryId.value == category.id) {
                quickCategoryId.value = defaultCategoryId
            }
        }
    }

    fun exportDatabase(targetUri: Uri) {
        execute("数据库已导出") {
            repository.exportDatabase(targetUri)
        }
    }

    fun prepareImport(uri: Uri, displayName: String) {
        execute {
            val cacheFile = repository.copyImportFileToCache(uri)
            repository.validateImportFile(cacheFile).getOrThrow()
            pendingImportFile.value = cacheFile
            pendingImportName.value = displayName
            showImportConfirmDialog.value = true
            message.value = "校验通过，请输入“确认覆盖”继续导入"
        }
    }

    fun dismissImportConfirm() {
        pendingImportFile.value?.delete()
        pendingImportFile.value = null
        pendingImportName.value = null
        showImportConfirmDialog.value = false
    }

    fun confirmImport(confirmText: String) {
        if (confirmText != "确认覆盖") {
            message.value = "请输入完整的“确认覆盖”"
            return
        }
        val file = pendingImportFile.value ?: return
        execute("数据库已导入") {
            repository.importDatabase(file)
            val defaultCategory = repository.ensureDefaultCategory()
            quickCategoryId.value = defaultCategory.id
            dismissImportConfirm()
            reloadData()
        }
    }

    fun showWebDav(show: Boolean) {
        showWebDavDialog.value = show
        if (!show) {
            webDavMessage.value = null
            webDavLoading.value = false
            return
        }
        if (webDavConfig.value.baseUrl.isNotBlank()) {
            refreshWebDavDirectory(webDavDirectoryUrl.value.ifBlank { webDavConfig.value.baseUrl })
        }
    }

    fun updateWebDavConfig(config: WebDavConfig) {
        webDavConfig.value = config
        if (webDavDirectoryUrl.value.isBlank()) {
            webDavDirectoryUrl.value = config.baseUrl
        }
        prefs.edit()
            .putString("webdav_base_url", config.baseUrl)
            .putString("webdav_username", config.username)
            .putString("webdav_password", config.password)
            .apply()
    }

    fun refreshWebDavDirectory(directoryUrl: String) {
        val config = webDavConfig.value
        if (config.baseUrl.isBlank() || config.username.isBlank()) {
            webDavMessage.value = "请先填写 WebDAV 地址和用户名"
            return
        }
        executeWebDav("目录读取成功") {
            val items = webDavClient.listDirectory(config, directoryUrl.ifBlank { config.baseUrl })
            webDavDirectoryUrl.value = if (directoryUrl.isBlank()) config.baseUrl else directoryUrl
            webDavItems.value = items
        }
    }

    fun openWebDavDirectory(directoryUrl: String) {
        refreshWebDavDirectory(directoryUrl)
    }

    fun backupToWebDav() {
        val config = webDavConfig.value
        val directoryUrl = webDavDirectoryUrl.value.ifBlank { config.baseUrl }
        if (directoryUrl.isBlank()) {
            webDavMessage.value = "请先选择目标目录"
            return
        }

        val fileName = webDavFileName.value.trim().let { if (it.endsWith(".db")) it else "$it.db" }
        if (fileName == ".db" || fileName.isBlank()) {
            webDavMessage.value = "请填写有效的上传文件名"
            return
        }

        updateWebDavFileName(fileName)
        executeWebDav("WebDAV 备份完成") {
            webDavClient.uploadFile(config, directoryUrl, repository.getDatabaseFile(), fileName)
        }
    }

    private fun reloadData() {
        reloadToken.value += 1
    }

    private fun execute(successMessage: String? = null, action: suspend () -> Unit) {
        viewModelScope.launch {
            loading.value = true
            runCatching {
                withContext(Dispatchers.IO) { action() }
            }.onSuccess {
                successMessage?.let { message.value = it }
            }.onFailure { throwable ->
                message.value = throwable.message ?: "操作失败"
            }
            loading.value = false
        }
    }

    private fun executeWebDav(successMessage: String? = null, action: suspend () -> Unit) {
        viewModelScope.launch {
            webDavLoading.value = true
            webDavMessage.value = null
            runCatching {
                withContext(Dispatchers.IO) { action() }
            }.onSuccess {
                successMessage?.let { webDavMessage.value = it }
            }.onFailure { throwable ->
                webDavMessage.value = throwable.message ?: "操作失败"
            }
            webDavLoading.value = false
        }
    }

    private fun loadWebDavConfig(): WebDavConfig {
        return WebDavConfig(
            baseUrl = prefs.getString("webdav_base_url", "").orEmpty(),
            username = prefs.getString("webdav_username", "").orEmpty(),
            password = prefs.getString("webdav_password", "").orEmpty(),
        )
    }

    private fun loadWebDavFileName(): String {
        return prefs.getString(KEY_WEBDAV_FILE_NAME, DEFAULT_WEBDAV_FILE_NAME).orEmpty()
            .ifBlank { DEFAULT_WEBDAV_FILE_NAME }
    }
}
