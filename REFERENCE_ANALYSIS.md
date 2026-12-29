# Reference APK: static analysis

Reference: user-supplied CalcES v7.7.8.345 (Premium).apk.
SHA-256: 9a76dfbfc403bc1272123be95dde2e8ad320a625478b133acb3459f949e25e14

Static inspection only; the APK was not installed or executed.

| Property | Finding |
|---|---|
| Package | advanced.scientific.calculator.calc991.plus |
| Manifest version | 7.7.8.345 / 20261210 |
| Minimum SDK | 24 |
| Target SDK | 28 (compile SDK 34) |
| Archive | 5,723 entries, roughly 39 MB |
| Code | 9 DEX files, 45,694 class definitions, 270,210 defined methods |
| Native libraries | No .so entries |
| Obfuscation | Extensive class/method renaming; DEX source names stripped |
| Signature | APK v2 and v3 blocks detected; v2 cryptographic signature and content digest verified |
| Certificate | Subject/issuer C=IN; SHA-256 3b61c2a82aff9f7652ffe0b04be3c8f248b5e1aa7063f1a3846f0cf5c778628a |

The signing certificate's relationship to the official publisher is not
verified. The filename is not proof that the APK is legitimate or safe.

## Engine evidence

- Symja: explicit Symja-android, SymjaOutput, SymjaAstToExpression, matheclipse
  identifiers, and an EvalEngine evaluation-loop error are retained in DEX.
  Static call references trace an AST conversion bridge and evaluator.
- Apfloat: arbitrary-precision arithmetic markers and error messages.
- Hipparchus: complex package and numerical library markers.
- Rubi: integration-rule vocabulary in DEX.
- JLaTeXMath: named Android view and bundled font resources.
- Plotly: plotting template files and JavaScript references; separate graph
  activities for 2D and 3D.

The reference APK also includes familiar AndroidX, Kotlin support, Google
Play billing, Firebase, ML Kit text recognition, and advertising SDK artifacts.
The app requests network, camera, ad-related and storage permissions.
Presence of a dependency or permission alone does not prove runtime behavior.

## Calcora design

This information defined the feature categories and informed the clean-room
architecture. Monet theming and original Compose screens replace the reference
UI. The independent Kotlin engine does not reuse the reference binary or its
assets. The reference's advertising, billing, analytics, OCR login, and account
features are intentionally absent. Advanced CAS and local printed-text OCR are independently
implemented through licensed libraries. No premium features were patched or unlocked.
