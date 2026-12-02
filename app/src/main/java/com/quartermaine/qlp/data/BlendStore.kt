package com.quartermaine.qlp.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * A coffee name/origin/blend. [name] may contain '\n' line breaks chosen by the admin.
 * [sizePt] is a font size chosen by the admin; null means "size automatically".
 */
data class Blend(val id: String, val name: String, val sizePt: Float? = null) {
    /** Name on one line, for lists. */
    val display: String get() = name.replace('\n', ' ')
}

/** The editable list of coffee blends, saved as JSON in the app's private storage. */
class BlendStore(context: Context) {
    private val file = File(context.filesDir, "blends_coffee.json")
    private val _blends = MutableStateFlow(load())
    val blends: StateFlow<List<Blend>> = _blends.asStateFlow()

    private fun load(): List<Blend> {
        if (!file.exists()) return listOf(Blend(newId(), "Arabian\nMoka-Java"))
        return try {
            val arr = JSONArray(file.readText())
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                val size = if (o.has("size") && !o.isNull("size")) o.getDouble("size").toFloat() else null
                Blend(o.getString("id"), o.getString("name"), size)
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun save(list: List<Blend>) {
        val arr = JSONArray()
        list.forEach { b ->
            val o = JSONObject().put("id", b.id).put("name", b.name)
            if (b.sizePt != null) o.put("size", b.sizePt.toDouble())
            arr.put(o)
        }
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(arr.toString(2))
        tmp.renameTo(file)
        _blends.value = list
    }

    private fun newId() = UUID.randomUUID().toString()

    fun add(name: String, sizePt: Float?) = save(_blends.value + Blend(newId(), name, sizePt))

    fun update(id: String, name: String, sizePt: Float?) =
        save(_blends.value.map { if (it.id == id) it.copy(name = name, sizePt = sizePt) else it })

    fun delete(id: String) = save(_blends.value.filterNot { it.id == id })

    fun move(id: String, delta: Int) {
        val list = _blends.value.toMutableList()
        val i = list.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j < 0 || j >= list.size) return
        val item = list.removeAt(i)
        list.add(j, item)
        save(list)
    }

    fun sortAlphabetically() = save(_blends.value.sortedBy { it.display.lowercase() })

    fun replaceAll(entries: List<CsvEntry>) = save(entries.map { Blend(newId(), it.name, it.sizePt) })

    fun appendAll(entries: List<CsvEntry>) = save(_blends.value + entries.map { Blend(newId(), it.name, it.sizePt) })
}
