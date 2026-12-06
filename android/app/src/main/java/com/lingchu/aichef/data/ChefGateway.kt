package com.lingchu.aichef.data

import kotlinx.coroutines.flow.Flow

interface ChefGateway {
    suspend fun checkHealth(): Result<HealthInfo>
    suspend fun recognizeIngredients(jpegBytes: ByteArray): Result<List<RecognizedItem>>
    suspend fun recommendRecipes(ingredients: List<IngredientInput>, profile: UserProfile): Result<List<Recipe>>
    fun streamChefAsk(request: ChefAskRequest): Flow<StreamEvent>
}
