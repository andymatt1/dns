package com.andymatt1.escudoweb

/**
 * Configuración de Supabase para la activación de licencias.
 * La anon key SÍ va en la APK (es pública por diseño); la service_role
 * key jamás debe aparecer aquí ni en GitHub.
 */
object LicenseConfig {
    const val SUPABASE_URL = "https://ahasfuqfjouyggdjgzru.supabase.co"
    const val SUPABASE_ANON_KEY = "sb_publishable_TDFniFikuAukXW4GypxBWg_x8I2BtSy"
}
