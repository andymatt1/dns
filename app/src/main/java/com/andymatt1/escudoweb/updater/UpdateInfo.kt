package com.andymatt1.escudoweb.updater

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Estructura del archivo remoto `version.json`. */
@Serializable
data class UpdateInfo(
    @SerialName("latestVersion") val latestVersion: String = "",
    @SerialName("latestVersionCode") val latestVersionCode: Int = 0,
    @SerialName("sha256") val sha256: String = "",
    @SerialName("apkUrl") val apkUrl: String = "",
    @SerialName("changelog") val changelog: String = "",
    /**
     * Actualización obligatoria: al abrir la app aparece un diálogo que
     * no se puede cerrar hasta instalar la versión nueva.
     */
    @SerialName("forceUpdate") val forceUpdate: Boolean = false,
    @SerialName("forceMessage") val forceMessage: String = ""
)
