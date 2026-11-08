package off.kys.backtalk.plugin.engine

import off.kys.backtalk.plugin.model.PluginError

sealed interface PluginResult<out T> {
    data class Success<T>(val value: T) : PluginResult<T>

    data class Failure(val error: PluginError) : PluginResult<Nothing>

    fun toResult(): Result<T> = when (this) {
        is Success -> Result.success(value)
        is Failure -> Result.failure(PluginFailure(error))
    }

    val errorOrNull: PluginError?
        get() = (this as? Failure)?.error
}

/** Lets callers distinguish a plugin problem from an unexpected one. */
class PluginFailure(val error: PluginError) : Exception(error.toString())

fun <T, R> PluginResult<T>.map(transform: (T) -> R): PluginResult<R> = when (this) {
    is PluginResult.Success -> PluginResult.Success(transform(value))
    is PluginResult.Failure -> this
}

inline fun <T> pluginResultOf(pluginId: String, block: () -> T): PluginResult<T> =
    try {
        PluginResult.Success(block())
    } catch (failure: PluginFailure) {
        PluginResult.Failure(failure.error)
    } catch (error: org.luaj.vm2.LuaError) {
        PluginResult.Failure(error.toPluginError(pluginId))
    }

fun org.luaj.vm2.LuaError.toPluginError(pluginId: String): PluginError {
    val text = message.orEmpty()
    return if (text.contains(OUT_OF_BUDGET)) {
        PluginError.OutOfBudget(pluginId)
    } else {
        PluginError.ScriptFailed(pluginId, text.ifEmpty { toString() })
    }
}

const val OUT_OF_BUDGET = "plugin out of budget"
