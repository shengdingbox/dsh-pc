package com.clarklevis.dsh.shared.cache

internal actual fun writeChatCacheLog(message: String, warning: Boolean) {
    if (warning) System.err.println("[ChatHistoryCache] $message")
    else println("[ChatHistoryCache] $message")
}
