package io.github.ygpatch.mocklocation.data

import android.content.Context
import androidx.core.content.edit
import io.github.ygpatch.mocklocation.model.Favorite
import org.json.JSONArray
import org.json.JSONObject

/** 收藏位置的持久化：SharedPreferences + JSON（无需引入 ORM 依赖） */
class FavoritesStore(context: Context) {

    private val sp = context.getSharedPreferences("favorites", Context.MODE_PRIVATE)

    fun load(): List<Favorite> = runCatching {
        val json = sp.getString(KEY, null) ?: return emptyList()
        val array = JSONArray(json)
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            Favorite(
                id = item.optLong("id"),
                name = item.optString("name", "位置"),
                latitude = item.optDouble("lat"),
                longitude = item.optDouble("lng")
            )
        }
    }.getOrDefault(emptyList())

    fun add(name: String, latitude: Double, longitude: Double): Favorite {
        val existing = load()
        val favorite = Favorite(
            id = nextId(existing),
            name = name.trim().ifBlank { "位置 ${existing.size + 1}" },
            latitude = latitude,
            longitude = longitude
        )
        saveAll(existing + favorite)
        return favorite
    }

    /**
     * 生成不会重复的 id。
     * 之前直接用 currentTimeMillis()，同一毫秒内连点两次收藏会拿到相同 id，
     * 之后删一个就把两条一起删掉。这里保证严格大于已有最大值。
     */
    private fun nextId(existing: List<Favorite>): Long {
        val maxExisting = existing.maxOfOrNull { it.id } ?: 0L
        return maxOf(System.currentTimeMillis(), maxExisting + 1)
    }

    fun remove(id: Long) {
        saveAll(load().filterNot { it.id == id })
    }

    private fun saveAll(favorites: List<Favorite>) {
        val array = JSONArray()
        favorites.forEach { favorite ->
            array.put(
                JSONObject()
                    .put("id", favorite.id)
                    .put("name", favorite.name)
                    .put("lat", favorite.latitude)
                    .put("lng", favorite.longitude)
            )
        }
        sp.edit { putString(KEY, array.toString()) }
    }

    private companion object {
        const val KEY = "favorites_json"
    }
}
