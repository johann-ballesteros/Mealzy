# Mealzy

Android calorie planner: Kotlin, XML layouts, Firebase Auth + Firestore, USDA FoodData Central search.

## Commands
- Build, test, lint: `./gradlew assembleDebug testDebugUnitTest lintDebug` (Gradle needs JDK 25)
- One test class: `./gradlew testDebugUnitTest --tests '*GoalSafetyTest'`
- Firestore rules: `cd firebase && npm ci && npm test` (starts the emulator)

## Setup
`local.properties` (never committed) may hold `USDA_API_KEY=...`; without it the app uses USDA's
rate-limited `DEMO_KEY`.

Releases: `docs/RELEASING.md`. The signing key exists only as secrets of the GitHub environment `release`.

## Structure
- `data/`: repositories behind interfaces (`suspend`/`Flow`); `domain/`: pure calculations; `ui/<screen>/`: Activity + ViewModel.
- `AppContainer` builds the shared objects; screens get them with `screenViewModel { }`.
- `site/`: the website (plain HTML/CSS/JS), published by `pages.yml`. `site.js` repeats the formula and limits from `domain/` and the list from `LocalFoods`: change both together. Its download links name the APK version.
- Activities only render a `StateFlow` state and show events. Turn typed goals into targets with `GoalPlanner` only.
- Tests use the fakes in `app/src/test/.../Fakes.kt`. Screen tests run on Robolectric and save pictures to `app/build/screenshots`.

## Flow
`SplashActivity` → `Router` → login (`LoginActivity`), onboarding (`OnboardingActivity`) or Home (`HomeActivity`).
`PlannerActivity` plans meals; Home marks them consumed. Only consumed meals count toward the goal.

## Data
- `users/{uid}`: profile, `goalType`, `weeklySpeed`, `dailyCalorieGoal`, `profileCompleted`
- `users/{uid}/meals/{id}`: `date` (yyyy-MM-dd), `mealType`, `name`, `kcal`, `createdAt`, `status` (planned/consumed), optional `protein`/`carbs`/`fat` (grams)
- `users/{uid}/weights/{yyyy-MM-dd}`: `date`, `kg`. The newest entry is also the profile's `weight`.
- Meals without complete macro data have none of the three fields: show "—", never a made-up 0.
- Old documents may lack `status` (means consumed) or `goalType` (derive with `CalorieCalculator.resolveGoalType`).
- When a stored field changes, update `firebase/firestore.rules` and its tests too.

## Rules
- Firestore write tasks never complete offline. Wait for writes with `WriteAwaiter`, never with a bare `await()`.
- Weight-loss limits live in `GoalSafety` and must hold on every path that saves a goal.
- Show feedback with `AppToast` and dialogs with `AppDialog`/`cardDialog`, never stock toasts or alert buttons. Icons are our own `ic_*` drawables.
- No hex colors in layouts or code: use `@color/` names and give each a value in `values-night/colors.xml`. White text goes on `mealzy_action`, not `mealzy_green`, which turns light in dark mode. `ColorContrastTest` checks both modes.
- Texts in layouts come from `strings.xml`. Icon buttons in rows need a spoken label that names the item, touch targets are at least 48dp, and text must fit at double font size.
- Animations go through `Motion` (buttons press in through the theme): short, only when something changed, never again after a rotation.
- `minSdk` is 26; keep `lintDebug` free of errors.
- Conventional commits (`feat:`, `fix:`, `refactor:` ...), one change each, no AI co-author or attribution lines.
