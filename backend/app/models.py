from typing import Literal

from pydantic import BaseModel, ConfigDict, Field, field_validator


class ContractModel(BaseModel):
    model_config = ConfigDict(extra="forbid", strict=True, hide_input_in_errors=True)


class ErrorDetail(ContractModel):
    code: str
    message: str
    retryable: bool


class ErrorResponse(ContractModel):
    error: ErrorDetail
    request_id: str


class HealthResponse(ContractModel):
    status: Literal["ok", "ready"]
    service: Literal["lingchu-backend"]
    model: str
    reasoning_effort: str


class RecognizedIngredient(ContractModel):
    name: str
    category: str
    needs_review: bool


class RecognitionResult(ContractModel):
    items: list[RecognizedIngredient]


class RecognizeResponse(RecognitionResult):
    request_id: str


class UserProfile(ContractModel):
    allergens: list[str] = Field(default_factory=list, max_length=50)
    excluded_foods: list[str] = Field(default_factory=list, max_length=50)
    spice_level: str = Field(min_length=1, max_length=20)
    cuisines: list[str] = Field(default_factory=list, max_length=20)
    goals: list[str] = Field(default_factory=list, max_length=20)
    equipment: list[str] = Field(default_factory=list, max_length=20)
    max_minutes: int = Field(ge=1, le=240)


class Ingredient(ContractModel):
    name: str = Field(min_length=1, max_length=60)
    amount: str | None = Field(default=None, max_length=40)

    @field_validator("name")
    @classmethod
    def strip_and_check_name(cls, v: str) -> str:
        clean = v.strip()
        if not clean:
            raise ValueError("食材名称不能为空")
        return clean


class RecommendRequest(ContractModel):
    ingredients: list[Ingredient] = Field(min_length=1, max_length=40)
    profile: UserProfile
    combo_mode: str | None = Field(default=None, max_length=30)
    exclude_titles: list[str] = Field(default_factory=list, max_length=20)
    taste_preferences: list[str] = Field(default_factory=list, max_length=20)
    custom_note: str | None = Field(default=None, max_length=120)


class DishSearchRequest(ContractModel):
    query: str = Field(min_length=1, max_length=80)
    ingredients: list[Ingredient] = Field(default_factory=list, max_length=40)
    profile: UserProfile
    taste_preferences: list[str] = Field(default_factory=list, max_length=20)

    @field_validator("query")
    @classmethod
    def nonblank_query(cls, value: str) -> str:
        if not value.strip():
            raise ValueError("搜索词不能为空")
        return value.strip()


class DishIdea(ContractModel):
    title: str = Field(min_length=1, max_length=40)
    main: str = Field(min_length=1, max_length=24)
    method: str = Field(min_length=1, max_length=40)
    reason: str = Field(min_length=1, max_length=100)


class DishIdeas(ContractModel):
    ideas: list[DishIdea] = Field(max_length=5)


class DishIdeasResponse(DishIdeas):
    request_id: str


class DishGenerationRequest(ContractModel):
    search: DishSearchRequest
    ideas: list[DishIdea] = Field(min_length=1, max_length=3)


class Substitution(ContractModel):
    missing: str
    substitute: str
    note: str


class RecipeStep(ContractModel):
    id: int
    title: str
    heat: str = ""
    instruction: str
    tip: str = ""
    timer_seconds: int | None = None


class Recipe(ContractModel):
    id: str
    title: str
    summary: str
    cook_minutes: int
    difficulty: str
    equipment_used: list[str]
    calories_kcal: int
    match_percent: int
    matched_ingredients: list[str]
    missing_ingredients: list[str]
    substitutions: list[Substitution]
    steps: list[RecipeStep]
    rag_source: str = ""
    preference_match: str = ""


class RecommendationResult(ContractModel):
    recipes: list[Recipe]


class SearchRecipes(RecommendationResult):
    """A search batch can be salvaged one recipe at a time."""


class RecommendResponse(ContractModel):
    recipes: list[Recipe] = Field(max_length=3)
    notice: str = ""
    request_id: str


class HistoryMessage(ContractModel):
    role: Literal["user", "assistant"]
    content: str = Field(min_length=1, max_length=4000)


class ChefAskRequest(ContractModel):
    question: str = Field(min_length=1, max_length=1000)
    recipe: Recipe | None = None
    step_id: int | None = None
    history: list[HistoryMessage] = Field(default_factory=list, max_length=16)
    profile: UserProfile | None = None

    @field_validator("question")
    @classmethod
    def strip_and_check_question(cls, v: str) -> str:
        clean = v.strip()
        if not clean:
            raise ValueError("提问内容不能为空")
        return clean


class ChefAskResponse(ContractModel):
    answer: str
    request_id: str
