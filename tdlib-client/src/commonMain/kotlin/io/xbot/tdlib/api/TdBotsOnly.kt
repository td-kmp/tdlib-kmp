package io.xbot.tdlib.api

/** What td_api.tl documents as for bots only: a function, an object or a field that only a bot can use. */
@RequiresOptIn("Only bots can use it", RequiresOptIn.Level.WARNING)
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.CLASS, AnnotationTarget.PROPERTY)
public annotation class TdBotsOnly
