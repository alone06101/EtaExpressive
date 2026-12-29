package io.github.mangi.eta.data.repository

import android.content.Context
import io.github.mangi.eta.data.datastore.SettingsDataStore
import io.github.mangi.eta.data.db.EtaDatabase
import io.github.mangi.eta.data.db.ProviderSecretCipher
import io.github.mangi.eta.data.db.ProviderWithModelsSeed
import io.github.mangi.eta.data.db.toDomain
import io.github.mangi.eta.data.db.toEntity
import io.github.mangi.eta.data.db.toModelEntities
import io.github.mangi.eta.data.model.AnthropicProviderSetting
import io.github.mangi.eta.data.model.CustomProviderSetting
import io.github.mangi.eta.data.model.Model
import io.github.mangi.eta.data.model.OpenAiCompatibleProviderSetting
import io.github.mangi.eta.data.model.RemovedProviderPolicy
import io.github.mangi.eta.data.model.ProviderAuthModes
import io.github.mangi.eta.data.model.ProviderSetting
import io.github.mangi.eta.data.model.Settings
import io.github.mangi.eta.data.model.SpeechSynthesisModels
import io.github.mangi.eta.data.model.selectedOrFirstModel
import io.github.mangi.eta.data.model.withApiKey
import io.github.mangi.eta.data.model.withModels
import io.github.mangi.eta.data.model.withSortOrder
import io.github.mangi.eta.core.AndroidAgentLogger
import io.github.mangi.eta.data.provider.BuiltinProviders
import io.github.mangi.eta.data.provider.OfficialModelCatalog
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal object ProviderRepository {
    private const val KEY_DELETED_BUILTINS = "deleted_builtin_providers"

    /** 配置与模型共用修改锁，避免旧连接的目录在认证方式切换后落库。 */
    internal val mutationMutex = Mutex()

    @Volatile
    private lateinit var applicationContext: Context

    fun init(context: Context) {
        // Rebind on initialization: Robolectric recreates Application between tests.
        // Keeping the first Application would send OAuth cleanup to stale preferences
        // while the database singleton already belongs to the current application.
        applicationContext = context.applicationContext
        ProviderCredentialRepository.init(context)
        // 旧版 Codex 登录把令牌明文保存在此，迁移后一次性清除。
        runCatching {
            context.getSharedPreferences("eta_oauth_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    /**
     * [toDomain] 的映射段必须挂在 flowOn 的上游：Room 内部的 flowOn 只包住查询本身，
     * 其后的映射按收集方上下文执行——设置页用 `collectAsState` 在主线程收集，
     * 不加这个 flowOn 的话每个 provider 的 [ProviderSecretCipher.decrypt]（Keystore
     * binder 往返）会全部落在主线程重组里（真机 trace 实证：入栈转场窗口
     * ~15 笔同步 keystore2 事务）。
     */
    fun providersFlow(): Flow<List<ProviderSetting>> =
        dao().providersFlow().map { providers ->
            providers
                .map { it.toDomain().withSpeechCatalog() }
                .filterNot { RemovedProviderPolicy.isRemoved(it) }
                .sortedBy(ProviderSetting::sortOrder)
        }.flowOn(Dispatchers.Default)

    fun settingsFlow(): Flow<Settings> =
        SettingsDataStore.settingsFlow()

    suspend fun settings(): Settings =
        SettingsDataStore.settings()

    suspend fun allProviders(): List<ProviderSetting> =
        dao().providers()
            .map { it.toDomain().withSpeechCatalog() }
            .filterNot { RemovedProviderPolicy.isRemoved(it) }
            .sortedBy(ProviderSetting::sortOrder)

    suspend fun providerById(id: String): ProviderSetting? =
        dao().providerById(id)?.toDomain()?.withSpeechCatalog()?.takeUnless { RemovedProviderPolicy.isRemoved(it) }

    suspend fun providerByModelId(modelId: String): ProviderSetting? =
        dao().providerByModelId(modelId)?.toDomain()?.takeUnless { RemovedProviderPolicy.isRemoved(it) }

    suspend fun addProvider(provider: ProviderSetting): ProviderSetting {
        val nextOrder = (allProviders().maxOfOrNull { it.sortOrder } ?: -1) + 1
        val added = provider.withSortOrder(nextOrder)
        replaceProvider(added)
        // 不自动切换到新添加的 provider，保持当前选择不变。
        return added
    }

    suspend fun updateProvider(provider: ProviderSetting) {
        RemovedProviderPolicy.requireSupported(provider)
        mutationMutex.withLock {
            val previous = requireNotNull(providerById(provider.id)) { "Provider 不存在" }
            if (previous.authMode != provider.authMode) {
                forgetCredentials(provider.id)
            }
            var entity = provider.toEntity()
            // 解不开的密文（Keystore 密钥失效）不要被「界面读出的空串」覆盖掉：
            // 库里那条 enc1. 仍然有用（密钥恢复/排障），空串回写会把证据抹掉。
            val storedCipher = dao().providerById(provider.id)?.provider?.apiKey.orEmpty()
            if (
                entity.apiKey.isBlank() &&
                storedCipher.isNotBlank() &&
                ProviderSecretCipher.isEncrypted(storedCipher) &&
                ProviderSecretCipher.decrypt(storedCipher).isBlank()
            ) {
                entity = entity.copy(apiKey = storedCipher)
            }
            require(dao().updateProvider(entity) == 1) { "Provider 不存在" }
        }
        repairSelection()
    }

    internal suspend fun replaceModels(providerId: String, models: List<Model>) {
        val provider = requireNotNull(providerById(providerId)) { "Provider 不存在" }
        dao().replaceModels(
            providerId = providerId,
            models = provider.withModels(models).toModelEntities(),
        )
    }

    suspend fun deleteProvider(id: String) {
        val deleted = mutationMutex.withLock {
            val provider = providerById(id) ?: return@withLock false
            // 内置项也允许删除：删除后写墓碑，避免下次启动被「补齐缺失内置」加回来。
            forgetCredentials(id)
            dao().deleteProvider(id)
            true
        }
        if (!deleted) return
        if (providerById(id) == null) tombstoneBuiltin(id)
        SettingsDataStore.clearSelectedModelIdForProvider(id)
        repairSelection()
    }

    /**
     * 已删除的内置提供商墓碑。
     *
     * 内置项删掉后，ensureBuiltInsMerged 会把「缺失的内置」当成新版本补回来，
     * 用户看到的就是「删了又回来了」。墓碑记录用户的删除意图，「恢复内置提供商」时清空。
     */
    private fun deletedBuiltinIds(): MutableSet<String> {
        val prefs = io.github.mangi.eta.config.Prefs.localAgentPreferences() ?: return mutableSetOf()
        val stored: Set<String> = prefs.getStringSet(KEY_DELETED_BUILTINS, emptySet()) ?: emptySet()
        return stored.toMutableSet()
    }

    private fun writeDeletedBuiltinIds(ids: Set<String>) {
        io.github.mangi.eta.config.Prefs.localAgentPreferences()
            ?.edit()
            ?.putStringSet(KEY_DELETED_BUILTINS, ids)
            ?.apply()
    }

    private fun tombstoneBuiltin(id: String) {
        val current = deletedBuiltinIds()
        if (current.add(id)) writeDeletedBuiltinIds(current)
    }

    private fun untombstoneBuiltin(id: String) {
        val current = deletedBuiltinIds()
        if (current.remove(id)) writeDeletedBuiltinIds(current)
    }

    suspend fun deleteProviders(ids: Collection<String>) {
        ids.distinct().forEach { deleteProvider(it) }
    }

    suspend fun copyProvider(id: String): ProviderSetting? {
        val source = providerById(id) ?: return null
        val nextOrder = (allProviders().maxOfOrNull { it.sortOrder } ?: -1) + 1
        val copy = source.deepCopy(
            id = newId(),
            name = "${source.name} 副本",
            sortOrder = nextOrder,
            builtIn = false,
        )
        replaceProvider(copy)
        // 复制 provider 时不自动切换当前模型。
        return copy
    }

    suspend fun resetBuiltIn(id: String) {
        untombstoneBuiltin(id)
        val builtIn = BuiltinProviders.providerById(id) ?: return
        val current = providerById(id)
        forgetCredentials(id)
        val restored = seedOfficialModelsIfEmpty(
            current
            ?.let { existing ->
                // 只有 API Key 认证的配置才把旧 apiKey 带回来；OAuth 账号的 apiKey 是占位，
                // 不能当凭据复制。takeIf 的 it 是 apiKey（String），所以继续要显式命名外层。
                val apiKey = existing.apiKey
                    .takeIf { existing.authMode == ProviderAuthModes.API_KEY }
                    .orEmpty()
                builtIn.withApiKey(apiKey).withSortOrder(existing.sortOrder)
            }
            ?: builtIn
        )
        replaceProvider(restored)
        repairSelection()
    }

    /** Runs on startup and backup restore. Does not contact any OAuth endpoint. */
    private suspend fun removeRetiredProviders() {
        dao().providers().forEach { record ->
            val provider = record.provider
            if (RemovedProviderPolicy.isRemoved(provider.baseUrl, provider.endpointMode, provider.authMode)) {
                forgetCredentials(provider.id)
                dao().deleteProvider(provider.id)
                SettingsDataStore.clearSelectedModelIdForProvider(provider.id)
            }
        }
    }

    @Volatile
    private var legacyApiKeysReencrypted = false

    /**
     * 启动级兜底：把仍以明文落库的 API key 行重写为密文（[ProviderSecretCipher]）。
     *
     * 常规写入在 toEntity 落库时即加密；这条兜底覆盖两个绕过 toEntity 的入口——
     * 老版本升级的存量行、备份恢复的直插实体（replaceAll 直接写 entity）。
     * providers 表只有个位数行，首轮扫描很轻，完成后置位跳过后续调用。
     */
    private suspend fun reencryptLegacyApiKeys() {
        if (legacyApiKeysReencrypted) return
        runCatching {
            val dao = dao()
            var dirty = false
            dao.providers().forEach { record ->
                val provider = record.provider
                val key = provider.apiKey
                if (provider.authMode == ProviderAuthModes.API_KEY && key.isNotBlank() &&
                    !ProviderSecretCipher.isEncrypted(key)
                ) {
                    dao.updateProvider(provider.copy(apiKey = ProviderSecretCipher.encrypt(key)))
                    dirty = true
                }
            }
            legacyApiKeysReencrypted = true
            if (dirty) AndroidAgentLogger.warn("Provider api keys re-encrypted at rest")
        }.onFailure {
            // 加密失败（Keystore 异常）时保留重试机会，不再把明文当成「已加密」。
            AndroidAgentLogger.warn("Provider api key re-encrypt skipped: ${it.javaClass.simpleName}")
        }
    }

    /** 恢复内置提供商：先清空删除墓碑，再按目录补齐缺失的内置项。 */
    suspend fun restoreBuiltIns() {
        writeDeletedBuiltinIds(emptySet())
        ensureBuiltInsMerged()
    }

    suspend fun ensureBuiltInsMerged() {
        removeRetiredProviders()
        reencryptLegacyApiKeys()
        // 远端目录（默认关闭）：开启后先刷新缓存，再取覆盖后的列表；任何失败都会回落编译期常量。
        // 本类自己的 applicationContext（init 时注入），比从 EtaApp.serviceInstance 绕更可靠。
        val catalogContext: android.content.Context? =
            if (::applicationContext.isInitialized) applicationContext else null
        // 开关来自设置：默认 false，此时下面的 refresh/providers 都直接返回常量，不联网。
        // 与 UI 侧一致：这个键只存在于 localAgent，用 isEnabled 会读到 remote 的默认 false。
        io.github.mangi.eta.data.provider.BuiltinCatalogOverlay.enabled =
            io.github.mangi.eta.config.Prefs.localAgentPreferences()?.getBoolean(
                io.github.mangi.eta.config.Prefs.Keys.BUILTIN_CATALOG_REMOTE,
                false,
            ) ?: false
        if (io.github.mangi.eta.data.provider.BuiltinCatalogOverlay.enabled && catalogContext != null) {
            runCatching { io.github.mangi.eta.data.provider.BuiltinCatalogOverlay.refresh(catalogContext) }
        }
        val builtinCatalog = catalogContext
            ?.let { io.github.mangi.eta.data.provider.BuiltinCatalogOverlay.providers(it) }
            ?: BuiltinProviders.PROVIDERS
        val current = allProviders()
        val catalogIds = builtinCatalog.mapTo(mutableSetOf()) { it.id }
        val stale = current.filter { it.isBuiltIn && it.id !in catalogIds }
        stale.forEach { provider ->
            dao().deleteProvider(provider.id)
            SettingsDataStore.clearSelectedModelIdForProvider(provider.id)
        }
        val remaining = if (stale.isEmpty()) current else allProviders()
        if (remaining.isEmpty()) {
            if (builtinCatalog.isNotEmpty()) {
                insertProviders(builtinCatalog.map(::seedOfficialModelsIfEmpty))
            }
            repairSelection()
            return
        }

        val existingIds = remaining.mapTo(mutableSetOf()) { it.id }
        val tombstones = deletedBuiltinIds()
        val missing = builtinCatalog.filterNot { it.id in existingIds || it.id in tombstones }
        if (missing.isNotEmpty()) {
            insertProviders(missing.map(::seedOfficialModelsIfEmpty))
        }
        repairSelection()
    }

    suspend fun repairSelection(): Settings {
        val providers = allProviders()
        val settings = SettingsDataStore.settings()
        val selectedProvider = providers.firstOrNull { it.id == settings.selectedProviderId && it.isEnabled }
            ?: providers.firstOrNull { it.isEnabled }
        val activeModel = selectedProvider
            ?.takeIf { it.id == settings.selectedProviderId }
            ?.models
            ?.firstOrNull { it.id == settings.selectedModelId && it.isEnabled }
        val rememberedModelId = selectedProvider?.let {
            SettingsDataStore.selectedModelIdForProvider(it.id)
        }
        val selectedModel = activeModel ?: selectedProvider?.selectedOrFirstModel(rememberedModelId)
        val repaired = settings.copy(
            selectedProviderId = selectedProvider?.id,
            selectedModelId = selectedModel?.id,
        )
        SettingsDataStore.setSelection(repaired.selectedProviderId, repaired.selectedModelId)
        return repaired
    }

    fun newId(): String = UUID.randomUUID().toString()

    private suspend fun forgetCredentials(providerId: String) = withContext(Dispatchers.IO) {
        ProviderCredentialRepository.forget(providerId)
    }

    private fun dao() =
        EtaDatabase.get(appContext()).providerDao()

    internal fun context(): Context = appContext()

    private fun appContext(): Context {
        check(::applicationContext.isInitialized) {
            "ProviderRepository.init(context) must be called in Application.onCreate()"
        }
        return applicationContext
    }

    private suspend fun replaceProvider(provider: ProviderSetting) {
        RemovedProviderPolicy.requireSupported(provider)
        dao().replaceProvider(
            provider = provider.toEntity(),
            models = provider.toModelEntities(),
        )
    }

    private suspend fun insertProviders(providers: List<ProviderSetting>) {
        dao().insertProvidersWithModels(
            providers.map { provider ->
                ProviderWithModelsSeed(
                    provider = provider.toEntity(),
                    models = provider.toModelEntities(),
                )
            }
        )
    }

    /**
     * 把 models.dev 目录里「本地还没有」的模型补进该服务商。
     *
     * 与 [seedOfficialModelsIfEmpty] 的区别：那个只在列表为空时播种，用户删掉的模型不会
     * 自己回来；这个是显式动作（模型页的「从目录补全」），按 modelId 去重，只增不改，
     * 已有模型的名字、窗口覆盖与开关都原样保留。
     */
    suspend fun mergeCatalogModels(providerId: String): Int = mutationMutex.withLock {
        val provider = providerById(providerId) ?: return@withLock 0
        val existingIds = provider.models.map { it.modelId.trim().lowercase() }.toSet()
        val candidates = ModelsDevCatalog.modelsForProvider(context(), provider)
            .filter { it.modelId.trim().lowercase() !in existingIds }
        if (candidates.isEmpty()) return@withLock 0
        val base = provider.models
        val merged = base + candidates.mapIndexed { index, model ->
            model.copy(sortOrder = base.size + index)
        }
        // updateProvider 内部会再取一次 mutationMutex，而 Mutex 不可重入：这里已持锁，
        // 必须走不取锁的 replaceModels，否则第一次点「补全」就死锁。
        replaceModels(providerId, merged)
        candidates.size
    }

    private fun seedOfficialModelsIfEmpty(provider: ProviderSetting): ProviderSetting {
        if (provider.models.isNotEmpty() || ProviderAuthModes.isOAuth(provider.authMode)) return provider
        val seededModels = OfficialModelCatalog.modelsForProvider(provider)
            .ifEmpty { ModelsDevCatalog.modelsForProvider(context(), provider) }
        return if (seededModels.isEmpty()) provider else provider.withModels(seededModels)
    }

    private fun ProviderSetting.deepCopy(
        id: String,
        name: String,
        sortOrder: Int,
        builtIn: Boolean,
    ): ProviderSetting {
        val copiedModels = models.mapIndexed { index, model ->
            model.copy(id = newId(), isBuiltIn = builtIn, sortOrder = index)
        }
        return when (this) {
            is OpenAiCompatibleProviderSetting -> copy(
                id = id,
                name = name,
                sortOrder = sortOrder,
                isBuiltIn = builtIn,
                models = copiedModels,
            )

            is AnthropicProviderSetting -> copy(
                id = id,
                name = name,
                sortOrder = sortOrder,
                isBuiltIn = builtIn,
                models = copiedModels,
            )

            is CustomProviderSetting -> copy(
                id = id,
                name = name,
                sortOrder = sortOrder,
                isBuiltIn = builtIn,
                models = copiedModels,
            )
        }
    }

    private fun ProviderSetting.withSpeechCatalog(): ProviderSetting =
        withModels(SpeechSynthesisModels.mergeCatalog(this))
}
