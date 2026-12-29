# Calcora

A clean-room scientific calculator written in Kotlin and Jetpack Compose,
with Material 3 wallpaper-derived dynamic color (Monet) on Android 12 and later
and an original light/dark theme on older Android releases. No ads, subscriptions
or account requirements.

## Features

- Adaptive, non-scrolling scientific keypad, cursor controls, live calculation previews,
  optional system keyboard, exact rational arithmetic, complex numbers, degrees/radians,
  Ans, memory, and local history.
- Chart-first graphing: Cartesian, parametric, polar, implicit equations and inequalities,
  point/scatter series, and up to three rotatable 3D surfaces. Up to eight 2D series,
  adjustable a/b/c parameters, custom intervals, grid/axis toggles and detail levels.
  Independent radian/degree setting, equal-scale 2D axes, pinch zoom, inertial pan,
  trace, fit/reset, landscape side panel and distraction-free chart mode.
- Cached, overscanned adaptive sampling on a worker thread and native Canvas paths;
  3D mesh generation is independent of camera movement. Saved graph workspaces and
  a built-in equation gallery, all stored locally. Export plots as PNG.
- Graph-specific value tables, numerical roots, intersections, slopes, extrema and
  signed integrals. Numerical methods may miss roots or discontinuities.
- Symbolic derivative, integral, simplification, numerical integral, derivative and limits.
- Offline computer algebra through the independently licensed Symja library, with a
  mathematical function allowlist and a dedicated exact/precision evaluation screen.
- Polynomial expansion, numerical factorization and roots; quadratic and
  bracketed numerical equations.
- Matrix rank, RREF, inverse, determinant, transpose, operations, linear systems,
  eigensystems and SVD.
- Vector operations, descriptive statistics, linear regression, eight probability
  distributions, decimal/binary/octal/hexadecimal conversion and bitwise operations.
- Prime factorization, DMS conversion, complex polar form, scientific constants,
  unit conversion and function tables.
- Math notebook with shared session variables and functions, including
  multi-statement calculations.
- Original searchable math, physics and chemistry formula reference; periodic
  table, molar mass, and chemical equation balancing.
- Bundled on-device Latin text recognition from an image or camera preview.

The app explicitly removes Internet, network state and advertising ID permissions
from the merged manifest. CI checks that the finished APK has no Internet permission.

## Build

Requires JDK 17, Gradle 8.9, Android SDK platform 35 and Build Tools 35.0.0.
Open this folder in Android Studio or use:

```sh
gradle wrapper --gradle-version 8.9
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

On Windows use `gradlew.bat`. The APK is in
`app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions also builds,
tests, verifies the signature and uploads the debug APK. Download the
`calcora-debug` artifact from a successful Actions run.

## Scope and limitations

This is an independent, original implementation, not a modified CalcES APK.
Calcora uses its own Kotlin expression engine, Apache Commons Math for numerical
work, and the independent Symja library for symbolic mathematics, not proprietary
reference binaries. It does not yet implement every CAS function, arbitrary graph
types, every formula, a structural typeset math editor, a fully general programming
language, or specialized mathematical OCR. Some advanced symbolic calculations
may remain unevaluated or exceed the supported precision and execution limits.
The on-device recognition engine is optimized for printed text rather than
handwritten mathematical notation. Numerical roots, limits and integration require
well-conditioned inputs and should be independently checked for critical work.
The notebook's variables and functions last for the current app process.
CI includes a compact-screen Android emulator test and screenshots.
Physical-device UI and OCR validation are still required.

## Third-party components

- Symja matheclipse-core 3.1.1 — LGPL v3; exact source and relinking information
  are in THIRD_PARTY_NOTICES.txt and app/src/main/assets/licenses.

- Apache Commons Math 3.6.1 — Apache License 2.0:
  https://commons.apache.org/proper/commons-math/
- Google ML Kit bundled Latin text recognition 16.0.1 — on-device:
  https://developers.google.com/ml-kit/terms
- AndroidX, Jetpack Compose, Kotlin and Kotlin coroutines: their respective
  open-source licenses.
