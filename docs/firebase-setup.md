# Firebase setup

What is already in the repo:

- `firestore.rules` — owner-only access to `users/{uid}/**`, everything else denied.
- `firestore.indexes.json` — composite indexes on `sessions`:
  - `exerciseIds` (array-contains), `status` ASC, `date` DESC — "last time this exercise was done";
  - `programId` ASC, `status` ASC, `date` DESC, `startedAt` DESC — "last done session of a program" (workout queue).
- `firebase.json` — rules/indexes paths and the Firestore emulator (port 8080, no UI, single project mode).
- `rules-test/` — security rules tests (mocha + `@firebase/rules-unit-testing`) and a local Firebase CLI.

There is no `.firebaserc` yet: it is written in step 2, once the project id is chosen.

The steps below need your Google account and are done once. Run them from the repo root.

## 0. Tools

The Firebase CLI is installed locally in `rules-test/` (no global install):

```sh
cd rules-test && npm install && cd ..
alias firebase="$PWD/rules-test/node_modules/.bin/firebase"
```

`firebase-tools` is pinned to **13.35.1**: from 14.0 the CLI requires Java 21 for the emulators, and the JDK on this machine
is 17 (the one bundled with Unity). Commands that talk to Firebase (login, deploy, apps) do not need Java at all.

## 1. Log in

```sh
firebase login
```

Interactive: it opens a browser to pick the Google account.

## 2. Create the project

```sh
firebase projects:create podhod-<suffix> --display-name "Podhod"
firebase use podhod-<suffix> --alias default    # writes .firebaserc
```

Project ids are global, so pick a suffix that is free (for example a few random letters). If `projects:create` fails
because the Google Cloud terms were never accepted on this account, create the project once in
<https://console.firebase.google.com/> ("Add project", Google Analytics not needed) and then run only `firebase use`.

The project stays on the free Spark plan; App Check is not used.

Below, `<PROJECT_ID>` is the id you chose.

## 3. Register the Android app

```sh
firebase apps:create android "Podhod" --package-name dev.podhod.app
firebase apps:list android        # shows the App ID: 1:<number>:android:<hash>
```

Below, `<APP_ID>` is that App ID.

## 4. Add the debug key SHA-1

Google sign-in only works for signing keys whose SHA-1 is registered. Read the debug key fingerprint
(the keystore is created by the first debug build of any Android project):

```sh
export JAVA_HOME=/Applications/Unity/Hub/Editor/6000.3.13f1/PlaybackEngines/AndroidPlayer/OpenJDK
"$JAVA_HOME/bin/keytool" -list -v -keystore ~/.android/debug.keystore \
  -alias androiddebugkey -storepass android -keypass android | grep -E "SHA1|SHA256"
```

Register it (the colons in the fingerprint are fine):

```sh
firebase apps:android:sha:create <APP_ID> <SHA1>
```

A release key, when there is one, is added the same way.

## 5. Console: enable Google sign-in

Open <https://console.firebase.google.com/project/<PROJECT_ID>/authentication/providers>
("Get started" if Authentication was never opened), choose **Google**, switch **Enable** on, set the project support email,
**Save**. This also creates the OAuth web client the app uses for Credential Manager.

## 6. Console: create the Firestore database

Open <https://console.firebase.google.com/project/<PROJECT_ID>/firestore> → **Create database**:

- edition / database id: Standard, `(default)`;
- location: `eur3` (Europe multi-region) unless you prefer another — it cannot be changed later;
- start in **production mode** (the real rules are deployed in step 8).

## 7. Download `google-services.json`

Do this after steps 4 and 5, so the file contains the OAuth clients:

```sh
firebase apps:sdkconfig android <APP_ID> -o app/google-services.json
grep -c '"client_type": 3' app/google-services.json   # must be 1 or more: the web client for Google sign-in
```

The google-services Gradle plugin turns that web client into the `default_web_client_id` string resource.
If you add a SHA-1 later, download the file again.

## 8. Deploy rules and indexes

```sh
firebase deploy --only firestore:rules,firestore:indexes
```

Index builds take a few minutes; their state is visible at
<https://console.firebase.google.com/project/<PROJECT_ID>/firestore/indexes>.

## Running the rules tests

The tests run against the local Firestore emulator under the offline demo project `demo-podhod`, so they need neither
login nor the real project. The emulator needs Java (17 works with the pinned CLI); its jar is downloaded to
`~/.cache/firebase/emulators` on the first run.

```sh
export JAVA_HOME=/Applications/Unity/Hub/Editor/6000.3.13f1/PlaybackEngines/AndroidPlayer/OpenJDK
export PATH="$JAVA_HOME/bin:$PATH"
cd rules-test
npm install            # first time only
npm run emulators:test # starts the emulator, runs mocha, stops the emulator
```

To iterate faster, keep an emulator running in another terminal
(`firebase emulators:start --only firestore --project demo-podhod` from the repo root) and run `npm test` in `rules-test/`.

Run the tests after every change to `firestore.rules`, then deploy it with step 8.
