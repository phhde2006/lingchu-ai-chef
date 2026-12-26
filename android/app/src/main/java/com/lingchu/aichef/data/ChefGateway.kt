package com.lingchu.aichef.data

import kotlinx.coroutines.flow.Flow

interface ChefGateway {
    suspend fun checkHealth(): Result<HealthInfo>
    suspend fun recognizeIngredients(jpegBytes: ByteArray): Result<List<RecognizedItem>>
    suspend fun recommendRecipes(
        ingredients: List<IngredientInput>,
        profile: UserProfile,
        comboMode: MealComboMode = MealComboMode.SINGLE,
        excludeTitles: List<String> = emptyList(),
        tasteSummary: TastePreferenceSummary? = null,
        customNote: String = ""
    ): Result<List<Recipe>>
    suspend fun suggestDishes(search: DishSearchRequest): List<DishIdea>
    suspend fun generateDishes(request: DishGenerationRequest): List<Recipe>
    fun streamChefAsk(request: ChefAskRequest): Flow<StreamEvent>
}
