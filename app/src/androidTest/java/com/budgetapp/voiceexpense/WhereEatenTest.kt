package com.budgetapp.voiceexpense

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.budgetapp.voiceexpense.data.AppDatabase
import com.budgetapp.voiceexpense.data.Category
import com.budgetapp.voiceexpense.data.Expense
import com.budgetapp.voiceexpense.domain.LatLng
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Meals are often logged later, somewhere else. Only ones logged where they were eaten keep a place. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class WhereEatenTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val zone = ZoneId.of("Asia/Singapore")
    private val today = LocalDate.of(2026, 11, 4)
    private val lunchTime = LocalTime.of(12, 30)
    private val dinnerTime = LocalTime.of(19, 45)
    private val here = LatLng(1.2840, 103.8514)
    private val app get() = ApplicationProvider.getApplicationContext<VoiceExpenseApp>()

    private lateinit var database: AppDatabase
    private var scenario: ActivityScenario<MainActivity>? = null

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).build()
    }

    @After
    fun tearDown() {
        scenario?.close()
        app.containerOverride = null
        database.close()
    }

    private fun launchAt(time: LocalTime, locationAllowed: Boolean = true) {
        app.containerOverride = AppContainer(
            database = database,
            themeSettings = testThemeSettings(app),
            placesKey = testPlacesKey(app),
            clock = Clock.fixed(LocalDateTime.of(today, time).atZone(zone).toInstant(), zone),
            createVoiceRecognizer = { FakeVoiceRecognizer() },
            locationSource = FakeLocationSource(here.takeIf { locationAllowed }, locationAllowed),
        )
        scenario = ActivityScenario.launch(MainActivity::class.java)
        waitFor("This week")
    }

    private fun waitFor(text: String) {
        compose.waitUntilAtLeastOneExists(hasText(text), 5_000)
    }

    private fun startAnExpense() {
        compose.onNodeWithContentDescription("Add expense").performClick()
        waitFor("Amount")
        compose.onNodeWithText("Amount").performTextInput("5.50")
    }

    private fun openSavedDinner() {
        runBlocking {
            database.expenseDao().insert(
                Expense(
                    timestamp = LocalDateTime.of(today, dinnerTime).atZone(zone).toInstant(),
                    amountCents = 900,
                    category = Category.DINNER,
                    note = "Laksa",
                    latitude = here.latitude,
                    longitude = here.longitude,
                ),
            )
        }
        waitFor("$9.00")
        compose.onNodeWithText("Dinner").performClick()
        waitFor("Edit expense")
    }

    private fun ateHere(): SemanticsNodeInteraction = compose.onNode(isToggleable() and hasText("I ate here"))

    private fun placeSaved(): SemanticsNodeInteraction = compose.onNode(isToggleable() and hasText("Place saved"))

    private fun setHour(shown: String, hour: String) {
        compose.onNodeWithText(shown).performScrollTo().performClick()
        waitFor("OK")
        compose.onAllNodes(hasSetTextAction() and hasAnyAncestor(isDialog())).onFirst().performTextReplacement(hour)
        compose.onNodeWithText("OK").performClick()
    }

    /** The place is written just after the expense, so give a wrong one time to turn up. */
    private fun saveAndGetExpense(): Expense {
        // Save may still be sliding up with the keyboard, so a tap by position can miss it.
        compose.onNodeWithText("Save").performSemanticsAction(SemanticsActions.OnClick)
        waitFor("This week")
        Thread.sleep(500)
        return runBlocking { database.expenseDao().observeAll().first().single() }
    }

    private fun assertHere(expense: Expense) {
        assertEquals(here, LatLng(expense.latitude ?: 0.0, expense.longitude ?: 0.0))
    }

    private fun assertNoPlace(expense: Expense) {
        assertNull(expense.latitude)
        assertNull(expense.longitude)
    }

    @Test
    fun aMealLoggedAtItsUsualTimeKeepsThePlace() {
        launchAt(dinnerTime)
        startAnExpense()
        ateHere().assertIsOn()
        assertHere(saveAndGetExpense())
    }

    @Test
    fun lunchLoggedAtDinnerTimeHasNoPlace() {
        launchAt(dinnerTime)
        startAnExpense()
        compose.onNodeWithText("Lunch").performClick()
        ateHere().assertIsOff()
        assertNoPlace(saveAndGetExpense())
    }

    @Test
    fun movingTheTimeBackDropsThePlace() {
        launchAt(dinnerTime)
        startAnExpense()
        setHour("7:45 PM", "6")
        waitFor("6:45 PM")
        ateHere().assertIsOff()
        assertNoPlace(saveAndGetExpense())
    }

    @Test
    fun theSwitchOverrulesTheGuessEitherWay() {
        launchAt(dinnerTime)
        startAnExpense()
        compose.onNodeWithText("Lunch").performClick()
        ateHere().performClick()
        ateHere().assertIsOn()
        assertHere(saveAndGetExpense())
    }

    @Test
    fun turningTheSwitchOffSavesNoPlace() {
        launchAt(lunchTime)
        startAnExpense()
        ateHere().performClick()
        ateHere().assertIsOff()
        assertNoPlace(saveAndGetExpense())
    }

    @Test
    fun onlyMealsHavePlaces() {
        launchAt(lunchTime)
        startAnExpense()
        compose.onNodeWithText("Groceries").performClick()
        ateHere().assertDoesNotExist()
        assertNoPlace(saveAndGetExpense())
    }

    @Test
    fun withoutLocationPermissionThereIsNoSwitch() {
        launchAt(lunchTime, locationAllowed = false)
        startAnExpense()
        ateHere().assertDoesNotExist()
    }

    @Test
    fun editingTheAmountKeepsTheSavedPlace() {
        launchAt(dinnerTime)
        openSavedDinner()
        placeSaved().assertIsOn()
        compose.onNodeWithText("Amount").performTextReplacement("8")
        val saved = saveAndGetExpense()
        assertEquals(800L, saved.amountCents)
        assertHere(saved)
    }

    @Test
    fun aWrongSavedPlaceCanBeForgotten() {
        launchAt(dinnerTime)
        openSavedDinner()
        placeSaved().performClick()
        assertNoPlace(saveAndGetExpense())
    }

    @Test
    fun movingASavedMealsTimeForgetsItsPlace() {
        launchAt(dinnerTime)
        openSavedDinner()
        setHour("7:45 PM", "1")
        waitFor("1:45 PM")
        placeSaved().assertIsOff()
        assertNoPlace(saveAndGetExpense())
    }
}
