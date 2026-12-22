# Publishing Namazım on Google Play

Texts: `magaza-metni.md`. Form answers: `formlar.md`. Messages: `mesajlar.md`.

## 0. Before anything
- [ ] Send the Islamic Network message.
- [ ] Have the hadiths checked (`dist/namazim-kontrol-listesi.html`).
- [ ] On your own phone: hear every ezan voice and set the live wallpaper.
- [ ] Make a contact e-mail address that may be public.
- [ ] Look up when your developer account was created. Personal accounts created after 13 November 2023 need
      the closed test (step 4); older ones can go straight to Production.

## 1. Create the app
Play Console > **Create app**: name `Namazım: Namaz Vakti ve Kur'an`, language Turkish, App, Free, accept the
declarations.

## 2. Signing key (do this before the first upload is saved)
In **Test and release > Testing > Closed testing > Create release**, open the app signing settings and choose
**Use a different key > Export and upload a key from Java keystore**. Download Google's `pepk.jar` and
`encryption_public_key.pem` into a folder **outside** this project, then run in PowerShell from the project folder
(it asks for the password in `keystore\password.txt`):

    & "C:\Program Files\Android\Android Studio\jbr\bin\java.exe" -jar <folder>\pepk.jar --keystore=keystore\namazim.jks --alias=namazim --output=<folder>\upload.zip --include-cert --rsa-aes-encryption --encryption-public-key-path=<folder>\encryption_public_key.pem

Upload `upload.zip`. Never send the keystore or password to anyone, and keep a backup of both.
If Google makes its own key instead, GitHub installs cannot update to the Play version.

## 3. Fill in the store page and forms
- **Main store listing:** from `magaza-metni.md`, with the images in this folder.
- **App content:** every form, from `formlar.md`.
- **Store settings:** category Lifestyle, contact e-mail.

## 4. Closed test
1. Download `Namazim-<latest>-Play.aab` from https://github.com/zekicandemiralay/Namazim/releases
2. Closed testing > **Countries**: add Türkiye and wherever your testers live.
3. **Testers**: create an e-mail list (15 or more Gmail addresses).
4. Create the release, upload the `.aab`, paste the release note, send for review.
5. After approval, send testers the opt-in link from the Testers tab.
6. Keep at least 12 opted in for 14 days in a row. Upload new versions to the same track if something needs fixing.

## 5. Production
Dashboard > **Apply for production** (draft answers in `mesajlar.md`). Review usually takes 7 days or less.
Then create a Production release from the tested bundle and choose countries.

## If something is rejected
Send me the full text of Google's e-mail. For the exact-alarm permission in particular, I change the app so the
user grants it instead.
