RELEASE_DEX_PATH := `realpath -m dist/dex/release/classes.dex`
DEBUG_DEX_PATH := `realpath -m dist/dex/debug/classes.dex`

PLUGIN_PY := `grep -ls '^__id__ = ' -- *.py | head -n1`
DIST_PY := "dist/" + file_name(PLUGIN_PY)
DIST_PLUGIN := "dist/" + file_stem(PLUGIN_PY) + ".plugin"

PROFILE_PACKAGE := "org.telegram.messenger"
PROFILE_DATA := `realpath -m perf/simpleperf.data`
SIMPLEPERF_DIR := `ls -d "$(sed -n 's/^sdk.dir=//p' local.properties 2>/dev/null)"/ndk/*/simpleperf 2>/dev/null | sort -V | tail -n1`

# fail early if the tools a recipe needs are not installed
[private]
_require +COMMANDS:
    #!/usr/bin/env bash
    set -euo pipefail

    missing=()
    for cmd in {{ COMMANDS }}; do
        command -v "$cmd" >/dev/null 2>&1 || missing+=("$cmd")
    done

    if [ ${#missing[@]} -ne 0 ]; then
        echo "missing required commands: ${missing[*]}" >&2
        exit 1
    fi

# build dex in debug mode
dex: (_require "java")
    ./gradlew buildDexDebug

# generate i18n files (use added lines without full dex rebuild)
loc: (_require "java")
    ./gradlew generateI18n4kFiles

# embed the dex into the plugin file
embed DEX_PATH=RELEASE_DEX_PATH OUTPUT=DIST_PY SOURCE=PLUGIN_PY: (_require "node" "xz")
    #!/usr/bin/env bash
    set -euo pipefail

    mkdir -p "$(dirname '{{ OUTPUT }}')"

    node tools/embed-assets.mjs \
        --dex '{{ DEX_PATH }}' \
        '{{ SOURCE }}' \
        '{{ OUTPUT }}'

# build the release plugin file
release: (_require "java")
    ./gradlew buildDexRelease
    just embed '{{ RELEASE_DEX_PATH }}' '{{ DIST_PLUGIN }}'

# watch the plugin source and debug DEX, and live-reload on device via extera dev-sync
watch *ARGS: (_require "node" "adb")
    node tools/device.mjs watch \
        '{{ PLUGIN_PY }}' \
        '{{ DEBUG_DEX_PATH }}' \
        {{ ARGS }}

# upload a plugin file to the device once and reload it (default: fresh debug build)
push FILE="": (_require "node" "adb")
    #!/usr/bin/env bash
    set -euo pipefail

    file='{{ FILE }}'
    if [ -z "$file" ]; then
        ./gradlew buildDexDebug
        file=$(mktemp --suffix=.py)
        trap 'rm -f "$file"' EXIT
        just embed '{{ DEBUG_DEX_PATH }}' "$file"
    fi

    node tools/device.mjs push "$file"

# generate new Telegram.jar from updated extera/Ayu-Gram apk
update-apk PATH_TO_APK: (_require "dex2jar")
    #!/usr/bin/env bash
    set -veuo pipefail

    # create task temp dir
    tmp=$(mktemp -d)
    trap 'rm -rf "$tmp"' EXIT

    # copy provided apk into temp dir
    cp {{ PATH_TO_APK }} "$tmp/Telegram.apk"

    # convert apk to jar
    dex2jar -f -o "$tmp/Telegram.jar" "$tmp/Telegram.apk"

    # copy generated jar
    mkdir -p ./libs/
    cp "$tmp/Telegram.jar" ./libs/Telegram.jar

[private]
_require-simpleperf:
    #!/usr/bin/env bash
    set -euo pipefail

    if [ -z '{{ SIMPLEPERF_DIR }}' ]; then
        echo "simpleperf not found: install NDK via Android SDK (sdk.dir in local.properties)" >&2
        exit 1
    fi

# sample CPU call stacks of the running client with simpleperf (needs root on device)
profile SECONDS="10" PACKAGE=PROFILE_PACKAGE: (_require "adb")
    #!/usr/bin/env bash
    set -euo pipefail

    pid=$(adb shell pidof '{{ PACKAGE }}') || { echo "{{ PACKAGE }} is not running" >&2; exit 1; }
    remote=/data/local/tmp/tg-recap-simpleperf.data

    adb shell su -c "simpleperf record -p $pid -g -f 2000 --duration {{ SECONDS }} -o $remote"
    adb shell su -c "chmod 644 $remote"

    mkdir -p "$(dirname '{{ PROFILE_DATA }}')"
    adb pull "$remote" '{{ PROFILE_DATA }}'
    adb shell su -c "rm $remote"

# main-thread plugin frames of the last profile, inclusive time (children) first
profile-report PACKAGE=PROFILE_PACKAGE: _require-simpleperf
    #!/usr/bin/env bash
    set -euo pipefail

    # simpleperf names the main thread by the process cmdline, i.e. the package
    '{{ SIMPLEPERF_DIR }}/bin/linux/x86_64/simpleperf' report \
        -i '{{ PROFILE_DATA }}' \
        --comms '{{ PACKAGE }}' \
        --sort symbol \
        --children \
        2>/dev/null \
        | grep -E '^(Samples|Event count)|Choreographer\.doFrame|n08i40k'

# interactive HTML report (flame graphs per thread) of the last profile
profile-html: _require-simpleperf
    python3 '{{ SIMPLEPERF_DIR }}/report_html.py' \
        -i '{{ PROFILE_DATA }}' \
        -o '{{ without_extension(PROFILE_DATA) }}.html'

# convert the last profile for https://profiler.firefox.com (timeline + flame graph)
profile-gecko: _require-simpleperf
    python3 '{{ SIMPLEPERF_DIR }}/gecko_profile_generator.py' \
        -i '{{ PROFILE_DATA }}' \
        | gzip > '{{ without_extension(PROFILE_DATA) }}.json.gz'

# plugin-only slice of the last profile: per-method table, then speedscope over plugin stacks
profile-focus OPEN="true": _require-simpleperf (_require "node")
    #!/usr/bin/env bash
    set -euo pipefail

    folded='{{ without_extension(PROFILE_DATA) }}.focus.folded'

    node tools/profile-focus.mjs '{{ PROFILE_DATA }}' \
        --simpleperf-dir '{{ SIMPLEPERF_DIR }}' \
        --folded "$folded"

    if [ '{{ OPEN }}' = "true" ]; then
        npx --yes speedscope "$folded"
    fi