package off.kys.backtalk.presentation.screen.viewmode.components

import off.kys.backtalk.plugin.model.OpenTarget

/**
 * The only things a button can ask the app to do, bundled so the renderer can hand one object down a
 * whole node tree instead of rebuilding a lambda for every interactive node. A plugin never reaches any
 * of this directly; it picks a verb and an id, and the host decides what the verb means.
 *
 * [pluginId] travels with it because a document may name a vector its own package ships: the renderer
 * resolves that name against the plugin that produced the document, never against a package it guesses at.
 */
internal class DocumentActions(
    val pluginId: String,
    val open: (OpenTarget) -> Unit,
    val copy: (String) -> Unit,
    val share: (String) -> Unit,
    val scrollTo: (String) -> Unit
)
