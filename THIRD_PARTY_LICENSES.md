# Third-party licenses

What Alfodr Launcher is built from, under which license, and which of its code uses it. The launcher itself is under the [GPL-3.0](LICENSE).

The license texts are in the repository and inside the APK, under `assets/licenses`. Versions are those in the build files.

## Engines and models in the APK

| Part | License | Used by |
|---|---|---|
| [llama.cpp](https://github.com/ggml-org/llama.cpp) b13689, with ggml | [MIT](modules/engine/src/main/assets/licenses/llama.cpp-MIT.txt) | `engine`: [`thinker.cpp`](modules/engine/src/main/cpp/thinker.cpp), [`reader.cpp`](modules/engine/src/main/cpp/reader.cpp), [`jni.cpp`](modules/engine/src/main/cpp/jni.cpp) |
| [sqlite-vec](https://github.com/asg017/sqlite-vec) 0.1.9, built with SQLite's public domain header files | [MIT](modules/knowledge/src/main/assets/licenses/sqlite-vec-MIT.txt), or Apache-2.0 | `knowledge`: [`Knowledge.kt`](modules/knowledge/src/main/kotlin/launcher/knowledge/Knowledge.kt), which compares meanings with it |
| [JSON for Modern C++](https://github.com/nlohmann/json) | [MIT](modules/engine/src/main/assets/licenses/nlohmann-json-MIT.txt) | Inside llama.cpp and sherpa-onnx |
| [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) 2.0.4 | [Apache-2.0](modules/engine/src/main/assets/licenses/sherpa-onnx-Apache-2.0.txt) | `engine`: [`Speech.kt`](modules/engine/src/main/kotlin/launcher/engine/Speech.kt), [`SpeechDetector.kt`](modules/engine/src/main/kotlin/launcher/engine/SpeechDetector.kt), [`WakeWord.kt`](modules/engine/src/main/kotlin/launcher/engine/WakeWord.kt) |
| [ONNX Runtime](https://github.com/microsoft/onnxruntime) 1.28.2 | [MIT](modules/engine/src/main/assets/licenses/onnxruntime-MIT.txt), with [notices for its own parts](modules/engine/src/main/assets/licenses/onnxruntime-third-party-notices.txt) | Runs the models for sherpa-onnx |
| [Silero VAD](https://github.com/snakers4/silero-vad), a model | [MIT](modules/engine/src/main/assets/licenses/silero-vad-MIT.txt) | `engine`: [`SpeechDetector.kt`](modules/engine/src/main/kotlin/launcher/engine/SpeechDetector.kt), which hears when you stop talking |
| [KWS Zipformer zh-en 3M](https://github.com/k2-fsa/sherpa-onnx/releases/tag/kws-models), a model | [Apache-2.0](modules/engine/src/main/assets/licenses/sherpa-onnx-Apache-2.0.txt) | `engine`: [`WakeWord.kt`](modules/engine/src/main/kotlin/launcher/engine/WakeWord.kt) |

### Libraries that sherpa-onnx is built with

| Part | License |
|---|---|
| [kaldi-native-fbank](https://github.com/csukuangfj/kaldi-native-fbank), [kaldi-decoder](https://github.com/k2-fsa/kaldi-decoder), [kaldi-hmm-gmm](https://github.com/csukuangfj/kaldi-hmm-gmm), [kaldi_native_io](https://github.com/csukuangfj/kaldi_native_io), [kaldifst](https://github.com/k2-fsa/kaldifst), [OpenFst](https://github.com/csukuangfj/openfst), [simple-sentencepiece](https://github.com/pkufool/simple-sentencepiece) | [Apache-2.0](modules/engine/src/main/assets/licenses/sherpa-onnx-Apache-2.0.txt) |
| [Eigen](https://gitlab.com/libeigen/eigen) | [MPL-2.0](modules/engine/src/main/assets/licenses/eigen-MPL-2.0.txt) |
| [KISS FFT](https://github.com/mborgerding/kissfft) | [BSD-3-Clause](modules/engine/src/main/assets/licenses/kissfft-BSD-3-Clause.txt) |
| [hclust-cpp](https://github.com/csukuangfj/hclust-cpp) | [BSD-2-Clause](modules/engine/src/main/assets/licenses/hclust-cpp-BSD-2-Clause.txt) |
| [utf8proc](https://github.com/JuliaStrings/utf8proc) | [MIT and Unicode](modules/engine/src/main/assets/licenses/utf8proc-MIT.txt) |

## Kotlin and Android libraries in the APK

All are under the [Apache-2.0](modules/engine/src/main/assets/licenses/sherpa-onnx-Apache-2.0.txt) license.

| Part | Used by |
|---|---|
| [Jetpack Compose](https://developer.android.com/jetpack/androidx/releases/compose) with Material 3 | `drawing`: every screen |
| [AndroidX Activity](https://developer.android.com/jetpack/androidx/releases/activity) | `app`: [`MainActivity.kt`](app/src/main/kotlin/launcher/app/MainActivity.kt) |
| [AndroidX SQLite](https://developer.android.com/jetpack/androidx/releases/sqlite) 2.7.1, bundled. [SQLite](https://www.sqlite.org/copyright.html) itself is in the public domain | `knowledge`: [`Database.kt`](modules/knowledge/src/main/kotlin/launcher/knowledge/Database.kt) |
| [AndroidX Core](https://developer.android.com/jetpack/androidx/releases/core) | `drawing`, `files`, `logbook`, `updates` |
| Other [AndroidX](https://github.com/androidx/androidx) libraries, such as Lifecycle and SavedState | Come with Compose and Activity |
| [Kotlin](https://github.com/JetBrains/kotlin) standard library | All Kotlin code |
| [Kotlin coroutines](https://github.com/Kotlin/kotlinx.coroutines) | `contracts`, and through it `app` and the modules |
| [Kotlin serialization](https://github.com/Kotlin/kotlinx.serialization), [JetBrains annotations](https://github.com/JetBrains/java-annotations), [JSpecify](https://github.com/jspecify/jspecify), [Guava ListenableFuture](https://github.com/google/guava) | Come with the libraries above |
| [PdfBox-Android](https://github.com/TomRoush/PdfBox-Android) 2.0.27.0, with Apache PDFBox and FontBox, and with fonts, glyph lists and character maps under [their own terms](modules/extractor/src/main/assets/licenses/pdfbox-android-NOTICE.txt). Without Bouncy Castle, which it only needs for PDFs locked with a certificate | `extractor`: [`Pdf.kt`](modules/extractor/src/main/kotlin/launcher/extractor/Pdf.kt), which reads PDFs |
| [Commons Compress](https://commons.apache.org/proper/commons-compress/), with Commons [IO](https://commons.apache.org/proper/commons-io/), [Lang](https://commons.apache.org/proper/commons-lang/) and [Codec](https://commons.apache.org/proper/commons-codec/) ([notice](app/src/main/assets/licenses/apache-commons-NOTICE.txt)) | `models`: [`Archive.kt`](modules/models/src/main/kotlin/launcher/models/Archive.kt), which unpacks speech models |

Under the MIT license:

| Part | License | Used by |
|---|---|---|
| [jsoup](https://jsoup.org) 1.24.1 | [MIT](modules/extractor/src/main/assets/licenses/jsoup-MIT.txt) | `extractor`: [`Web.kt`](modules/extractor/src/main/kotlin/launcher/extractor/Web.kt), which reads web pages. Its own code for connections isn't used, and isn't in the APK |

## Typefaces in the APK

| Part | License | Used by |
|---|---|---|
| [Bricolage Grotesque](https://github.com/ateliertriay/bricolage) | [OFL-1.1](modules/drawing/src/main/assets/licenses/BricolageGrotesque-OFL.txt) | `drawing`: [`Type.kt`](modules/drawing/src/main/kotlin/launcher/drawing/Type.kt) |
| [Hanken Grotesk](https://github.com/marcologous/hanken-grotesk) | [OFL-1.1](modules/drawing/src/main/assets/licenses/HankenGrotesk-OFL.txt) | `drawing`: [`Type.kt`](modules/drawing/src/main/kotlin/launcher/drawing/Type.kt) |
| [Liberation Sans](https://github.com/liberationfonts/liberation-fonts) | [OFL-1.1](modules/extractor/src/main/assets/licenses/LiberationSans-OFL.txt) | Comes with PdfBox-Android, for PDFs that don't bring their own typefaces |

## Models you can download in Settings

These are not in the APK. They come from their publishers when you ask for them. The list is in [`Offers.kt`](modules/models/src/main/kotlin/launcher/models/Offers.kt).

| Model | License |
|---|---|
| [Qwen3 1.7B](https://huggingface.co/Qwen/Qwen3-1.7B) | Apache-2.0 |
| [Moonshine tiny](https://github.com/moonshine-ai/moonshine), English | MIT |
| [Whisper base](https://github.com/openai/whisper) | MIT |
| [Supertonic 2](https://huggingface.co/Supertone/supertonic-2) | OpenRAIL, which limits some uses |
| [Granite Embedding 97M multilingual R2](https://huggingface.co/ibm-granite/granite-embedding-97m-multilingual-r2), in the [GGUF form by mykor](https://huggingface.co/mykor/granite-embedding-97m-multilingual-r2-GGUF) | Apache-2.0 |
| [Qwen3 Embedding 0.6B](https://huggingface.co/Qwen/Qwen3-Embedding-0.6B-GGUF) | Apache-2.0 |
| [EmbeddingGemma 300M](https://huggingface.co/google/embeddinggemma-300m), in the [GGUF form by ggml-org](https://huggingface.co/ggml-org/embeddinggemma-300M-GGUF) | [Gemma terms of use](https://ai.google.dev/gemma/terms), Google's own, which limit some uses |

## Voice recordings in the repository

These are not in the APK. The recordings in [`docs/voices`](docs/voices) were made by a computer and are of no real person. [The guide](docs/voice-setup.md) adds them to a LocalAI server.

| Part | Made with | License of the model |
|---|---|---|
| British Claire, three recordings | [Qwen3-TTS 12Hz 1.7B VoiceDesign](https://huggingface.co/Qwen/Qwen3-TTS-12Hz-1.7B-VoiceDesign) | Apache-2.0, which makes no claim to what the model makes |

## Only for building and testing

These are not in the APK.

| Part | License | Used for |
|---|---|---|
| [Gradle](https://github.com/gradle/gradle), with its wrapper in [`gradle/wrapper`](gradle/wrapper) | Apache-2.0 | Building |
| [Android Gradle plugin](https://developer.android.com/build) and the Kotlin plugins | Apache-2.0 | Building |
| [rusqlite](https://github.com/rusqlite/rusqlite) 0.36.0 | MIT; SQLite's header files in it are in the public domain | Building sqlite-vec |
| [JUnit 4](https://github.com/junit-team/junit4) | EPL-1.0 | Tests |
| [Robolectric](https://github.com/robolectric/robolectric) | MIT | Tests on a simulated phone |
| Compose UI test, coroutines test | Apache-2.0 | Tests |
| [JSON-java](https://github.com/stleary/JSON-java) (`org.json`) | Public domain | Tests, and compiling modules without Android; the phone has its own |
