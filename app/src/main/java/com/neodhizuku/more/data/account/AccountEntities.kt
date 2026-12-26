package com.neodhizuku.more.data.account

data class AccountUserEntity(val id: Int, val name: String?)

data class AccountEntryEntity(val userId: Int, val type: String, val name: String)

data class AuthenticatorEntity(
    val userId: Int,
    val type: String,
    val packageName: String
)
