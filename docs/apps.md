# Phone apps

Native apps for iPhone and iPad and for Android, for the kitchen: timers that ring with the screen off, cook mode in big type, the shopping list in your pocket, and **Save to Fond** in the share sheet of Safari and Chrome. They sign in to your own server and read every recipe exactly as the web app does: the ingredient maths is the web app's own code, bundled into each app.

<p>
<img src="https://raw.githubusercontent.com/au12/Fond/screenshots-ios/iphone-2-recipe.png" width="24%" alt="A recipe on iPhone">
<img src="https://raw.githubusercontent.com/au12/Fond/screenshots-ios/iphone-5-cook-step.png" width="24%" alt="Cook mode on iPhone">
<img src="https://raw.githubusercontent.com/au12/Fond/screenshots-android/1-library.png" width="24%" alt="The library on Android">
<img src="https://raw.githubusercontent.com/au12/Fond/screenshots-android/6-shopping.png" width="24%" alt="The shopping list on Android">
</p>

- **Android:** download the APK from the [android-latest](https://github.com/au12/Fond/releases/tag/android-latest) release and open it. After that the app offers each new build itself.
- **iPhone and iPad:** through TestFlight once it's set up (see [apple/README.md](../apple/README.md)), or the unsigned `.ipa` on the [ios-latest](https://github.com/au12/Fond/releases/tag/ios-latest) release with AltStore or Sideloadly.

Sign in with the server's address and your Fond username and password (and your two-step code, if you use one). Each phone gets a token of its own, listed under **Settings → API tokens** on the web, where you can sign it out. The apps need Fond 3.4.0 or later. How they're built, tested and released: [android/README.md](../android/README.md), [apple/README.md](../apple/README.md) and [mobile/README.md](../mobile/README.md).
