package com.example.core.accounts

import com.example.data.local.AccountEntity
import com.example.data.model.OfflineUuidGenerator

/**
 * Interfaz desacoplada para proveedores de sesión.
 * Permite mantener cuentas locales offline como flujo principal inmediato
 * y agregar en el futuro otros proveedores sin acoplar la lógica de lanzamiento.
 */
interface AccountProvider {
    val providerId: String
    val displayName: String

    fun buildLaunchAuthArguments(account: AccountEntity, minecraftVersion: String): List<String>
    fun validateUsername(username: String): String?
}

class LocalOfflineAccountProvider : AccountProvider {
    override val providerId: String = "local_offline"
    override val displayName: String = "Cuenta local (Offline)"

    override fun validateUsername(username: String): String? {
        val trimmed = username.trim()
        return if (!OfflineUuidGenerator.isValidUsername(trimmed)) {
            "El usuario debe tener entre 3 y 16 caracteres (letras, números o _)."
        } else {
            null
        }
    }

    fun createAccount(username: String, avatarUri: String? = null): AccountEntity {
        val clean = username.trim()
        require(OfflineUuidGenerator.isValidUsername(clean)) {
            "Nombre de usuario inválido: $clean"
        }
        return AccountEntity(
            username = clean,
            uuidOffline = OfflineUuidGenerator.generate(clean),
            avatarUri = avatarUri,
            accountType = providerId
        )
    }

    override fun buildLaunchAuthArguments(
        account: AccountEntity,
        minecraftVersion: String
    ): List<String> {
        // Las versiones 1.16+ siguen aceptando --userType legacy en modo offline;
        // para versiones muy antiguas (<= 1.6) solo cambian flags de compatibilidad.
        val userType = "legacy"
        return listOf(
            "--username", account.username,
            "--uuid", account.uuidOffline,
            "--accessToken", "0",
            "--userType", userType
        )
    }
}
