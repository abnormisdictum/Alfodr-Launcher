#!/bin/sh
# Prints an edition's file name: version, a fingerprint of every file that goes into the app, and the edition.
# The same code always gets the same name, so a finished APK can be found again instead of built again.
version=$(sed -n 's/^versionName=//p' gradle.properties)
code=$(git ls-files --stage -- . ':(exclude).github' ':(exclude)docs' ':(top,exclude,glob)*.md' | sha256sum | cut -c1-12)
echo "LocalAI-Launcher-$version-$code-$1.apk"
