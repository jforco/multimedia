package com.frc.multimedia.connection

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** El teléfono remoto vinculado a este presentador. */
data class TrustedRemote(val address: String, val name: String)

/** Qué hace el presentador con un remoto que acaba de saludar. */
enum class RemoteDecision { ACCEPT, TRUST_NEW, REJECT }

/**
 * Regla de confianza «al primer uso»: el primer remoto que conecta queda
 * vinculado; después, el presentador solo acepta a ese. Sin dirección (la
 * prueba de bucle local) no hay nada que comparar y se acepta.
 */
fun decideRemote(trustedAddress: String?, peerAddress: String?): RemoteDecision = when {
    peerAddress == null -> RemoteDecision.ACCEPT
    trustedAddress == null -> RemoteDecision.TRUST_NEW
    trustedAddress.equals(peerAddress, ignoreCase = true) -> RemoteDecision.ACCEPT
    else -> RemoteDecision.REJECT
}

/**
 * Guarda el remoto vinculado. Usa SharedPreferences porque la decisión se
 * toma en el hilo que lee del enlace y no debe esperar a DataStore.
 */
class TrustedRemoteStore(private val prefs: SharedPreferences) {
    constructor(context: Context) : this(context.getSharedPreferences("adoro_trust", Context.MODE_PRIVATE))

    private val _remote = MutableStateFlow(load())
    val remote: StateFlow<TrustedRemote?> = _remote.asStateFlow()

    private fun load(): TrustedRemote? {
        val address = prefs.getString(KEY_ADDRESS, null)?.takeIf { it.isNotBlank() } ?: return null
        return TrustedRemote(address, prefs.getString(KEY_NAME, null) ?: "teléfono")
    }

    fun trust(address: String, name: String?) {
        val value = TrustedRemote(address, name?.takeIf { it.isNotBlank() } ?: "teléfono")
        prefs.edit().putString(KEY_ADDRESS, value.address).putString(KEY_NAME, value.name).apply()
        _remote.value = value
    }

    fun forget() {
        prefs.edit().remove(KEY_ADDRESS).remove(KEY_NAME).apply()
        _remote.value = null
    }

    private companion object {
        const val KEY_ADDRESS = "address"
        const val KEY_NAME = "name"
    }
}
