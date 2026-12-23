# Publishing on Google Play

## Once

1. **Create the app** in Play Console: `pt.aguiarvieira.tromba`, free, category Social.
2. **Choose the signing key before the first upload.** Under App signing, provide the existing upload key instead of letting
   Google generate one. Only then can people switch between Play and the APKs on GitHub without reinstalling. It cannot be
   changed freely later.
3. **Upload the first AAB by hand** to the internal track. The API cannot create an app. Every `v*` tag builds one, as the
   `tromba-release-aab` artifact of its CI run.
4. **Create a service account** in Google Cloud, enable the Google Play Android Developer API, and invite the account in
   Play Console with only *Release apps to testing tracks* for this app.
5. **Store its JSON key** as the secret `PLAY_SERVICE_ACCOUNT_JSON` of the GitHub environment `play`, which only `v*` tags
   can use.
6. While the app has never been reviewed, Play accepts only drafts: set the variable `PLAY_RELEASE_STATUS` of that
   environment to `draft`. Remove it afterwards.

## Every release

Run `scripts/release.sh 0.2.0` on `main`. It moves what `CHANGELOG.md` lists as unreleased under that version, then commits,
tags and pushes. CI publishes a GitHub release and, once the secret exists, uploads to the **internal** track. The changelog
is the text of both. Nothing goes further without someone promoting it in Play Console.

## Answers for the console

- **Data safety:** see the reasoning below, and read Google's definitions before submitting.
  - Data collected or shared by the developer: none. What people post goes to the server they chose, on their request.
  - Encrypted in transit: yes. Deletion: signing out or uninstalling. Accounts are not created in the app.
- **App access:** reviewers need an account. Give them a test account on a server, with its address, name and password.
- **Ads:** none.
- **Content rating:** social app, people can interact and share content, reporting and blocking are present.
- **Target audience:** 18 and over is the simplest answer. Never include under 13.
- **Child safety standards:** link <https://ricardo-duarte-av.github.io/tromba/child-safety.html> and name
  <ricardo.dra.vieira@gmail.com> as the contact.
- **Production access:** personal accounts created after 13 November 2023 first need a closed test with 12 testers for 14
  days in a row. Internal testing does not count.
