package off.kys.backtalk.plugin.api

import off.kys.backtalk.common.Constants
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue
import org.luaj.vm2.lib.OneArgFunction
import org.luaj.vm2.lib.ZeroArgFunction
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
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
        set("maxDepth", object : ZeroArgFunction() {
            override fun call(): LuaValue = LuaValue.valueOf(limits.maxDepth)
        })
        set("maxChildren", object : ZeroArgFunction() {
            override fun call(): LuaValue = LuaValue.valueOf(limits.maxChildren)
        })
        set("maxText", object : ZeroArgFunction() {
            override fun call(): LuaValue = LuaValue.valueOf(limits.maxTextLength)
        })
        set("maxButtons", object : ZeroArgFunction() {
            override fun call(): LuaValue = LuaValue.valueOf(limits.maxButtons)
        })
        set("maxItems", object : ZeroArgFunction() {
            override fun call(): LuaValue = LuaValue.valueOf(limits.maxLayoutItems)
        })
        set("maxFlex", object : ZeroArgFunction() {
            override fun call(): LuaValue = LuaValue.valueOf(limits.maxFlex)
        })
        set("maxColumns", object : ZeroArgFunction() {
            override fun call(): LuaValue = LuaValue.valueOf(limits.maxColumns)
        })
        set("maxLines", object : ZeroArgFunction() {
            override fun call(): LuaValue = LuaValue.valueOf(limits.maxLines)
        })
    }

    /**
     * The local day around a timestamp: [from] is its first millisecond in the device zone, [to] the
     * first millisecond of the next day, so `from <= ts < to` picks a day out without a script having
     * to know where the user is.
     */
    private fun dayBounds(timestamp: Long): LuaTable {
        val zone = ZoneId.systemDefault()
        val start = Instant.ofEpochMilli(timestamp).atZone(zone).truncatedTo(ChronoUnit.DAYS)
        return LuaTable().apply {
            set("from", LuaValue.valueOf(start.toInstant().toEpochMilli().toDouble()))
            set("to", LuaValue.valueOf(start.plusDays(1).toInstant().toEpochMilli().toDouble()))
        }
    }
}
