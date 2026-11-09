package off.kys.backtalk.plugin.api

import off.kys.backtalk.common.Constants
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue
import org.luaj.vm2.lib.OneArgFunction
import org.luaj.vm2.lib.ZeroArgFunction
import java.util.Calendar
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
        set("dayBounds", object : OneArgFunction() {
            override fun call(timestamp: LuaValue): LuaValue = dayBounds(timestamp.checklong())
        })
        set("maxRows", object : ZeroArgFunction() {
            override fun call(): LuaValue = LuaValue.valueOf(limits.maxRows)
        })
        set("maxNodes", object : ZeroArgFunction() {
            override fun call(): LuaValue = LuaValue.valueOf(limits.maxNodes)
        })
        set("maxText", object : ZeroArgFunction() {
            override fun call(): LuaValue = LuaValue.valueOf(limits.maxTextLength)
        })
        set("maxActions", object : ZeroArgFunction() {
            override fun call(): LuaValue = LuaValue.valueOf(limits.maxActionsPerCard)
        })
        set("maxItems", object : ZeroArgFunction() {
            override fun call(): LuaValue = LuaValue.valueOf(limits.maxLayoutItems)
        })
    }

    /**
     * The local day around a timestamp: [from] is its first millisecond in the device zone, [to] the
     * first millisecond of the next day, so `from <= ts < to` picks a day out without a script having
     * to know where the user is.
     */
    private fun dayBounds(timestamp: Long): LuaTable {
        val day = Calendar.getInstance().apply {
            timeInMillis = timestamp
            clear(Calendar.MILLISECOND)
            clear(Calendar.SECOND)
            clear(Calendar.MINUTE)
            clear(Calendar.HOUR_OF_DAY)
        }
        val from = day.timeInMillis
        day.add(Calendar.DAY_OF_MONTH, 1)
        return LuaTable().apply {
            set("from", LuaValue.valueOf(from.toDouble()))
            set("to", LuaValue.valueOf(day.timeInMillis.toDouble()))
        }
    }
}
