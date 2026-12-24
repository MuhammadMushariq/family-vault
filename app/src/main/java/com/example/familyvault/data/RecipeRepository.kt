package com.example.familyvault.data

import android.content.Context
import android.net.Uri
import com.example.familyvault.core.network.ApiService
import com.example.familyvault.core.network.IngredientDto
import com.example.familyvault.core.network.RecipeDto
import com.example.familyvault.core.network.RecipeList
import com.example.familyvault.core.network.apiCall
import com.example.familyvault.core.util.photoPart
import com.example.familyvault.core.util.textPart
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/** Recipe categories, with the words shown in the app. */
enum class RecipeCategory(val label: String) {
    MAIN("Main dishes"),
    RICE("Rice"),
    BREADS_BREAKFAST("Breads & breakfast"),
    DESSERTS("Desserts & sweets"),
    SNACKS("Snacks"),
    DRINKS("Drinks"),
    FESTIVE("Eid & festive"),
    OTHER("Other");

    companion object {
        fun from(api: String?) = entries.firstOrNull { it.name == api }
    }
}

/** What the Add/Edit Recipe form sends. Blank ingredient and step rows are dropped by the server. */
data class RecipeInput(
    val title: String,
    val description: String,
    val category: RecipeCategory?,
    val contributorProfileId: String?,
    val origin: String,
    val prepMinutes: Int?,
    val cookMinutes: Int?,
    val servings: Int?,
    val notes: String,
    val ingredients: List<IngredientDto>,
    val steps: List<String>,
    val visibility: Visibility,
    val allowedUserIds: List<String>,
    /** A newly picked photo, or null to keep the current one. */
    val photo: Uri?,
    val removePhoto: Boolean = false,
)

/** Which shelf of the recipe book is shown. */
sealed interface RecipeFilter {
    data object All : RecipeFilter
    data object Saved : RecipeFilter
    data class Category(val category: RecipeCategory) : RecipeFilter
}

@Singleton
class RecipeRepository @Inject constructor(
    private val api: ApiService,
    private val families: FamilyRepository,
    private val json: Json,
    @ApplicationContext private val context: Context,
) {
    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** Emits after a recipe is added, edited, deleted, saved or unsaved. */
    val changes: SharedFlow<Unit> = _changes

    suspend fun list(filter: RecipeFilter, query: String?): Result<RecipeList> = apiCall {
        api.recipes(
            families.requireFamilyId(),
            category = (filter as? RecipeFilter.Category)?.category?.name,
            saved = if (filter == RecipeFilter.Saved) true else null,
            query = query?.trim()?.takeIf { it.isNotEmpty() },
        )
    }

    suspend fun get(id: String): Result<RecipeDto> = apiCall { api.recipe(id) }

    suspend fun create(input: RecipeInput, onProgress: (Float) -> Unit): Result<RecipeDto> = apiCall {
        api.createRecipe(families.requireFamilyId(), fields(input), input.photo?.let { photoPart(context.contentResolver, it, "photo", onProgress) })
    }.onSuccess { _changes.tryEmit(Unit) }

    suspend fun update(id: String, input: RecipeInput, onProgress: (Float) -> Unit): Result<RecipeDto> = apiCall {
        api.updateRecipe(id, fields(input), input.photo?.let { photoPart(context.contentResolver, it, "photo", onProgress) })
    }.onSuccess { _changes.tryEmit(Unit) }

    suspend fun delete(id: String): Result<Unit> = apiCall {
        val res = api.deleteRecipe(id)
        if (!res.isSuccessful) throw retrofit2.HttpException(res)
    }.onSuccess { _changes.tryEmit(Unit) }

    /** "Saved" is personal: it only changes your own list. */
    suspend fun setSaved(id: String, saved: Boolean): Result<Boolean> = apiCall {
        (if (saved) api.saveRecipe(id) else api.unsaveRecipe(id)).isSaved
    }.onSuccess { _changes.tryEmit(Unit) }

    private fun fields(input: RecipeInput) = buildMap {
        put("title", textPart(input.title.trim()))
        put("description", textPart(input.description.trim()))
        put("category", textPart(input.category?.name.orEmpty()))
        put("contributorProfileId", textPart(input.contributorProfileId.orEmpty()))
        put("origin", textPart(input.origin.trim()))
        put("prepMinutes", textPart(input.prepMinutes?.toString().orEmpty()))
        put("cookMinutes", textPart(input.cookMinutes?.toString().orEmpty()))
        put("servings", textPart(input.servings?.toString().orEmpty()))
        put("notes", textPart(input.notes.trim()))
        put("ingredients", textPart(json.encodeToString(input.ingredients.map { IngredientDto(it.quantity?.trim(), it.item.trim()) })))
        put("steps", textPart(json.encodeToString(input.steps.map { it.trim() })))
        put("visibility", textPart(input.visibility.api))
        if (input.visibility == Visibility.SELECTED) put("allowedUserIds", textPart(json.encodeToString(input.allowedUserIds)))
        if (input.removePhoto && input.photo == null) put("removePhoto", textPart("true"))
    }
}

/** "45 min", "1 hr 15 min", or null when no times were given. */
fun formatMinutes(total: Int?): String? {
    if (total == null || total <= 0) return null
    val h = total / 60
    val m = total % 60
    return when {
        h == 0 -> "$m min"
        m == 0 -> "$h hr"
        else -> "$h hr $m min"
    }
}

fun RecipeDto.totalMinutes(): Int? =
    if (prepMinutes == null && cookMinutes == null) null else (prepMinutes ?: 0) + (cookMinutes ?: 0)
