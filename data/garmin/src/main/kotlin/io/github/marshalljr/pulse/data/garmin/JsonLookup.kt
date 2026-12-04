package io.github.marshalljr.pulse.data.garmin

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Lecture tolérante du JSON Garmin : les schémas exacts de la Personal API seront confirmés
 * avec de vraies réponses (spike). On essaie d'abord des chemins précis, puis une recherche par nom de clé.
 */
internal object JsonLookup {

    fun at(element: JsonElement?, path: List<String>): JsonElement? {
        var current: JsonElement? = element
        for (segment in path) {
            current = (current as? JsonObject)?.get(segment) ?: return null
        }
        return current?.takeUnless { it is JsonNull }
    }

    fun number(element: JsonElement?): Double? = (element as? JsonPrimitive)?.let { primitive ->
        if (primitive.isString) primitive.content.toDoubleOrNull() else primitive.doubleOrNull
    }

    fun long(element: JsonElement?): Long? = (element as? JsonPrimitive)?.let { primitive ->
        if (primitive.isString) primitive.content.toLongOrNull() else primitive.longOrNull
    }

    fun string(element: JsonElement?): String? = (element as? JsonPrimitive)?.takeIf { it.isString }?.content

    /** Premier nombre trouvé parmi [paths], sinon première clé de [fallbackKeys] trouvée en profondeur. */
    fun firstNumber(root: JsonElement?, paths: List<List<String>>, fallbackKeys: Set<String> = emptySet()): Double? {
        for (path in paths) {
            number(at(root, path))?.let { return it }
        }
        return if (fallbackKeys.isEmpty()) null else findNumber(root, fallbackKeys)
    }

    /** Recherche en profondeur (objets puis tableaux) d'une valeur numérique sous l'une des [keys]. */
    fun findNumber(root: JsonElement?, keys: Set<String>): Double? {
        when (root) {
            is JsonObject -> {
                for (key in keys) {
                    number(root[key])?.let { return it }
                }
                for (child in root.values) {
                    findNumber(child, keys)?.let { return it }
                }
            }
            is JsonArray -> for (child in root) {
                findNumber(child, keys)?.let { return it }
            }
            else -> Unit
        }
        return null
    }

    /** Liste d'objets : la racine si c'est un tableau, sinon le premier tableau trouvé sous [containerKeys]. */
    fun objects(root: JsonElement?, containerKeys: List<String> = listOf("data", "values", "items")): List<JsonObject> {
        return when (root) {
            is JsonArray -> root.filterIsInstance<JsonObject>()
            is JsonObject -> containerKeys.firstNotNullOfOrNull { key -> root[key] as? JsonArray }
                ?.filterIsInstance<JsonObject>()
                ?: listOf(root)
            else -> emptyList()
        }
    }
}
