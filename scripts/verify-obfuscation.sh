#!/usr/bin/env bash
#
# Asserts that the `release` build really is obfuscated, and that what must survive R8 did.
# Run after `./gradlew assembleRelease`; used by the "Minified Release" job in
# .github/workflows/pr.yml and by .github/workflows/release.yml.
#
# Why: isMinifyEnabled/isShrinkResources (app/build.gradle.kts) and the rules in
# app/proguard-rules.pro (plus every module's consumer-rules.pro) can regress silently (a stray
# blanket -keep, minification switched off) and the build still succeeds. Only the mapping file
# shows what R8 actually did.
set -euo pipefail

readonly APP_PACKAGE_PREFIX="org.neteinstein.wifidoctor."

# Classes the system instantiates by the name written in the manifest. AGP keeps them; if one is
# renamed the app crashes on launch.
readonly KEPT_CLASSES=(
    "org.neteinstein.wifidoctor.WifiDoctorApplication"
    "org.neteinstein.wifidoctor.MainActivity"
)

# Navigation 3 saves the back stack with kotlinx.serialization and, after process death, restores
# each route through its generated `serializer()` (on the object itself for `data object` routes,
# on the Companion for classes). If R8 renames or strips it, restoring the app state crashes.
readonly SERIALIZABLE_ROUTES=(
    "org.neteinstein.wifidoctor.feature.dashboard.navigation.DashboardRoute"
    "org.neteinstein.wifidoctor.feature.networks.navigation.NetworksRoute"
    "org.neteinstein.wifidoctor.feature.networks.navigation.NetworkDetailRoute\$Companion"
    "org.neteinstein.wifidoctor.feature.mynetworks.navigation.MyNetworksRoute"
    "org.neteinstein.wifidoctor.feature.settings.navigation.SettingsRoute"
    "org.neteinstein.wifidoctor.feature.tracker.navigation.SignalTrackerRoute\$Companion"
    "org.neteinstein.wifidoctor.feature.devices.navigation.DevicesRoute"
    "org.neteinstein.wifidoctor.feature.networks.navigation.ScanLogRoute"
    "org.neteinstein.wifidoctor.feature.signal.navigation.SignalMeterRoute"
    "org.neteinstein.wifidoctor.feature.signal.navigation.InterferenceRoute"
    "org.neteinstein.wifidoctor.feature.survey.navigation.SiteSurveyRoute"
    "org.neteinstein.wifidoctor.feature.router.navigation.RouterRoute"
)

failures=0

fail() {
    echo "::error::$1"
    failures=$((failures + 1))
}

# A class line in mapping.txt is unindented: "<original> -> <obfuscated>:". Members are indented,
# so anchoring on the package prefix at the start of the line matches classes only.
count_renamed_classes() {
    awk -F' -> ' -v prefix="$1" '
        index($0, prefix) == 1 && NF == 2 {
            obfuscated = $2
            sub(/:$/, "", obfuscated)
            if (obfuscated != $1) renamed++
        }
        END { print renamed + 0 }
    ' "$2"
}

verify_mapping() {
    local mapping="$1"
    local variant
    variant="$(basename "$(dirname "$mapping")")"

    local renamed
    renamed="$(count_renamed_classes "$APP_PACKAGE_PREFIX" "$mapping")"
    if [ "$renamed" -eq 0 ]; then
        fail "$variant: no ${APP_PACKAGE_PREFIX}* class was renamed - the release build is not obfuscated. Check isMinifyEnabled in app/build.gradle.kts and for an over-broad -keep in the proguard rules."
    else
        echo "  $variant: $renamed obfuscated app classes"
    fi

    local kept
    for kept in "${KEPT_CLASSES[@]}"; do
        if grep -qxF "$kept -> $kept:" "$mapping"; then
            echo "  $variant: kept $kept"
        else
            fail "$variant: $kept was renamed or removed - the system cannot instantiate it from the manifest."
        fi
    done

    # The class may be renamed, but within its block of indented member lines `serializer()` must
    # still exist under its original name.
    local route
    for route in "${SERIALIZABLE_ROUTES[@]}"; do
        if awk -v cls="$route -> " '
            index($0, cls) == 1 { inside = 1; next }
            inside && /^[^ #]/ { exit }
            inside && /KSerializer serializer\(\)/ && / -> serializer$/ { found = 1; exit }
            END { exit !found }
        ' "$mapping"; then
            echo "  $variant: kept ${route}.serializer()"
        else
            fail "$variant: ${route}.serializer() was renamed or removed - the navigation back stack cannot be restored. Check app/proguard-rules.pro."
        fi
    done
}

mappings=()
while IFS= read -r line; do
    mappings+=("$line")
done < <(find app/build/outputs/mapping -mindepth 2 -maxdepth 2 -name mapping.txt -path '*elease/*' | sort)

if [ ${#mappings[@]} -eq 0 ]; then
    echo "::error::No release mapping.txt found under app/build/outputs/mapping/. Run './gradlew assembleRelease' first; if it did run, R8 produced no mapping, which means the build is not being minified."
    exit 1
fi

for mapping in "${mappings[@]}"; do
    verify_mapping "$mapping"
done

if [ "$failures" -ne 0 ]; then
    echo "::error::Obfuscation verification failed with $failures problem(s)."
    exit 1
fi

echo "Obfuscation verified across ${#mappings[@]} release variant(s)."
