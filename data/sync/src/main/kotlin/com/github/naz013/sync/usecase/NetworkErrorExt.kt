package com.github.naz013.sync.usecase

import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

internal fun Throwable.isNetworkError(): Boolean {
  var current: Throwable? = this
  var depth = 0
  while (current != null && depth < MAX_CAUSE_DEPTH) {
    if (current is UnknownHostException ||
      current is ConnectException ||
      current is SocketTimeoutException ||
      current is NoRouteToHostException ||
      current is SocketException ||
      current is SSLException
    ) {
      return true
    }
    current = current.cause
    depth++
  }
  return false
}

private const val MAX_CAUSE_DEPTH = 10
