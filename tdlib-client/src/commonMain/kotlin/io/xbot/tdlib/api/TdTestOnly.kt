package io.xbot.tdlib.api

/** What td_api.tl documents as for testing only: a function or an object for testing TDLib itself. */
@RequiresOptIn("For testing TDLib only", RequiresOptIn.Level.WARNING)
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.CLASS, AnnotationTarget.PROPERTY)
public annotation class TdTestOnly
