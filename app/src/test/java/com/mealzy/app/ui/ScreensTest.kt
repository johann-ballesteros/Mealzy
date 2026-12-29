package com.mealzy.app.ui

import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.NumberPicker
import android.widget.ProgressBar
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatDelegate
import androidx.recyclerview.widget.RecyclerView
import com.mealzy.app.FakeContainer
import com.mealzy.app.R
import com.mealzy.app.TestApp
import com.mealzy.app.data.WeightEntry
import com.mealzy.app.domain.Macros
import com.mealzy.app.meal
import com.mealzy.app.ui.auth.LoginActivity
import com.mealzy.app.ui.auth.RegisterActivity
import com.mealzy.app.ui.common.ThemeMode
import com.mealzy.app.ui.history.HistoryActivity
import com.mealzy.app.ui.home.HomeActivity
import com.mealzy.app.ui.info.AboutActivity
import com.mealzy.app.ui.info.PrivacyActivity
import com.mealzy.app.ui.info.TermsActivity
import com.mealzy.app.ui.onboarding.OnboardingActivity
import com.mealzy.app.ui.planner.PlannerActivity
import com.mealzy.app.ui.profile.EditProfileActivity
import com.mealzy.app.ui.profile.ProfileActivity
import com.mealzy.app.ui.splash.SplashActivity
import com.mealzy.app.ui.weight.WeightActivity
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowToast

/** Opens the real screens on a simulated phone, with fake data, and uses them like a person would. */
@RunWith(RobolectricTestRunner::class)
class ScreensTest {

    private val today = LocalDate.now()
    private val app: FakeContainer = (RuntimeEnvironment.getApplication() as TestApp).container

    private val opened = mutableListOf<ActivityController<*>>()

    @After
    fun closeScreens() = opened.forEach { it.pause().stop().destroy() }

    @After
    fun onlyMealzysOwnMessagesAreUsed() = assertEquals(0, ShadowToast.shownToastCount())

    private inline fun <reified A : Activity> open(intent: Intent? = null): ActivityController<A> =
        Robolectric.buildActivity(A::class.java, intent).setup().also { opened += it; settle() }

    private fun settle(ms: Long = 1000) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun Activity.text(id: Int) = findViewById<TextView>(id).text.toString()
    private fun Activity.click(id: Int) { findViewById<View>(id).performClick(); settle() }
    private fun Activity.next(): String? = shadowOf(this).nextStartedActivity?.component?.className

    private fun View.all(): Sequence<View> = sequence {
        yield(this@all)
        if (this@all is ViewGroup) for (i in 0 until childCount) yieldAll(getChildAt(i).all())
    }

    private fun Activity.shows(text: String) =
        window.decorView.all().any { it is TextView && it.isShown && text in it.text }

    private fun dialogView(id: Int): View = ShadowDialog.getLatestDialog().findViewById(id)

    /** Pictures the screen, with the open dialog on top when [dialog] is given. */
    private fun Activity.savePicture(name: String, dialog: Dialog? = null) {
        val view = window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        view.draw(canvas)
        dialog?.window?.decorView?.let {
            canvas.drawColor(0x99000000.toInt())
            canvas.translate((view.width - it.width) / 2f, (view.height - it.height) / 2f)
            it.draw(canvas)
        }
        val file = File("build/screenshots/$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun addMeals() {
        app.meals.all.value = listOf(
            meal("a", today, 350, "Tapsilog", "Breakfast", consumed = true, macros = Macros(24.5, 31.0, 9.2)),
            meal("b", today, 420, "Chicken adobo with rice", "Lunch"),
            meal("c", today.minusDays(1), 1650, "Pancit canton", "Dinner", consumed = true),
            meal("d", today.minusDays(2), 2100, "Lechon", "Dinner", consumed = true)
        )
    }

    @Test
    fun splashOpensTheRightScreen() {
        assertEquals(HomeActivity::class.java.name, open<SplashActivity>().get().next())

        app.users.profile.value = app.users.profile.value.copy(completed = false)
        assertEquals(OnboardingActivity::class.java.name, open<SplashActivity>().get().next())

        app.auth.signOut()
        assertEquals(LoginActivity::class.java.name, open<SplashActivity>().get().next())
    }

    @Test
    fun splashOffersARetryWhenTheProfileCannotLoad() {
        app.users.readError = IOException("offline")
        val splash = open<SplashActivity>().get()
        assertNull(splash.next())

        app.users.readError = null
        dialogView(R.id.btnDialogConfirm).performClick()
        settle()
        assertEquals(HomeActivity::class.java.name, splash.next())
    }

    @Test
    fun closingTheSplashDoesNotReopenTheApp() {
        val splash = Robolectric.buildActivity(SplashActivity::class.java).setup()
        splash.pause().stop().destroy()
        settle()
        assertNull(splash.get().next())
    }

    @Test
    fun loginOpensHome() {
        app.auth.signOut()
        val login = open<LoginActivity>().get()
        login.savePicture("login")
        login.click(R.id.btnLogin)
        assertTrue(login.shows("Please fill in all fields"))
        login.savePicture("toast_warning")
        login.findViewById<EditText>(R.id.etEmail).setText("ana@example.com")
        login.findViewById<EditText>(R.id.etPassword).setText("secret1")
        login.click(R.id.btnLogin)
        assertEquals(HomeActivity::class.java.name, login.next())
        assertTrue(open<HomeActivity>().get().shows("Welcome back!"))
    }

    @Test
    fun aForgottenPasswordCanBeReset() {
        app.auth.signOut()
        val login = open<LoginActivity>().get()
        login.findViewById<EditText>(R.id.etEmail).setText("ana@example.com")
        login.click(R.id.tvForgotPassword)
        login.savePicture("dialog_reset", ShadowDialog.getLatestDialog())
        dialogView(R.id.btnInputConfirm).performClick()
        settle()
        assertEquals(listOf("ana@example.com"), app.auth.resetEmails)
        assertEquals("Check your email", (dialogView(R.id.tvDialogTitle) as TextView).text)
    }

    @Test
    fun theAccountCanBeDeleted() {
        val profile = open<ProfileActivity>().get()
        profile.click(R.id.btnDeleteAccount)
        (dialogView(R.id.etInput) as EditText).setText("wrong")
        dialogView(R.id.btnInputConfirm).performClick()
        settle()
        assertEquals("That password is incorrect", (dialogView(R.id.tvInputError) as TextView).text)
        profile.savePicture("dialog_delete_account", ShadowDialog.getLatestDialog())
        (dialogView(R.id.etInput) as EditText).setText("secret1")
        dialogView(R.id.btnInputConfirm).performClick()
        settle()
        assertTrue(app.auth.deleted)
        assertEquals(LoginActivity::class.java.name, profile.next())
        assertTrue(open<LoginActivity>().get().shows("Account deleted"))
    }

    @Test
    fun aFailedDeletionIsReportedAfterARotation() {
        val pending = CompletableDeferred<Unit>()
        app.users.beforeDelete = { pending.await() }
        val controller = open<ProfileActivity>()
        controller.get().click(R.id.btnDeleteAccount)
        (dialogView(R.id.etInput) as EditText).setText("secret1")
        dialogView(R.id.btnInputConfirm).performClick()
        controller.recreate()
        settle()
        app.users.writeError = IOException("offline")
        pending.complete(Unit)
        settle()
        assertTrue(controller.get().shows("Account not deleted"))
        assertTrue(!app.auth.deleted)
    }

    @Test
    fun screenReadersHearWhatIsSelected() {
        val planner = open<PlannerActivity>().get()
        planner.click(R.id.btnDinner)
        assertTrue(planner.findViewById<View>(R.id.btnDinner).isSelected)
        assertTrue(!planner.findViewById<View>(R.id.btnBreakfast).isSelected)
        assertTrue(planner.findViewById<View>(R.id.btnLogMeal).isSelected)
        assertTrue(planner.shows("Plan Meals"))
    }

    @Test
    fun rowButtonsSayWhichMealTheyActOn() {
        addMeals()
        val home = open<HomeActivity>().get()
        val spoken = home.window.decorView.all().filter { it is Button && it.isShown }
            .mapNotNull { it.contentDescription?.toString() }.toList()
        assertTrue(spoken.toString(), "Consume Chicken adobo with rice" in spoken && "Tapsilog, consumed" in spoken)
    }

    @Test
    fun aSearchSaysWhetherAnythingWasFound() {
        val planner = open<PlannerActivity>().get()
        val search = planner.findViewById<EditText>(R.id.etSearchFood)
        search.setText("sinigang")
        settle(2000)
        assertTrue(planner.text(R.id.tvSearchStatus), "match" in planner.text(R.id.tvSearchStatus))
        search.setText("zzzz")
        settle(2000)
        assertTrue(planner.shows("No matches"))

        planner.click(R.id.tvSearchStatus) // a shortcut to a custom meal with that name
        assertEquals("zzzz", (dialogView(R.id.etCustomName) as EditText).text.toString())
    }

    @Test
    fun aMealKeepsItsCardWhileTheListChanges() {
        addMeals()
        val planner = open<PlannerActivity>().get()
        fun card(name: String) = planner.window.decorView.all()
            .first { it is TextView && it.id == R.id.tvPlanName && it.text.toString() == name }
        val lunch = card("Chicken adobo with rice")

        app.meals.all.value = app.meals.all.value.filter { it.id != "a" } + meal("e", today, 90, "Banana", "Snacks")
        settle()
        assertTrue(lunch === card("Chicken adobo with rice"))
        assertTrue(!planner.shows("Tapsilog"))
        val list = planner.findViewById<ViewGroup>(R.id.llPlanned)
        assertEquals(4, list.childCount) // two headers and two cards
        assertTrue(list.all().all { it.alpha == 1f })
    }

    @Test
    fun animationsEndOnTheRightValues() {
        addMeals()
        val home = open<HomeActivity>().get()
        home.window.decorView.all().first { it.id == R.id.btnPlanConsume && it.isEnabled }.performClick()
        settle(150)
        home.savePicture("motion_consume")
        settle()
        assertEquals("770", home.text(R.id.txtTotalCalories))
        assertEquals("1,030", home.text(R.id.txtRemainingCalories))

        home.findViewById<View>(R.id.btnPrevDay).performClick()
        settle(80)
        home.savePicture("motion_day")
        settle()
        assertEquals("Yesterday", home.text(R.id.tvDayLabel))
        assertEquals("1,650", home.text(R.id.txtTotalCalories))
        assertEquals(0f, home.findViewById<View>(R.id.llDay).translationX)

        // Going through days quickly must not leave anything half visible.
        repeat(3) { home.findViewById<View>(R.id.btnNextDay).performClick(); settle(40) }
        settle()
        assertEquals("0", home.text(R.id.txtTotalCalories))
        assertEquals(1f, home.findViewById<View>(R.id.llPlan).alpha)
    }

    @Test
    fun theRingIsRightAfterRotatingWhileItFills() {
        addMeals()
        val controller = open<HomeActivity>()
        controller.get().findViewById<ProgressBar>(R.id.progressCalories).progress = 100 // still filling
        controller.recreate()
        settle()
        assertEquals(350, controller.get().findViewById<ProgressBar>(R.id.progressCalories).progress)
    }

    @Test
    fun countingUpDoesNotLayOutTheScreenAgain() {
        addMeals()
        val home = open<HomeActivity>().get()
        val total = home.findViewById<TextView>(R.id.txtTotalCalories)
        total.text = "360"
        assertTrue(!total.isLayoutRequested)
    }

    @Test
    fun largeTextStillFits() {
        RuntimeEnvironment.setFontScale(2f)
        addMeals()
        open<HomeActivity>().get().savePicture("large_home")
        open<ProfileActivity>().get().savePicture("large_profile")
        val planner = open<PlannerActivity>().get()
        planner.savePicture("large_planner")
        planner.window.decorView.all().first { it.id == R.id.btnPlanEdit && it.isShown }.performClick()
        settle()
        planner.savePicture("large_edit_meal", ShadowDialog.getLatestDialog())
        app.auth.signOut()
        open<LoginActivity>().get().savePicture("large_login")
    }

    @Test
    fun infoScreensOpen() {
        open<PrivacyActivity>().get().savePicture("privacy")
        open<TermsActivity>().get().savePicture("terms")
        open<AboutActivity>().get().savePicture("about")
    }

    @Test
    fun registerOpensOnboarding() {
        app.auth.signOut()
        val register = open<RegisterActivity>().get()
        register.savePicture("register")
        mapOf(
            R.id.etRegFullName to "Ana Reyes", R.id.etRegEmail to "ana@example.com",
            R.id.etRegUsername to "ana", R.id.etRegPassword to "secret1", R.id.etConfirmPassword to "secret1"
        ).forEach { (id, text) -> register.findViewById<EditText>(id).setText(text) }
        register.click(R.id.btnRegister)
        assertTrue(app.users.created.isEmpty())
        assertTrue(register.shows("Please accept the Terms of Service"))

        register.click(R.id.cbTerms)
        register.click(R.id.btnRegister)
        assertEquals(OnboardingActivity::class.java.name, register.next())
    }

    @Test
    fun onboardingKeepsAnswersThroughARotationAndSaves() {
        val controller = open<OnboardingActivity>()
        controller.get().click(R.id.cardFemale)
        controller.get().click(R.id.btnInfosNext)
        controller.get().findViewById<NumberPicker>(R.id.npAge).value = 30 // not a user scroll: age stays 20
        controller.recreate()
        settle()

        val screen = controller.get()
        assertEquals("2 / 6", screen.text(R.id.tvInfosStep))
        screen.click(R.id.btnInfosNext)
        screen.click(R.id.btnInfosNext)
        screen.findViewById<ViewGroup>(R.id.llActivityOptions).getChildAt(2).performClick()
        screen.click(R.id.btnInfosNext)
        screen.click(R.id.cardLose)
        assertTrue(screen.shows("This gives you about"))
        screen.savePicture("onboarding_goal")
        screen.click(R.id.btnInfosNext)
        screen.savePicture("onboarding_summary")
        assertEquals("Finish", screen.text(R.id.btnInfosNext))
        screen.click(R.id.btnInfosNext)

        assertEquals("Female", app.users.savedPlans.single().first.body.gender)
        assertEquals(SplashActivity::class.java.name, screen.next())
    }

    @Test
    fun homeShowsProgressAndConsumesAMeal() {
        addMeals()
        val home = open<HomeActivity>().get()
        assertEquals("Hi, Ana 👋", home.text(R.id.tvGreeting))
        assertEquals("350", home.text(R.id.txtTotalCalories))
        assertEquals("1,450", home.text(R.id.txtRemainingCalories))
        assertEquals("25 g", home.text(R.id.tvMacroProtein))
        assertEquals("9.2 g", home.text(R.id.tvMacroFat))
        home.savePicture("home")

        home.window.decorView.all().first { it is Button && it.text == "Consume" }.performClick()
        settle()
        assertEquals("770", home.text(R.id.txtTotalCalories))
        assertTrue(home.shows("Meal consumed"))
        home.savePicture("toast_consumed")
        assertEquals("2 of 2 consumed", home.text(R.id.tvMealCount))
        assertTrue(home.shows("1 meal has no data"))

        home.click(R.id.btnPrevDay)
        assertEquals("1,650", home.text(R.id.txtTotalCalories))
        assertEquals("—", home.text(R.id.tvMacroProtein))
    }

    @Test
    fun plannerAddsEditsAndDeletes() {
        addMeals()
        val planner = open<PlannerActivity>().get()
        planner.savePicture("planner")
        planner.click(R.id.btnDinner)
        planner.window.decorView.all().first { it.id == R.id.btnItemAddFood && it.isShown }.performClick()
        settle()
        dialogView(R.id.chipQ4).performClick() // 2 servings
        dialogView(R.id.btnQtyAdd).performClick()
        settle()
        val added = app.meals.all.value.last()
        assertEquals("Dinner", added.mealType)
        assertTrue(added.name.endsWith("× 2"))
        assertTrue(planner.shows(added.name))
        assertTrue(planner.shows("Added to Dinner"))
        planner.savePicture("toast_planned")

        planner.window.decorView.all().first { it.id == R.id.btnPlanEdit }.performClick()
        settle()
        (dialogView(R.id.etEditMealKcal) as EditText).setText("500")
        dialogView(R.id.btnEditSave).performClick()
        settle()
        assertEquals(500, app.meals.all.value.first { it.id == "a" }.kcal)
        assertEquals(35.0, app.meals.all.value.first { it.id == "a" }.macros!!.protein, 0.0)
        assertTrue(!ShadowDialog.getLatestDialog().isShowing)
        planner.savePicture("toast_updated")

        planner.window.decorView.all().first { it.id == R.id.btnPlanDelete }.performClick()
        settle()
        planner.savePicture("dialog_delete", ShadowDialog.getLatestDialog())
        dialogView(R.id.btnDialogConfirm).performClick()
        settle()
        assertTrue(app.meals.all.value.none { it.id == "a" })
        planner.savePicture("toast_deleted")
    }

    @Test
    fun aFailedEditKeepsTheSheetOpen() {
        addMeals()
        val planner = open<PlannerActivity>().get()
        planner.window.decorView.all().first { it.id == R.id.btnPlanEdit }.performClick()
        settle()
        app.meals.writeError = IOException("denied")
        dialogView(R.id.btnEditSave).performClick()
        settle()
        assertTrue(ShadowDialog.getLatestDialog().isShowing)
        assertTrue(dialogView(R.id.btnEditSave).isEnabled)
        // On top of the sheet, not hidden behind it.
        assertEquals("Couldn't save the change", (dialogView(R.id.tvToastTitle) as TextView).text)
        planner.savePicture("toast_error", ShadowDialog.getLatestDialog())
    }

    @Test
    fun aCustomMealNeedsANameAndCalories() {
        val planner = open<PlannerActivity>().get()
        planner.click(R.id.btnLunch)
        planner.click(R.id.btnAddFood)
        planner.savePicture("dialog_custom_meal", ShadowDialog.getLatestDialog())
        dialogView(R.id.btnCustomAdd).performClick()
        settle()
        assertEquals("Enter a food name", (dialogView(R.id.tvCustomError) as TextView).text)
        assertTrue(app.meals.all.value.isEmpty())

        (dialogView(R.id.etCustomName) as EditText).setText("Sinigang")
        dialogView(R.id.btnCustomAdd).performClick()
        settle()
        assertTrue(app.meals.all.value.isEmpty())
        planner.savePicture("dialog_custom_meal_error", ShadowDialog.getLatestDialog())

        (dialogView(R.id.etCustomKcal) as EditText).setText("320")
        (dialogView(R.id.etCustomProtein) as EditText).setText("20")
        dialogView(R.id.btnCustomAdd).performClick()
        settle()
        assertTrue(app.meals.all.value.isEmpty()) // all three macros, or none
        (dialogView(R.id.etCustomCarbs) as EditText).setText("12,5")
        (dialogView(R.id.etCustomFat) as EditText).setText("0")
        planner.savePicture("dialog_custom_meal", ShadowDialog.getLatestDialog())
        dialogView(R.id.btnCustomAdd).performClick()
        settle()
        val added = app.meals.all.value.single()
        assertEquals(listOf("Sinigang", 320, "Lunch"), listOf(added.name, added.kcal, added.mealType))
        assertEquals(Macros(20.0, 12.5, 0.0), added.macros)
        assertTrue(!ShadowDialog.getLatestDialog().isShowing)
    }

    @Test
    fun theCalendarUsesMealzyColors() {
        val planner = open<PlannerActivity>().get()
        planner.click(R.id.btnLogPickDate)
        planner.savePicture("dialog_calendar", ShadowDialog.getLatestDialog())
        assertTrue(ShadowDialog.getLatestDialog().isShowing)
    }

    @Test
    fun savingOneMealLeavesAnotherMealsSheetOpen() {
        addMeals()
        val planner = open<PlannerActivity>().get()
        val edits = planner.window.decorView.all().filter { it.id == R.id.btnPlanEdit }.toList()
        val pending = CompletableDeferred<Unit>()
        app.meals.beforeWrite = { pending.await() }
        edits[0].performClick()
        dialogView(R.id.btnEditSave).performClick()
        ShadowDialog.getLatestDialog().dismiss()
        edits[1].performClick()
        pending.complete(Unit)
        settle()
        assertTrue(ShadowDialog.getLatestDialog().isShowing)
    }

    @Test
    fun aFailedConsumeCanBeRetried() {
        addMeals()
        app.meals.writeError = IOException("denied")
        val home = open<HomeActivity>().get()
        fun consume() = home.window.decorView.all().first { it is Button && it.text == "Consume" }
        consume().performClick()
        settle()
        assertTrue(consume().isEnabled)
    }

    private fun addWeights() {
        app.weights.all.value = listOf(60.4, 60.1, 59.8, 60.0, 59.3, 58.9, 58.5)
            .mapIndexed { i, kg -> WeightEntry(today.minusDays(42L - 7 * i), kg) }
    }

    @Test
    fun weightIsLoggedAndTheGoalUpdated() {
        addWeights()
        val screen = open<WeightActivity>().get()
        assertEquals("58.5 kg", screen.text(R.id.tvWeightCurrent))
        assertTrue(screen.shows("Down 1.9 kg"))
        screen.savePicture("weight")

        screen.click(R.id.btnLogWeight)
        assertTrue((dialogView(R.id.tvWeightNote) as TextView).text.startsWith("Replaces 58.5 kg"))
        (dialogView(R.id.etWeightKg) as EditText).setText("20")
        assertTrue(!dialogView(R.id.btnWeightSave).isEnabled)
        (dialogView(R.id.etWeightKg) as EditText).setText("57,8")
        screen.savePicture("sheet_weight", ShadowDialog.getLatestDialog())
        dialogView(R.id.btnWeightSave).performClick()
        settle()
        assertEquals("57.8 kg", screen.text(R.id.tvWeightCurrent))
        screen.savePicture("dialog_goal", ShadowDialog.getLatestDialog())
        dialogView(R.id.btnDialogConfirm).performClick()
        settle()
        assertEquals(57.8, app.users.savedPlans.single().first.body.weightKg, 0.0)
    }

    @Test
    fun anEmptyWeightLogExplainsItself() {
        val screen = open<WeightActivity>().get()
        assertTrue(screen.shows("Log your weight to see"))
    }

    @Test
    fun historyShowsChartsAndDays() {
        val monday = today.with(java.time.DayOfWeek.MONDAY)
        app.meals.all.value = listOf(1650, 2100, 1480, 1790, 1320, 1905).mapIndexed { i, kcal ->
            meal("m$i", monday.minusDays(7L - i), kcal, consumed = true)
        }
        addWeights()
        val history = open<HistoryActivity>().get()
        assertTrue(history.shows("Calories per day"))
        assertTrue(history.shows("58.5 kg · Down 1.9 kg"))
        history.click(R.id.btnPrevWeek)
        assertTrue(history.shows("Average 1,708 kcal over 6 logged days"))
        history.savePicture("history")
        history.findViewById<RecyclerView>(R.id.rvHistory).scrollBy(0, 5000)
        settle()
        assertTrue(history.shows("1,650 / 1,800 kcal"))
        history.savePicture("history_days")
    }

    @Test
    fun profileShowsTheGoalAndLogsOut() {
        val profile = open<ProfileActivity>().get()
        assertEquals("Moderately Active · lose 0.25 kg/week", profile.text(R.id.tvProfilePlan))
        assertEquals("58.5", profile.text(R.id.tvStatWeight))
        profile.savePicture("profile")
        profile.click(R.id.btnChangePassword)
        profile.savePicture("dialog_password", ShadowDialog.getLatestDialog())
        ShadowDialog.getLatestDialog().dismiss()
        profile.click(R.id.btnLogout)
        assertEquals(LoginActivity::class.java.name, profile.next())
    }

    @Test
    fun editProfileKeepsTypedTextThroughARotationAndSaves() {
        val controller = open<EditProfileActivity>()
        controller.get().savePicture("edit_profile")
        val goal = controller.get().findViewById<Spinner>(R.id.spEditGoal)
        assertEquals("Lose Weight", (goal.selectedView as TextView).text)
        assertEquals("58.5", controller.get().text(R.id.etEditWeight))
        controller.get().findViewById<EditText>(R.id.etEditWeight).setText("57")
        controller.recreate()
        settle()

        assertEquals("57", controller.get().text(R.id.etEditWeight))
        controller.get().click(R.id.btnSaveProfile)
        assertEquals(57.0, app.users.savedPlans.single().first.body.weightKg, 0.0)
        assertTrue(controller.get().isFinishing)
    }

    @Test
    fun theThemeCanBeChanged() {
        val profile = open<ProfileActivity>().get()
        assertEquals("Light", profile.text(R.id.tvThemeValue))
        profile.click(R.id.btnTheme)
        profile.savePicture("dialog_theme", ShadowDialog.getLatestDialog())
        ShadowDialog.getLatestDialog().findViewById<ViewGroup>(R.id.llThemeOptions).getChildAt(1).performClick()
        settle()
        assertEquals(ThemeMode.DARK, ThemeMode.saved(profile))
        assertEquals(AppCompatDelegate.MODE_NIGHT_YES, AppCompatDelegate.getDefaultNightMode())
        ThemeMode.LIGHT.apply()
    }

    @Test
    fun theAppStartsLightOnADarkPhone() {
        RuntimeEnvironment.setQualifiers("+night")
        assertEquals(0xFFF7F9F3.toInt(), open<HomeActivity>().get().getColor(R.color.mealzy_bg))
    }

    @Test
    fun screensHaveADarkVersion() {
        ThemeMode.DARK.apply()
        addMeals()
        addWeights()
        val home = open<HomeActivity>().get()
        assertEquals(0xFF12180F.toInt(), home.getColor(R.color.mealzy_bg))
        home.savePicture("dark_home")
        open<PlannerActivity>().get().savePicture("dark_planner")
        open<HistoryActivity>().get().savePicture("dark_history")
        open<ProfileActivity>().get().savePicture("dark_profile")
        ThemeMode.LIGHT.apply()
    }

    @Test
    fun signedOutUsersAreSentToLogin() {
        app.auth.signOut()
        assertEquals(LoginActivity::class.java.name, open<HomeActivity>().get().next())
        assertEquals(LoginActivity::class.java.name, open<HistoryActivity>().get().next())
    }
}
