package com.github.naz013.cloudapi.googledrive

import android.content.Context
import com.github.naz013.cloudapi.CloudFile
import com.google.api.client.util.DateTime
import com.google.api.services.drive.Drive
import com.google.api.services.drive.model.File
import com.google.api.services.drive.model.FileList
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.InputStream
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class GoogleDriveApiImplTest {

  private lateinit var context: Context
  private lateinit var authManager: GoogleDriveAuthManager
  private lateinit var drive: Drive
  private lateinit var driveFiles: Drive.Files
  private lateinit var listRequest: Drive.Files.List
  private lateinit var createRequest: Drive.Files.Create
  private lateinit var deleteRequest: Drive.Files.Delete

  @Before
  fun setUp() {
    context = mockk(relaxed = true)
    authManager = mockk(relaxed = true)
    drive = mockk()
    driveFiles = mockk()
    listRequest = mockk()
    createRequest = mockk()
    deleteRequest = mockk()

    every { authManager.hasGooglePlayServices() } returns true
    every { authManager.isAuthorized() } returns true
    every { drive.files() } returns driveFiles
    every { driveFiles.list() } returns listRequest
    every { listRequest.setSpaces(any()) } returns listRequest
    every { listRequest.setFields(any()) } returns listRequest
    every { listRequest.setPageSize(any()) } returns listRequest
    every { listRequest.setQ(any()) } returns listRequest
  }

  @Test
  fun `uploadFile aborts before create and closes stream when delete lookup fails with UnknownHostException`() = runTest {
    // Arrange
    val api = GoogleDriveApiImpl(context, authManager, driveFactory = { drive })
    val stream = mockk<InputStream>(relaxed = true)
    val cloudFile = CloudFile(name = "reminder.ta2", fileExtension = ".ta2")
    every { listRequest.execute() } throws UnknownHostException("Unable to resolve host \"www.googleapis.com\"")

    // Act
    var caught: Throwable? = null
    try {
      api.uploadFile(stream, cloudFile)
    } catch (e: UnknownHostException) {
      caught = e
    }

    // Assert
    assertTrue(caught is UnknownHostException)
    verify(exactly = 1) { stream.close() }
    verify(exactly = 0) { driveFiles.create(any(), any()) }
  }

  @Test
  fun `uploadFile closes stream when api is not initialized`() = runTest {
    // Arrange
    every { authManager.isAuthorized() } returns false
    val api = GoogleDriveApiImpl(context, authManager, driveFactory = { drive })
    val stream = mockk<InputStream>(relaxed = true)
    val cloudFile = CloudFile(name = "reminder.ta2", fileExtension = ".ta2")

    // Act
    var caught: Throwable? = null
    try {
      api.uploadFile(stream, cloudFile)
    } catch (e: IllegalStateException) {
      caught = e
    }

    // Assert
    assertTrue(caught is IllegalStateException)
    verify(exactly = 1) { stream.close() }
  }

  @Test
  fun `uploadFile closes stream when file name is empty`() = runTest {
    // Arrange
    val api = GoogleDriveApiImpl(context, authManager, driveFactory = { drive })
    val stream = mockk<InputStream>(relaxed = true)
    val cloudFile = CloudFile(name = "", fileExtension = ".ta2")

    // Act
    var caught: Throwable? = null
    try {
      api.uploadFile(stream, cloudFile)
    } catch (e: IllegalArgumentException) {
      caught = e
    }

    // Assert
    assertTrue(caught is IllegalArgumentException)
    verify(exactly = 1) { stream.close() }
  }

  @Test
  fun `uploadFile deletes existing file creates new file and closes stream on success`() = runTest {
    // Arrange
    val api = GoogleDriveApiImpl(context, authManager, driveFactory = { drive })
    val stream = mockk<InputStream>(relaxed = true)
    val cloudFile = CloudFile(name = "reminder.ta2", fileExtension = ".ta2")
    val existingFile = File().apply {
      id = "old-id"
      name = "reminder.ta2"
    }
    val uploadedFile = File().apply {
      id = "new-id"
      name = "reminder.ta2"
      modifiedTime = DateTime(12345L)
      version = 2L
    }
    every { listRequest.execute() } returns FileList().apply { files = listOf(existingFile) }
    every { driveFiles.delete("old-id") } returns deleteRequest
    every { deleteRequest.execute() } returns null
    every { driveFiles.create(any(), any()) } returns createRequest
    every { createRequest.setFields(any()) } returns createRequest
    every { createRequest.execute() } returns uploadedFile

    // Act
    val result = api.uploadFile(stream, cloudFile)

    // Assert
    assertEquals("new-id", result.id)
    assertEquals(12345L, result.lastModified)
    assertEquals(2L, result.version)
    verify(exactly = 1) { driveFiles.delete("old-id") }
    verify(exactly = 1) { createRequest.execute() }
    verify(exactly = 1) { stream.close() }
  }

  @Test
  fun `deleteFile returns false when network times out`() = runTest {
    // Arrange
    val api = GoogleDriveApiImpl(context, authManager, driveFactory = { drive })
    every { listRequest.execute() } throws SocketTimeoutException("failed to connect after 20000ms")

    // Act
    val result = api.deleteFile("reminder.ta2")

    // Assert
    assertFalse(result)
  }
}
