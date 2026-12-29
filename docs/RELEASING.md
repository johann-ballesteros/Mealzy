# Releasing Mealzy

Pushing a version tag builds a signed APK and attaches it to a draft release.

## Once: the signing key

Every update must be signed with the same key. **If you lose it, people must uninstall Mealzy to get a new version.** Keep the file and its password somewhere safe, and never commit them.

1. Create the key. It asks for a password, then for your name and place (Enter skips each one), and at the end you must type `yes`:

   ```bash
   keytool -genkeypair -v -keystore mealzy-release.jks -alias mealzy -keyalg RSA -keysize 4096 -validity 10000
   ```

   If Windows doesn't know `keytool`, use the one in Android Studio's `jbr\bin` folder.

2. Turn it into text for GitHub.

   Windows (PowerShell):

   ```powershell
   [Convert]::ToBase64String([IO.File]::ReadAllBytes("$PWD\mealzy-release.jks")) | Set-Clipboard
   ```

   macOS or Linux:

   ```bash
   base64 < mealzy-release.jks | tr -d '\n' > mealzy-release.txt
   ```

3. Make the repository public first: GitHub's free plan has environments only for public repositories.
   Then open **Settings → Environments → New environment** and name it `release`.
   - Under **Deployment branches and tags**, choose **Selected branches and tags** and add the **tag** rule `v*`.
   - Under **Environment secrets**, add the secrets below. Don't add them as repository secrets: any workflow on any branch could read those.

   | Secret | Value |
   |---|---|
   | `KEYSTORE_BASE64` | the text from step 2 |
   | `KEYSTORE_PASSWORD` | the password |
   | `KEY_ALIAS` | `mealzy` |
   | `KEY_PASSWORD` | the same password |
   | `USDA_API_KEY` | a free USDA key made for this app (optional) |

   Anyone can read the USDA key out of the APK, so don't use one you need elsewhere.

4. Open **Settings → Rules → Rulesets → New tag ruleset**, target `v*`, turn on **Restrict creations**, **Restrict updates** and **Restrict deletions**, and add yourself to the bypass list. Then only you can start a release.

## Every release

1. Raise `versionCode` by one and set `versionName` in `app/build.gradle.kts`. The tag must match it: `2.0.0` needs the tag `v2.0.0`.
2. If `firebase/firestore.rules` changed, publish the rules in the Firebase console.
3. Merge to `main`, then tag that commit. Check with `git remote -v` that `origin` is `enzocrnt/mealzy-app`, not the team's repository:

   ```bash
   git switch main
   git pull
   git tag v2.0.0
   git push origin v2.0.0
   ```

4. When the **Release** workflow is done, install its APK on a phone, check the draft notes and publish. If you already published a release for that tag, the APK is added to it right away.
