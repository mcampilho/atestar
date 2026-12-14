package pt.mcampilho.atestar.i18n

/** Central list of supported UI languages. Add a language here, in locales_config.xml and values-<code>/. */
data class Language(val tag: String, val resFolder: String, val displayName: String)

object Languages {
    val ALL = listOf(
        Language("en", "values", "English"),
        Language("pt-PT", "values-pt", "Português"),
        Language("es", "values-es", "Español"),
    )
}
