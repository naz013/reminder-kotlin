package com.github.naz013.sync.usecase.download

import com.github.naz013.domain.sync.SyncState
import com.github.naz013.logging.Logger
import com.github.naz013.repository.RemoteFileMetadataRepository
import com.github.naz013.sync.DataPostProcessor
import com.github.naz013.files.DataType
import com.github.naz013.sync.Downloaded
import com.github.naz013.sync.SyncResult
import com.github.naz013.sync.local.DataTypeRepositoryCallerFactory
import com.github.naz013.sync.usecase.CreateRemoteFileMetadataUseCase
import com.github.naz013.sync.usecase.FindAllFilesToDownloadUseCase
import com.github.naz013.sync.usecase.GetLocalUuIdUseCase
import com.github.naz013.sync.usecase.isNetworkError

internal class DownloadUseCase(
  private val dataTypeRepositoryCallerFactory: DataTypeRepositoryCallerFactory,
  private val remoteFileMetadataRepository: RemoteFileMetadataRepository,
  private val createRemoteFileMetadataUseCase: CreateRemoteFileMetadataUseCase,
  private val findAllFilesToDownloadUseCase: FindAllFilesToDownloadUseCase,
  private val getLocalUuIdUseCase: GetLocalUuIdUseCase,
  private val dataPostProcessor: DataPostProcessor,
  private val downloadCloudFileUseCase: DownloadCloudFileUseCase,
) {
  /**
   * Downloads all files of a specific data type from all configured cloud sources.
   *
   * Iterates through all cloud sources and downloads files that are newer than
   * the local version or don't exist locally. Updates sync state to Synced on success.
   *
   * @param dataType The type of data to download
   * @return SyncResult with list of downloaded items or Skipped if nothing to download
   * @throws Exception if download or processing fails for any file
   */
  suspend operator fun invoke(dataType: DataType): SyncResult {
    val caller = dataTypeRepositoryCallerFactory.getCaller(dataType)
    val newestResult = findAllFilesToDownloadUseCase(dataType) ?: run {
      Logger.i(TAG, "No files to download for dataType: $dataType")
      return SyncResult.Skipped
    }
    // Items with local changes not yet uploaded must not be clobbered by an older-relative-to-them
    // cloud copy - skip them here and let the next sync re-evaluate once they've been uploaded.
    val pendingUploadIds = caller.getIdsByState(
      listOf(SyncState.WaitingForUpload, SyncState.FailedToUpload)
    ).toSet()
    val downloadedFiles = mutableListOf<Downloaded>()
    for (cloudFilesWithSource in newestResult.sources) {
      val cloudFileApi = cloudFilesWithSource.source
      for (cloudFile in cloudFilesWithSource.cloudFiles) {
        Logger.i(TAG, "Downloading file: ${cloudFile.name} from source: ${cloudFileApi.source}")
        val data = try {
          downloadCloudFileUseCase(
            cloudFileApi = cloudFileApi,
            cloudFile = cloudFile,
            dataType = dataType
          )
        } catch (e: Exception) {
          if (e.isNetworkError()) {
            Logger.w(TAG, "Network error downloading ${cloudFile.name} for $dataType; aborting: ${e.message}")
            throw e
          }
          Logger.e(TAG, "Failed to parse downloaded file for dataType: $dataType, file: ${cloudFile.name}, error: $e")
          continue
        }
        val id = getLocalUuIdUseCase(data)

        if (id in pendingUploadIds) {
          Logger.w(TAG, "Skipping download for id: $id, local changes are still pending upload.")
          continue
        }

        caller.insertOrUpdate(data)
        dataPostProcessor.process(dataType, data)
        val remoteFileMetadata = createRemoteFileMetadataUseCase(
          source = cloudFileApi.source.value,
          cloudFile = cloudFile,
          any = data
        )
        remoteFileMetadataRepository.save(remoteFileMetadata)
        caller.updateSyncState(id, SyncState.Synced)
        Logger.i(TAG, "Downloaded and saved file: ${cloudFile.name} from source: ${cloudFileApi.source}")
        downloadedFiles.add(Downloaded(dataType, id))
      }
    }
    return if (downloadedFiles.isNotEmpty()) {
      SyncResult.Success(
        downloaded = downloadedFiles,
        success = true
      )
    } else {
      SyncResult.Skipped
    }
  }

  companion object {
    private const val TAG = "DownloadUseCase"
  }
}
