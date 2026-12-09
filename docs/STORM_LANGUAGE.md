# Reviewing offline Mi’kmaw wording

Storm Mode includes English and French Android resources and a Mi’kmaw option. With the supplied empty pack, choosing Mi’kmaw displays a visible explanation and English wording. The app needs no network connection to switch language.

Use `app/src/main/assets/storm/languages/mic.json` for a reviewed pack bundled in the APK. The pack applies only to interface text. It never translates or rewrites neighbours’ messages, organization names, fingerprints, or signed official notices.

1. Ask an appropriate Mi’kmaw community language reviewer to review the proposed wording in context. Let the reviewer identify dialect, spelling, safety-critical meanings and any strings that should stay in English. Arrange permission to attribute the review.
2. Copy the applicable keys from `app/src/main/res/values/storm_strings.xml` and the other Storm Mode string resources into the JSON `strings` map. Preserve positional formatting parameters such as `%1$s` and `%1$d`. Leave missing or unapproved keys out entirely.
3. Record the reviewer or community organization in `review.communityReviewer`, the review date as `YYYY-MM-DD` in `review.reviewedOn`, and `approved` in `review.status` only after the represented reviewer has approved those exact strings. Keep their approval with the release review. The metadata records a human decision. The app cannot verify that a community review actually occurred.
4. Have the reviewer listen to the controls with TalkBack and check dates, statuses, confirmation prompts, and the 3 quick actions on the release candidate. Review changed wording again before shipping it.

The loader reads only the Mi’kmaw asset included in the installed application. A missing, malformed or pending pack falls back to English. If an approved pack lacks a key or its formatting arguments differ, that control shows an “English” fallback label. Publishing a new reviewed pack requires an application update.
