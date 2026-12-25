package de.bauchgefuehl.app

import de.bauchgefuehl.app.data.*
import org.junit.Assert.*
import org.junit.Test

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class FavBrandTest {
    private val toast = Item("Toast", 265.0, 25.0, 4.0)

    @Test fun brandIsSavedAndRestored() {
        val l = Favorites.toggle(emptyList(), toast, emptyList(), "4009249001218", " Harry ")
        assertEquals("Harry", l.single().brand)
        assertEquals(l, Favorites.fromJson(Favorites.toJson(l)))
        assertEquals("", Favorites.fromJson(Favorites.toJson(listOf(Fav(Item("Apfel", 52.0, 150.0))))).single().brand)
    }

    @Test fun searchFindsByBrandInAnyOrder() {
        val favs = listOf(Fav(toast, brand = "Harry"), Fav(Item("Toastbrot Vollkorn", 250.0, 30.0)))
        fun first(q: String) = FoodSearch.rank(q, favs, { it.item.name }, { it.searchExtra }).first().brand
        assertEquals("Harry", first("Harry Toast"))
        assertEquals("Harry", first("Toast Harry"))
        assertEquals("Harry", first("harry"))
    }
}
