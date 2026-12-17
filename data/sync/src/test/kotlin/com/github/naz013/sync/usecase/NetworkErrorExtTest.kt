package com.github.naz013.sync.usecase

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

class NetworkErrorExtTest {

  @Test
  fun `returns true for direct network exceptions`() {
    assertTrue(UnknownHostException("Unable to resolve host").isNetworkError())
    assertTrue(SocketTimeoutException("connect timed out").isNetworkError())
    assertTrue(ConnectException("failed to connect").isNetworkError())
    assertTrue(NoRouteToHostException("no route").isNetworkError())
    assertTrue(SocketException("network unreachable").isNetworkError())
    assertTrue(SSLHandshakeException("handshake failed").isNetworkError())
  }

  @Test
  fun `returns true when network exception is wrapped in cause chain`() {
    val wrapped = RuntimeException("outer", IllegalStateException("mid", UnknownHostException("dns failed")))
    assertTrue(wrapped.isNetworkError())
  }

  @Test
  fun `returns false for non-network exceptions`() {
    assertFalse(RuntimeException("parse error").isNetworkError())
    assertFalse(IllegalArgumentException("bad id").isNetworkError())
  }
}
