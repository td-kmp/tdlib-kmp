package io.xbot.convention.tl

const val doubleSlashToken = "//"
const val functionsToken = "---functions---"
const val descriptionAddressToken = "@description"
const val classAddressToken = "@class"
const val addressToken = "@"
const val spaceToken = " "
const val equalToken = "="
const val descriptionToken = "description"
const val descriptionParamToken = "param_description"
const val slashDashToken = "//-"

internal fun String.capitalized(): String = replaceFirstChar(Char::titlecase)

internal fun String.decapitalized(): String = replaceFirstChar(Char::lowercase)
