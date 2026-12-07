package com.abhi.grabber

import android.content.Context
import com.chaquo.python.Python
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Python calls these while an engine is running. */
interface EngineCallback {
    fun log(msg: String)
    fun progress(percent: Int)
    fun engine(name: String, state: String)
}

class Engine(private val context: Context) {
    private val module get() = Python.getInstance().getModule("engine")

    fun init() {
        module.callAttr("init", File(context.filesDir, "engines").absolutePath)
    }

    fun versions(): Map<String, String> {
        val o = JSONObject(module.callAttr("versions").toString())
        return o.keys().asSequence().associateWith { o.getString(it) }
    }

    fun update(pkg: String, cb: EngineCallback): JSONObject =
        JSONObject(module.callAttr("update", pkg, cb).toString())

    fun download(
        url: String,
        outDir: String,
        order: List<String>,
        cookies: String,
        cobaltUrl: String,
        cb: EngineCallback,
    ): JSONObject = JSONObject(
        module.callAttr(
            "download", url, outDir, JSONArray(order).toString(), cookies, cobaltUrl, cb
        ).toString()
    )
}
