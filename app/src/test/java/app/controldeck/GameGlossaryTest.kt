package app.controldeck

import app.controldeck.model.Contract
import app.controldeck.model.DeckState
import app.controldeck.model.LinkPhase
import app.controldeck.model.Pilot
import app.controldeck.model.Ship
import app.controldeck.model.Weapon
import app.controldeck.model.Weapons
import app.controldeck.model.Vital
import app.controldeck.text.GameGlossary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GameGlossaryTest {
    private val english = """
        # English reference
        item_NameQDrive = Quantum Drive
        item_NameShield = Shield Generator
        item_NameShieldA = SHIELD GENERATOR
        item_TypeShield = Shield Generator
        item_NamePower = Power Plant
        item_NameHull = Hull
        item_NameCannon = Panther
        item_NamePrice = Price
        item_NamePrice2 = Price
        item_NameStory = Story with {0} and \n lines
        item_NameShared = Shared word
        item_NameShared2 = Shared word
        Stanton1_Lorville = Lorville
        item_NameOnlyEnglish = Only English
    """.trimIndent()

    private val russian = """
        # Russian community localization
        item_NameQDrive = Квантовый двигатель
        item_NameShield = Генератор щита
        item_NameShieldA = ГЕНЕРАТОР ЩИТА
        item_TypeShield = ГЕНЕРАТОРЫ ЩИТА
        item_NamePower = Энергоустановка
        item_NameHull = Корпус
        item_NameCannon = Panther
        item_NamePrice = Цена
        item_NamePrice2 = Стоимость
        item_NameStory = История с {0} и \n строками
        item_NameShared = Общее слово
        item_NameShared2 = Другое слово
        Stanton1_Lorville = Lorville
        item_NameOnlyEnglish = Only English
    """.trimIndent()

    private val glossary = GameGlossary.parse(english, russian)

    @Test fun translatesOnlyUnambiguousTranslatedValues() {
        assertEquals("Квантовый двигатель", glossary.translate("Quantum Drive"))
        assertEquals("Квантовый двигатель", glossary.translate("  quantum   drive "))
        assertEquals("Генератор щита", glossary.translate("Shield Generator"))
        assertEquals("Корпус", glossary.translate("Hull"))
        // Price maps to two different Russian words -> do not guess.
        assertEquals("Price", glossary.translate("Price"))
        // Story/template and values identical to English are not dictionary entries.
        assertTrue(glossary.translate("Story with {0} and \\n lines") == "Story with {0} and \\n lines")
        assertEquals("Lorville", glossary.translate("Lorville"))
        assertEquals("Unknown name", glossary.translate("Unknown name"))
        assertEquals("Panther", glossary.translate("Panther"))
    }

    @Test fun localizesDisplayNamesButKeepsIdsAndPlayerName() {
        val ship = Ship(name = "Quantum Drive", className = "Quantum Drive", manufacturer = "Hull")
        val pilot = Pilot(
            name = "Quantum Drive", situation = app.controldeck.model.Situation.Piloting, seat = "Hull",
            credits = 0, crimeStat = 0, location = listOf("Unknown", "Lorville"),
            jurisdiction = "Hull", armistice = false,
            health = Vital(1f, 1f), oxygen = Vital(1f, 1f), hunger = Vital(1f, 1f), thirst = Vital(1f, 1f),
            bodyTemperature = Vital(1f, 1f), heartRate = 0f, gravity = 1f, pressure = 1f,
            outsideTemperature = 0f, radiation = 0f, breathable = true,
            contract = Contract(title = "Power Plant", giver = "Hull", objective = "Quantum Drive", done = 0, total = 1, endsAtMillis = null),
        )
        val weapons = Weapons("Quantum Drive", listOf(Weapon("Power Plant", true, true, true)), null, null, false, false)
        val state = DeckState(link = LinkPhase.Live, ship = ship, pilot = pilot, weapons = weapons)

        val out = glossary.localize(state)
        assertEquals("Квантовый двигатель", out.ship?.name)
        assertEquals("Quantum Drive", out.ship?.className)
        assertEquals("Корпус", out.ship?.manufacturer)
        assertEquals("Quantum Drive", out.pilot?.name)
        assertEquals("Корпус", out.pilot?.seat)
        assertEquals(listOf("Unknown", "Lorville"), out.pilot?.location)
        assertEquals("Корпус", out.pilot?.jurisdiction)
        assertEquals("Энергоустановка", out.pilot?.contract?.title)
        assertEquals("Корпус", out.pilot?.contract?.giver)
        assertEquals("Квантовый двигатель", out.pilot?.contract?.objective)
        assertEquals("Квантовый двигатель", out.weapons?.group)
        assertEquals("Энергоустановка", out.weapons?.list?.firstOrNull()?.name)
    }

    @Test fun emptyOrMismatchedFilesLeaveTextUntouched() {
        assertEquals("Quantum Drive", GameGlossary.parse(null, russian).translate("Quantum Drive"))
        assertEquals("Quantum Drive", GameGlossary.parse(english, "").translate("Quantum Drive"))
        val other = "item_NameAnotherKey = Anderer Text"
        assertEquals("Quantum Drive", GameGlossary.parse(english, other).translate("Quantum Drive"))
        // A file identical to English is not a localization.
        assertEquals("Quantum Drive", GameGlossary.parse(english, english).translate("Quantum Drive"))
    }
}
