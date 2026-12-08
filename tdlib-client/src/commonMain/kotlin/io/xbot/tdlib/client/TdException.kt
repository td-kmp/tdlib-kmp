package io.xbot.tdlib.client

import io.xbot.tdlib.api.Error

public class TdException(public val error: Error) : Exception("TDLib error ${error.code}: ${error.message}") {
    public val code: Int get() = error.code
}
