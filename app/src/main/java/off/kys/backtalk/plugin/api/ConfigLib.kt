package off.kys.backtalk.plugin.api

import off.kys.backtalk.plugin.model.OptionValue
import off.kys.backtalk.plugin.model.PluginOption
import off.kys.backtalk.plugin.model.PluginSettings
import org.luaj.vm2.LuaError
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue
import org.luaj.vm2.lib.OneArgFunction
import org.luaj.vm2.lib.ZeroArgFunction

/**
 * The `config` global: the answers one plugin's user gave, read as values.
 *
 * Read-only by construction rather than by permission. The Lua side receives a map belonging to exactly one
 * plugin — never the plugin id, never another plugin's keys, and never the store — so a cross-plugin read
 * or a write is not blocked so much as unrepresentable. Every option the plugin declared is present, with
 * its default filled in by [off.kys.backtalk.plugin.registry.PluginOptionStore], so a script never has to
 * work out why an answer is missing.
 */
class ConfigLib(private val limits: ApiLimits) {

    var settings: PluginSettings? = null
        private set

    val table: LuaTable = LuaTable().apply {
        set("boolean", object : OneArgFunction() {
            override fun call(key: LuaValue): LuaValue = fetch(key, PluginOption.KIND_BOOLEAN)
        })
        set("number", object : OneArgFunction() {
            override fun call(key: LuaValue): LuaValue = fetch(key, PluginOption.KIND_NUMBER)
        })
        // A choice answers with the value it was declared with, so `enum` options are read as text.
        set("text", object : OneArgFunction() {
            override fun call(key: LuaValue): LuaValue = fetch(key, PluginOption.KIND_TEXT)
        })
        set("keys", object : ZeroArgFunction() {
            override fun call(): LuaValue = LuaTable.listOf(
                current().values.keys.take(limits.maxListLength)
                    .map(LuaValue::valueOf).toTypedArray()
            )
        })
    }

    fun bind(settings: PluginSettings?) {
        this.settings = settings
    }

    private fun current(): PluginSettings =
        settings ?: throw LuaError("config is not bound to a build")

    /**
     * One answer, asked for in the shape the script expects. A key the plugin never declared is `nil`, so a
     * script written against a newer declaration still runs against an older one; asking a real option for
     * the wrong shape is a bug in the script and says so, because a quiet `nil` would leave the script
     * rendering a value it invented itself.
     */
    private fun fetch(key: LuaValue, asked: String): LuaValue {
        val name = key.checkjstring()
        val answer = current().values[name] ?: return LuaValue.NIL
        val shape = when (answer) {
            is OptionValue.Flag -> PluginOption.KIND_BOOLEAN
            is OptionValue.Number -> PluginOption.KIND_NUMBER
            is OptionValue.Text -> PluginOption.KIND_TEXT
        }
        if (shape != asked) throw LuaError("config: '$name' is a $shape option, not a $asked one")
        return when (answer) {
            is OptionValue.Flag -> LuaValue.valueOf(answer.value)

            // A whole number crosses as an integer, so a script can use it as a count or a line limit
            // without LuaJ refusing to cast a float; only genuinely fractional answers stay floats.
            is OptionValue.Number ->
                if (answer.value % 1.0 == 0.0) LuaValue.valueOf(answer.value.toInt())
                else LuaValue.valueOf(answer.value)

            is OptionValue.Text -> LuaValue.valueOf(answer.value)
        }
    }
}
