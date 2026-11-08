package off.kys.backtalk.plugin.api

import off.kys.backtalk.common.Constants
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue
import org.luaj.vm2.lib.ZeroArgFunction
import java.util.Locale

/** The `host` global: environment facts a plugin may need, with no capability to act on them. */
class HostLib(private val limits: ApiLimits) {

    val table: LuaTable = LuaTable().apply {
        set("now", object : ZeroArgFunction() {
            override fun call(): LuaValue = LuaValue.valueOf(System.currentTimeMillis().toDouble())
        })
        set("locale", object : ZeroArgFunction() {
            override fun call(): LuaValue = LuaValue.valueOf(Locale.getDefault().language)
        })
        set("timeGap", object : ZeroArgFunction() {
            override fun call(): LuaValue =
                LuaValue.valueOf(Constants.TIME_GAP_FOR_HEADER.toDouble())
        })
        set("maxText", object : ZeroArgFunction() {
            override fun call(): LuaValue = LuaValue.valueOf(limits.maxTextLength)
        })
        set("maxNodes", object : ZeroArgFunction() {
            override fun call(): LuaValue = LuaValue.valueOf(limits.maxNodes)
        })
    }
}
