package com.github.naz013.sync.usecase.upload

import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.domain.sync.SyncState
import com.github.naz013.logging.Logger
import com.github.naz013.repository.RemoteFileMetadataRepository
import com.github.naz013.files.DataType
import com.github.naz013.sync.SyncDataConverter
import com.github.naz013.sync.local.DataTypeRepositoryCallerFactory
import com.github.naz013.sync.usecase.CreateCloudFileUseCase
import com.github.naz013.sync.usecase.CreateRemoteFileMetadataUseCase
import com.github.naz013.sync.usecase.GetAllowedCloudApisUseCase

internal class UploadSingleUseCase(
  private val dataTypeRepositoryCallerFactory: DataTypeRepositoryCallerFactory,
  private val syncDataConverter: SyncDataConverter,
  private val createCloudFileUseCase: CreateCloudFileUseCase,
  private val remoteFileMetadataRepository: RemoteFileMetadataRepository,
  private val createRemoteFileMetadataUseCase: CreateRemoteFileMetadataUseCase,
  private val getAllowedCloudApisUseCase: GetAllowedCloudApisUseCase,
  private val preProcessUploadingFileUseCase: PreProcessUploadingFileUseCase
) {
  /**
   * Uploads a single item to all configured cloud sources.
   *
   * Updates sync state through the lifecycle: Uploading -> Synced (on success) or FailedToUpload (on error).
   * If the item is not found locally, sets state to FailedToUpload and throws an exception.
   *
   * A [ReminderV2] with `offlineOnly = true` is silently skipped - this is the single choke point
   * every upload path (scheduled-after-save, bulk, force-upload, single-item sync) funnels through,
   * so this is where that flag has to be enforced.
   *
   * @param dataType The type of data to upload
   * @param id The unique identifier of the item
   * @throws IllegalArgumentException if the id is blank or no data found for the id
   * @throws Exception if upload fails
   */
  suspend operator fun invoke(dataType: DataType, id: String) {
    require(id.isNotBlank()) { "Id cannot be blank" }
    val caller = dataTypeRepositoryCallerFactory.getCaller(dataType)
    val data = caller.getById(id) ?: run {
      caller.updateSyncState(id, SyncState.FailedToUpload)
      throw IllegalArgumentException("No data found for id: $id")
    }
    if (data is ReminderV2 && data.offlineOnly) {
      Logger.i(TAG, "Skipping upload for offline-only reminder, id: $id")
      return
    }
    try {
      caller.updateSyncState(id, SyncState.Uploading)
      Logger.d(TAG, "Uploading item with id: $id of type: $dataType, data: $data")
      val cloudFile = createCloudFileUseCase(dataType, data)
      getAllowedCloudApisUseCase().forEach { cloudFileApi ->
        val preProcessedData = preProcessUploadingFileUseCase(
          dataType = dataType,
          data = data,
          cloudFileApi = cloudFileApi,
          cloudFile = cloudFile
        )
        val resultFile = syncDataConverter.create(preProcessedData).use { stream ->
          cloudFileApi.uploadFile(stream, cloudFile)
        }
        val remoteFileMetadata = createRemoteFileMetadataUseCase(
          source = cloudFileApi.source.value,
          cloudFile = resultFile,
          any = data
        )
        remoteFileMetadataRepository.save(remoteFileMetadata)
      }
      caller.updateSyncState(id, SyncState.Synced)
    } catch (e: Exception) {
      Logger.e(TAG, "Failed to upload item with id: $id of type: $dataType", e)
      caller.updateSyncState(id, SyncState.FailedToUpload)
      throw e
    }
  }

  companion object {
    private const val TAG = "UploadSingleUseCase"
  }
}
