# Third-party components

## AndroidLibXrayLite / Xray-core
Paradise VPN Android bundles a rebuild of [AndroidLibXrayLite v26.11.26](https://github.com/2dust/AndroidLibXrayLite/releases/tag/v26.11.26) in `app/libs/libv2ray-paradise.aar`. This build upgrades Gorilla WebSocket and `golang.org/x/crypto` to address GO-2026-6278 and GO-2026-5932.

The upstream source archive, checksums and Go module versions are pinned in [third_party/android-libxraylite](third_party/android-libxraylite). To rebuild the AAR on Linux, put Go 1.27.4 and a JDK on PATH, set `ANDROID_HOME` to an Android SDK with a platform installed, and use Android NDK r29. Set `ANDROID_NDK_HOME` if the NDK is outside the SDK directory. Run `bash third_party/android-libxraylite/build.sh` from the project root.

AndroidLibXrayLite repository: `2dust/AndroidLibXrayLite`
License declared by the project: LGPL-3.0.

Before distributing a production APK/AAB, review and satisfy the license obligations of AndroidLibXrayLite, Xray-core and all transitive native components used by the final binary.


## Geo routing data

`geoip.dat` and `geosite.dat` are carried over from the verified upstream AndroidLibXrayLite AAR. The upstream release obtains this data from Loyalsoldier v2ray-rules-dat. Review upstream licensing before distribution.
