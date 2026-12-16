# ShareParser F-Droid submission checklist

Candidate 0.4.4 (18). This recipe is a draft. The proposed tag v0.4.4 must exist on the reviewed release commit before building from fdroiddata. No tag or store submission is created by this file.

## Release gate

- Use Light for the initial submission. Full shares cc.stkmn.shareparser and cannot be a separate listing under that ID. Do not mix signatures. Use F-Droid signing by default. For cross-store upgrades with an upstream key, first prepare a signed, reproducible release and verify it using F-Droid tooling.
- Confirm rights to the app ID, icons, GitHub mark and other assets. Check direct and transitive licenses, prebuilt files and optional network features against the [inclusion policy](https://f-droid.org/en/docs/Inclusion_Policy/). The first visible commit dates to 2026-08-27. Document actual public development and users or another qualifying exception if submitting before six months.
- Test API 26 and a current Samsung device including Android 16. Use synthetic data. Export old profiles first. Test import schemas 1 and 14, invalid data, 4 MiB boundary, interrupted writes, invalid profiles.json followed by save, toggle and delete. Verify original bytes survive failed reads. Check that old examples still load, new ones flag URL and file mode changes and previews trigger no actions.
- Exercise multiple matches, fallback, APP/overlay/notification visibility and ordering, automatic action confirmation, ALWAYS webhooks with a controlled endpoint, calendar permissions, file picker and sequential/parallel chains. Compare with 0.4.3. Test Light and Full separately.
- Build with JDK 17, SDK 36 and Gradle 9.5.1 from the repository root. Run the CI tasks from README and then gradle :app:lintLightRelease :app:assembleLightRelease. Verify version, application ID, non-debuggable manifest and permissions. Never publish a debug APK.
- Review Fastlane en-US and de-DE entries and changelogs/18.txt. Add optional real, anonymized phone screenshots in images/phoneScreenshots/ under each locale. Check the launcher icon in the generated listing.
- Tag the approved commit as v0.4.4 or adjust the recipe, version code and changelogs together. Keep the tag immutable.

## In a clean fdroiddata checkout

Copy cc.stkmn.shareparser.yml from this directory into metadata/. Use current fdroidserver and the F-Droid build environment. Verify category, source tag and scan results. Resolve findings individually without blanket exclusions.

```sh
fdroid rewritemeta cc.stkmn.shareparser
fdroid lint cc.stkmn.shareparser
fdroid build -v cc.stkmn.shareparser:18
```

Open a [fdroiddata merge request](https://gitlab.com/fdroid/fdroiddata/-/merge_requests) with the recipe, eligibility evidence, build results and explanation of network access. Follow review and verify the installed F-Droid build. Updates are manual until a consistent release tag pattern is established and tested. See the [developer FAQ](https://f-droid.org/docs/FAQ_-_App_Developers/).
