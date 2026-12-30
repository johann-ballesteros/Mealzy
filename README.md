# Mealzy

An Android app that works out your daily calorie goal, helps you plan meals around it, and shows how you are doing. It knows common Filipino dishes offline and finds everything else in the USDA food database.

**[Visit the website](https://mealzy-app.vercel.app/)** to try the calorie goal calculator and download the app.

<p>
  <img src="docs/images/home.webp" width="190" alt="Home: calories eaten and left today, with protein, carbs and fat">
  <img src="docs/images/planner.webp" width="190" alt="Planner: choose a meal type, search for food and plan it">
  <img src="docs/images/history.webp" width="190" alt="History: calories per day against the goal, and the weight trend">
  <img src="docs/images/dark_history.webp" width="190" alt="History in dark mode">
</p>

The pictures come from the app's own screen tests and show sample data. [See a short tour](docs/images/tour.gif).

## What it does

- **Calorie goal** from your age, height, weight, activity and pace (Mifflin-St Jeor)
- **Meal planning** by day, with offline foods, USDA search and your own custom meals
- **Protein, carbs and fat** for USDA foods and custom meals, added up for the day. The built-in Filipino dishes have calories only for now and show "—", never a made-up 0
- **Weight log** with a trend, and an offer to update the goal when your weight changes
- **Weekly charts** of calories against your goal
- **Works offline**: planning and logging are saved on the phone and sent later. Signing in, USDA search and account changes need internet
- **Light and dark mode**, password reset, and deleting your account with all its data

Weight-loss goals are limited to adults and to at least 800 kcal a day. Goals under the recommended minimum (1,200 or 1,500 kcal) need an extra confirmation. Mealzy gives estimates, not medical advice.

## Install

Download the APK from the [latest release](../../releases/latest) on a phone with Android 8.0 or newer and open it. Android asks you to allow installs from your browser, because the app isn't on Google Play.

## How it is built

Kotlin, XML layouts, coroutines and `StateFlow`, Firebase Authentication, Cloud Firestore.

```mermaid
flowchart LR
    A[Activity<br>draws the state] -->|user actions| V[ViewModel<br>StateFlow]
    V --> A
    V --> D[domain<br>calorie and safety rules]
    V --> R[Repositories<br>interfaces]
    R --> F[(Firebase Auth<br>and Firestore)]
    R --> U[USDA<br>FoodData Central]
```

- `domain/` is plain Kotlin: calorie math, portions, safety limits.
- `data/` hides Firebase and USDA behind interfaces, so the tests run on in-memory fakes.
- `ui/` has one package per screen. The charts are a small custom view, without a chart library.
- `AppContainer` connects everything by hand; there is no dependency injection framework.
- `firebase/firestore.rules` lets people reach only their own data and checks the values that matter, including the weight-loss limits.

Unit tests, screen tests (Robolectric), lint and the Firestore rules tests run on every push.

## Build it yourself

You need **JDK 25** and the **Android SDK** with platform 37. A recent Android Studio can install both.

1. Clone the repository:

   ```bash
   git clone https://github.com/enzocrnt/mealzy-app.git
   ```

   Open it in Android Studio and press Run. For the command line, create `local.properties` with `sdk.dir=/path/to/Android/sdk`, and accept the SDK licenses once with `sdkmanager --licenses`.
2. Build and test:

   ```bash
   ./gradlew assembleDebug testDebugUnitTest lintDebug
   ```

   The APK is in `app/build/outputs/apk/debug/`.
3. Optional: add `USDA_API_KEY=...` to `local.properties` ([free key](https://fdc.nal.usda.gov/api-key-signup.html)). Without it, food search uses a shared demo key that stops working for a while when its limit is reached.

**Your build uses Mealzy's real database** until you change that, so accounts you register are real ones. For anything beyond a look around, use your own Firebase project: create one with an Android app named `com.mealzy.app`, turn on Email/Password sign-in and Firestore, replace `app/google-services.json`, and publish `firebase/firestore.rules` in the console.

To test the rules (Node.js 22 and Java 21 or newer):

```bash
cd firebase && npm ci && npm test
```

[How releases are made](docs/RELEASING.md)

## Who made it

Mealzy began as a finals project by four students. That original is kept unchanged as [v1.0.0](../../releases/tag/v1.0.0).

| Version | People |
|---|---|
| **v1: the original app** | [Johann Ballesteros](https://github.com/johann-ballesteros), [Enzo Carnate](https://github.com/enzocrnt), [Eyric Bandong](https://github.com/cirye-TB), [Matthew Velasco](https://github.com/machuu-commits) |
| **v2: this version** | [Enzo Carnate](https://github.com/enzocrnt), building on the team's work |

New in v2: the architecture, tests and CI, Firestore rules, macros, weight log, charts, dark mode, account deletion, screen reader support, support for Android 8 and newer (v1 needed Android 16), and fixes such as saving while offline.

There is no license yet, so please ask before reusing the code.
