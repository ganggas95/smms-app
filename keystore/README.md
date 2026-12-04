# Debug keystore

`debug.keystore` is the shared **debug-only** signing key used by this project so builds are
reproducible on machines where `~/.android` is not writable (sandboxed agents, CI containers).
It is not a release key and must never be used to sign a production APK.

- Alias: `androiddebugkey`
- Store/key password: `android`
- Validity: 10,000 days

Release signing will use a separate keystore supplied through `keystore.properties`, which is
git-ignored.
