package com.personal.voidlauncher.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class HomeFolder(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val packages: List<String>,
)

object HomeFolderCodec {
    fun encode(folders: List<HomeFolder>): String {
        val arr = JSONArray()
        for (folder in folders) {
            val obj = JSONObject()
            obj.put("id", folder.id)
            obj.put("name", folder.name)
            val pkgs = JSONArray()
            folder.packages.forEach { pkgs.put(it) }
            obj.put("packages", pkgs)
            arr.put(obj)
        }
        return arr.toString()
    }

    fun decode(raw: String?): List<HomeFolder> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val pkgsArr = obj.optJSONArray("packages") ?: JSONArray()
                    val pkgs = buildList {
                        for (j in 0 until pkgsArr.length()) {
                            val p = pkgsArr.optString(j)
                            if (p.isNotBlank()) add(p)
                        }
                    }
                    add(
                        HomeFolder(
                            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            name = obj.optString("name").ifBlank { "Group" },
                            packages = pkgs,
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
