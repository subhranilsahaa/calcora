# Calcora

A clean-room scientific calculator written in Kotlin and Jetpack Compose, with
Material 3 wallpaper-derived dynamic color (Monet) on Android 12 and later,
and an original light/dark theme on Android 8–11.

## What's implemented in this initial source release

- Scientific keypad and editable expression input, precedence, right-associative powers,
  implicit multiplication, exact rational arithmetic when supported, approximate decimals,
  complex numbers, degree/radian switching, scientific functions, memory and Ans.
- Local calculation history, copy and recall.
- Interactive 2D function plots (up to four curves), pan and zoom; rotatable 3D wireframe
  surfaces of z=f(x,y).
- Calculus: limited symbolic differentiation and antiderivatives, simplification,
  numerical definite integration, derivatives and two-sided limits.
- Equations: quadratic (including complex roots), linear special case, bracketed numerical roots.
- Matrices: rank, RREF, determinant, inverse, transpose, sum, difference, multiplication,
  and solving a nonsingular square linear system AX=B.
- Vectors, statistics, unit conversion, function tables, integer base conversion,
  and a small scientific constants reference.
- No ads, subscriptions, login, analytics, tracking SDK, or INTERNET permission.

## Build

Requires JDK 17, Android SDK platform 35, Build Tools 35.0.0, and Gradle 8.9.
Open this folder in Android Studio, choose JDK 17, and use the local Gradle 8.9
distribution. If you have Gradle installed, run these commands from this folder:

```sh
gradle wrapper --gradle-version 8.9
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

On Windows, use `gradlew.bat` instead of `./gradlew`.
The debug APK will be under `app/build/outputs/apk/debug/app-debug.apk`.

Alternatively upload the project to a GitHub repository. The included
`.github/workflows/android.yml` installs the Android toolchain, runs the unit tests
and builds the debug APK. Download the `calcora-debug` Actions artifact.

This source was statically inspected, but has not been built or installed in the
authoring environment, which lacks Gradle, Kotlin compiler and the Android SDK.
The included unit tests are unexecuted until a compatible toolchain runs them.
No APK is included in this archive.

## Architecture

- `engine/Expression.kt`: standalone Kotlin expression AST, parser, complex and rational arithmetic.
- `engine/Advanced.kt`: limited symbolic and numerical algorithms, matrices, vectors, statistics, and units.
- `ui/State.kt`: calculation state, local history, angle preference and background evaluation.
- `ui/CalculatorApp.kt`, `GraphScreen.kt`, `ToolsScreen.kt`: Compose screens and controls.
- `MainActivity.kt`: Material 3 dynamic theme and Android entry point.

## Scope and known limitations

This is an original implementation, not a modified CalcES APK or full
CalcES replacement. The uploaded app was statically analyzed for functional
direction; no proprietary source, decompiled bytecode, graphics, manuals,
premium data, keys, or assets are included. Calcora has its own app ID and cannot
replace an installed CalcES instance.

The original APK has evidence of a Symja-based CAS (and Apfloat/Hipparchus).
Calcora instead uses an independently written small Kotlin engine.
This release does not have full CAS feature parity, arbitrary-precision complex
or transcendental evaluation, general symbolic integration, general algebraic
equation solving, advanced distributions/regression, a programming console,
OCR/account-backed services, the original formula book, or a rendered textbook
math editor. Numerical algorithms are approximate and may be inaccurate for
ill-conditioned inputs, discontinuities, singularities, oscillatory functions,
or extreme values. A successful build is a prerequisite for release.
