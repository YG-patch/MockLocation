package com.wubage.mocklocation.data

import android.content.Context
import androidx.core.content.edit
import com.wubage.mocklocation.model.Favorite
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
        val favorite = Favorite(
            id = System.currentTimeMillis(),
            name = name.trim().ifBlank { "位置 ${load().size + 1}" },
            latitude = latitude,
            longitude = longitude
        )
        saveAll(load() + favorite)
        return favorite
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
