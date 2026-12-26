package app.mymultiverse.ammo.presentation.components

import androidx.compose.runtime.Composable
import ammo.composeapp.generated.resources.Res
import ammo.composeapp.generated.resources.nutrition_category_bakery
import ammo.composeapp.generated.resources.nutrition_category_dairy_eggs
import ammo.composeapp.generated.resources.nutrition_category_drinks
import ammo.composeapp.generated.resources.nutrition_category_frozen
import ammo.composeapp.generated.resources.nutrition_category_household
import ammo.composeapp.generated.resources.nutrition_category_meat_fish
import ammo.composeapp.generated.resources.nutrition_category_other
import ammo.composeapp.generated.resources.nutrition_category_pantry
import ammo.composeapp.generated.resources.nutrition_category_produce
import app.mymultiverse.ammo.domain.model.nutrition.GroceryCategory
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Returns the display string resource for a [GroceryCategory]. */
fun groceryCategoryResource(category: GroceryCategory): StringResource = when (category) {
    GroceryCategory.PRODUCE -> Res.string.nutrition_category_produce
    GroceryCategory.MEAT_FISH -> Res.string.nutrition_category_meat_fish
    GroceryCategory.DAIRY_EGGS -> Res.string.nutrition_category_dairy_eggs
    GroceryCategory.BAKERY -> Res.string.nutrition_category_bakery
    GroceryCategory.PANTRY -> Res.string.nutrition_category_pantry
    GroceryCategory.FROZEN -> Res.string.nutrition_category_frozen
    GroceryCategory.DRINKS -> Res.string.nutrition_category_drinks
    GroceryCategory.HOUSEHOLD -> Res.string.nutrition_category_household
    GroceryCategory.OTHER -> Res.string.nutrition_category_other
}

/** Returns the localized display string for a [GroceryCategory]. */
@Composable
fun groceryCategoryLabel(category: GroceryCategory): String =
    stringResource(groceryCategoryResource(category))