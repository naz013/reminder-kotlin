package com.github.naz013.sync

import com.github.naz013.files.DataType
import com.github.naz013.logging.Logger
import com.github.naz013.sync.cache.SyncApiSessionCache
import com.github.naz013.sync.local.DataTypeRepositoryCallerFactory
import com.github.naz013.sync.performance.measure
import com.github.naz013.sync.usecase.GetAllowedDataTypesUseCase
import com.github.naz013.sync.usecase.HasAnyCloudApiUseCase
import com.github.naz013.sync.usecase.isNetworkError
import com.github.naz013.sync.usecase.delete.DeleteDataTypeUseCase
import com.github.naz013.sync.usecase.delete.DeleteSingleUseCase
import com.github.naz013.sync.usecase.download.DownloadLegacyFilesUseCase
import com.github.naz013.sync.usecase.download.DownloadSingleUseCase
import com.github.naz013.sync.usecase.download.DownloadUseCase
import com.github.naz013.sync.usecase.upload.UploadDataTypeUseCase
import com.github.naz013.sync.usecase.upload.UploadSingleUseCase

internal class SyncApiImpl(
  private val dataTypeRepositoryCallerFactory: DataTypeRepositoryCallerFactory,
  private val getAllowedDataTypesUseCase: GetAllowedDataTypesUseCase,
  private val uploadSingleUseCase: UploadSingleUseCase,
  private val downloadSingleUseCase: DownloadSingleUseCase,
  private val downloadUseCase: DownloadUseCase,
  private val deleteSingleUseCase: DeleteSingleUseCase,
  private val deleteDataTypeUseCase: DeleteDataTypeUseCase,
  private val uploadDataTypeUseCase: UploadDataTypeUseCase,
  private val hasAnyCloudApiUseCase: HasAnyCloudApiUseCase,
  private val syncApiSessionCache: SyncApiSessionCache,
  private val downloadLegacyFilesUseCase: DownloadLegacyFilesUseCase,
  private val isProUserUseCase: IsProUserUseCase,
  private val syncExecutionLock: SyncExecutionLock = SyncExecutionLock()
) : SyncApi {

  /**
   * Deletion is deliberately never gated here: a user whose Pro subscription lapses must still
   * be able to remove their own already-synced Pro-only data (e.g. workflow rules) from the
   * cloud - otherwise it's stranded forever, the same class of bug fixed for legacy files.
   */
  private fun isDataTypeAllowed(dataType: DataType): Boolean {
    return !dataType.isProOnly || isProUserUseCase()
  }

  override suspend fun sync(forceUpload: Boolean): SyncResult = syncExecutionLock.withLock {
    measure("Total sync") {
      if (!hasAnyCloudApiUseCase()) {
        Logger.i(TAG, "No cloud API configured for sync.")
        return@measure SyncResult.Skipped
      }
      val allowedDataTypes = getAllowedDataTypesUseCase().filter(::isDataTypeAllowed)
      if (allowedDataTypes.isEmpty()) {
        Logger.i(TAG, "No allowed data types for sync.")
        return@measure SyncResult.Skipped
      }
      val results = mutableListOf<SyncResult>()
      try {
        for (dataType in allowedDataTypes) {
          try {
            results.add(syncInternal(dataType, forceUpload))
          } catch (e: Exception) {
            if (e.isNetworkError()) {
              Logger.w(TAG, "Network error during sync for $dataType; aborting remaining data types: ${e.message}")
              return@measure SyncResult.Success(
                downloaded = results.filterIsInstance<SyncResult.Success>().flatMap { it.downloaded },
                success = false
              )
            }
            throw e
          }
        }
        // Download legacy files after all other sync is done
        downloadLegacyFilesUseCase()
        SyncResult.Success(
          downloaded = results.filterIsInstance<SyncResult.Success>().flatMap { it.downloaded },
          success = results.all { it is SyncResult.Success }
        )
      } finally {
        syncApiSessionCache.clearCache()
      }
    }
  }

  override suspend fun sync(dataType: DataType, forceUpload: Boolean): SyncResult = syncExecutionLock.withLock {
    measure("Sync for data type: $dataType") {
      if (!hasAnyCloudApiUseCase()) {
        Logger.i(TAG, "No cloud API configured for sync.")
        return@measure SyncResult.Skipped
      }
      if (!isDataTypeAllowed(dataType)) {
        Logger.i(TAG, "Data type $dataType requires a Pro subscription. Skipping sync.")
        return@measure SyncResult.Skipped
      }
      try {
        syncInternal(dataType, forceUpload).also {
          downloadLegacyFilesUseCase()
        }
      } catch (e: Exception) {
        if (e.isNetworkError()) {
          Logger.w(TAG, "Network error during sync for $dataType: ${e.message}")
          SyncResult.Success(downloaded = emptyList(), success = false)
        } else {
          throw e
        }
      } finally {
        syncApiSessionCache.clearCache()
      }
    }
  }

  private suspend fun syncInternal(dataType: DataType, forceUpload: Boolean): SyncResult {
    Logger.i(TAG, "Syncing items for data type: $dataType")
    if (forceUpload) {
      forceUploadInternal(dataType)
    } else {
      uploadInternal(dataType)
    }
    return downloadUseCase(dataType)
  }

  override suspend fun sync(dataType: DataType, id: String, forceUpload: Boolean): SyncResult = syncExecutionLock.withLock {
    measure("Sync single item. dataType: $dataType, id: $id") {
      require(id.isNotBlank()) { "Id cannot be blank" }
      if (!hasAnyCloudApiUseCase()) {
        Logger.i(TAG, "No cloud API configured for sync.")
        return@measure SyncResult.Skipped
      }
      if (!isDataTypeAllowed(dataType)) {
        Logger.i(TAG, "Data type $dataType requires a Pro subscription. Skipping sync.")
        return@measure SyncResult.Skipped
      }
      if (dataType == DataType.Settings) {
        throw IllegalArgumentException("Cannot sync single settings item.")
      }
      if (dataType == DataType.TagAssignments) {
        throw IllegalArgumentException("Cannot sync single tag assignments item.")
      }
      Logger.i(TAG, "Syncing single item. dataType: $dataType, id: $id")
      try {
        uploadSingleUseCase(dataType, id)
        downloadSingleUseCase(dataType, id)
      } finally {
        syncApiSessionCache.clearCache()
      }
    }
  }

  override suspend fun upload() = syncExecutionLock.withLock {
    measure("Total upload") {
      if (!hasAnyCloudApiUseCase()) {
        Logger.i(TAG, "No cloud API configured for upload.")
        return@measure
      }
      val allowedDataTypes = getAllowedDataTypesUseCase().filter(::isDataTypeAllowed)
      try {
        for (dataType in allowedDataTypes) {
          Logger.i(TAG, "Uploading items for data type: $dataType")
          try {
            uploadInternal(dataType)
          } catch (e: Exception) {
            if (e.isNetworkError()) {
              Logger.w(TAG, "Network error during upload for $dataType; aborting remaining data types: ${e.message}")
              break
            }
            throw e
          }
        }
      } finally {
        syncApiSessionCache.clearCache()
      }
    }
  }

  override suspend fun upload(dataType: DataType) = syncExecutionLock.withLock {
    measure("Upload for data type: $dataType") {
      if (!hasAnyCloudApiUseCase()) {
        Logger.i(TAG, "No cloud API configured for upload.")
        return@measure
      }
      if (!isDataTypeAllowed(dataType)) {
        Logger.i(TAG, "Data type $dataType requires a Pro subscription. Skipping upload.")
        return@measure
      }
      try {
        uploadInternal(dataType)
      } catch (e: Exception) {
        if (e.isNetworkError()) {
          Logger.w(TAG, "Network error during upload for $dataType: ${e.message}")
        } else {
          throw e
        }
      } finally {
        syncApiSessionCache.clearCache()
      }
    }
  }

  private suspend fun uploadInternal(dataType: DataType) {
    uploadDataTypeUseCase(dataType)
  }

  override suspend fun upload(dataType: DataType, id: String) = syncExecutionLock.withLock {
    measure("Upload single item. dataType: $dataType, id: $id") {
      require(id.isNotBlank()) { "Id cannot be blank" }
      if (!hasAnyCloudApiUseCase()) {
        Logger.i(TAG, "No cloud API configured for upload.")
        return@measure
      }
      if (!isDataTypeAllowed(dataType)) {
        Logger.i(TAG, "Data type $dataType requires a Pro subscription. Skipping upload.")
        return@measure
      }
      if (dataType == DataType.Settings) {
        throw IllegalArgumentException("Cannot upload single settings item.")
      }
      if (dataType == DataType.TagAssignments) {
        throw IllegalArgumentException("Cannot upload single tag assignments item.")
      }
      Logger.i(TAG, "Uploading single item. dataType: $dataType, id: $id")
      try {
        uploadSingleUseCase(dataType, id)
      } finally {
        syncApiSessionCache.clearCache()
      }
    }
  }

  override suspend fun forceUpload() = syncExecutionLock.withLock {
    if (!hasAnyCloudApiUseCase()) {
      Logger.i(TAG, "No cloud API configured for upload.")
      return@withLock
    }
    val allowedDataTypes = getAllowedDataTypesUseCase().filter(::isDataTypeAllowed)
    try {
      for (dataType in allowedDataTypes) {
        try {
          forceUploadInternal(dataType)
        } catch (e: Exception) {
          if (e.isNetworkError()) {
            Logger.w(TAG, "Network error during force upload for $dataType; aborting remaining data types: ${e.message}")
            break
          }
          throw e
        }
      }
    } finally {
      syncApiSessionCache.clearCache()
    }
  }

  override suspend fun forceUpload(dataType: DataType) = syncExecutionLock.withLock {
    if (!hasAnyCloudApiUseCase()) {
      Logger.i(TAG, "No cloud API configured for upload.")
      return@withLock
    }
    if (!isDataTypeAllowed(dataType)) {
      Logger.i(TAG, "Data type $dataType requires a Pro subscription. Skipping force upload.")
      return@withLock
    }
    try {
      forceUploadInternal(dataType)
    } catch (e: Exception) {
      if (e.isNetworkError()) {
        Logger.w(TAG, "Network error during force upload for $dataType: ${e.message}")
      } else {
        throw e
      }
    } finally {
      syncApiSessionCache.clearCache()
    }
  }

  private suspend fun forceUploadInternal(dataType: DataType) {
    Logger.i(TAG, "Force uploading items for data type: $dataType")
    if (dataType == DataType.Settings || dataType == DataType.TagAssignments) {
      // Whole-collection snapshot types have no per-id sync state to ignore, so forcing
      // them is identical to a normal upload - delegate to the same always-upload path
      // instead of falling through to getAllIds(), which is a no-op for these types.
      uploadDataTypeUseCase(dataType)
      return
    }
    val repositoryCaller = dataTypeRepositoryCallerFactory.getCaller(dataType)
    val ids = repositoryCaller.getAllIds()
    Logger.i(TAG, "Found ${ids.size} items to force upload for data type: $dataType")
    for (id in ids) {
      uploadSingleUseCase(dataType, id)
    }
  }

  override suspend fun forceUpload(dataType: DataType, id: String) = syncExecutionLock.withLock {
    require(id.isNotBlank()) { "Id cannot be blank" }
    if (!hasAnyCloudApiUseCase()) {
      Logger.i(TAG, "No cloud API configured for upload.")
      return@withLock
    }
    if (!isDataTypeAllowed(dataType)) {
      Logger.i(TAG, "Data type $dataType requires a Pro subscription. Skipping force upload.")
      return@withLock
    }
    Logger.i(TAG, "Force uploading single item. dataType: $dataType, id: $id")
    try {
      uploadSingleUseCase(dataType, id)
    } finally {
      syncApiSessionCache.clearCache()
    }
  }

  override suspend fun delete() = syncExecutionLock.withLock {
    measure("Total delete") {
      if (!hasAnyCloudApiUseCase()) {
        Logger.i(TAG, "No cloud API configured for delete.")
        return@measure
      }
      val allowedDataTypes = getAllowedDataTypesUseCase()
      try {
        for (dataType in allowedDataTypes) {
          Logger.i(TAG, "Deleting data type from cloud: $dataType")
          deleteDataTypeUseCase(dataType)
        }
      } finally {
        syncApiSessionCache.clearCache()
      }
    }
  }

  override suspend fun delete(dataType: DataType) = syncExecutionLock.withLock {
    measure("Delete for data type: $dataType") {
      if (!hasAnyCloudApiUseCase()) {
        Logger.i(TAG, "No cloud API configured for delete.")
        return@measure
      }
      Logger.i(TAG, "Deleting data type from cloud: $dataType")
      try {
        deleteDataTypeUseCase(dataType)
      } finally {
        syncApiSessionCache.clearCache()
      }
    }
  }

  override suspend fun delete(dataType: DataType, id: String) = syncExecutionLock.withLock {
    measure("Delete single item. dataType: $dataType, id: $id") {
      require(id.isNotBlank()) { "Id cannot be blank" }
      if (!hasAnyCloudApiUseCase()) {
        Logger.i(TAG, "No cloud API configured for delete.")
        return@measure
      }
      Logger.i(TAG, "Deleting single item from cloud. dataType: $dataType, id: $id")
      try {
        deleteSingleUseCase(dataType, id)
      } finally {
        syncApiSessionCache.clearCache()
      }
    }
  }

  override suspend fun delete(dataType: DataType, ids: List<String>) = syncExecutionLock.withLock {
    measure("Delete multiple items. dataType: $dataType, ids count: ${ids.size}") {
      require(ids.isNotEmpty()) { "Ids list cannot be empty" }
      require(ids.all { it.isNotBlank() }) { "All ids must be non-blank" }
      if (!hasAnyCloudApiUseCase()) {
        Logger.i(TAG, "No cloud API configured for delete.")
        return@measure
      }
      Logger.i(TAG, "Deleting multiple items from cloud. dataType: $dataType, ids count: ${ids.size}")
      try {
        for (id in ids) {
          deleteSingleUseCase(dataType, id)
        }
      } finally {
        syncApiSessionCache.clearCache()
      }
    }
  }

  companion object {
    private const val TAG = "SyncApiImpl"
  }
}
