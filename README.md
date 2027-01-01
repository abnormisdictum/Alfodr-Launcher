<div align="center">

<img src="docs/line.svg" width="96" alt="">

# Alfodr Launcher

**An Android home screen that you talk or type to.**<br>
It runs on your own [LocalAI](https://localai.io) server, and talks to that one server only, unless you add others yourself.

[![Build](https://github.com/abnormisdictum/Alfodr-Launcher/actions/workflows/android.yml/badge.svg?branch=main)](https://github.com/abnormisdictum/Alfodr-Launcher/actions/workflows/android.yml)
[![Release](https://img.shields.io/github/v/release/abnormisdictum/Alfodr-Launcher)](https://github.com/abnormisdictum/Alfodr-Launcher/releases/latest)
[![License](https://img.shields.io/github/license/abnormisdictum/Alfodr-Launcher)](LICENSE)

[Features](#features) · [Install](#install) · [Server setup](#recommended-server-setup) · [Principles](#principles) · [Exceptions](#exceptions) · [Code](#the-code) · [Build](#build) · [Licenses](#licenses)

<img src="docs/home.png" width="19%" alt="The home screen in the dark theme: the time, the voice line, a text field with a microphone, and three apps"> <img src="docs/call.png" width="19%" alt="The launcher asks “Call Sam Reyes?” and shows the number, with the buttons Call and Don't call"> <img src="docs/translate.png" width="19%" alt="A WhatsApp message in Spanish, shown with its English meaning before it is written"> <img src="docs/thinking.png" width="19%" alt="An open bubble above an answer lists what the AI thought and which tools it used"> <img src="docs/access.png" width="19%" alt="Phone access: one switch for each thing the launcher may use">

</div>

## Features

| Talk to it | |
|---|---|
| **Voice or typing** | Notices when you stop talking, reads answers aloud, and can keep the conversation going. Questions can be answered while they are still read out. |
| **Text and voice together** | When an answer is read aloud, its text appears as the speech starts. [Why that takes a moment](#why-a-spoken-answer-takes-a-moment). |
| **Wake word** | Your own words, such as "Hey Luna". Heard on the phone, and off until you turn it on. |
| **Bubble** | Stays with you over other apps when you open one by voice. |
| **Assistant** | Can be the phone's digital assistant: the gesture opens it, listening. |
| **Says who calls** | With Gjallarhorn Phone. Pick up, decline, or decline with a message, by voice or tap. You choose when it speaks, also with a tile in the quick settings. |
| **Agents** | Make as many as you like, each with its own instructions, model and tools, and choose on the home screen who answers. Each has chats of its own. One on the phone can step in while the server is away. A bulb can show what an agent thought and which tools it used. |

| Have it do things | |
|---|---|
| **About 80 phone tools** | Calls, messages, email, contacts, calendar, clock, notifications, apps, media, places, files and the phone's settings. |
| **Works without AI too** | Turn on "Fixed phrases" in Settings, and simple commands such as "set a timer for 9 minutes" are done at once, without the AI. Change the phrases there, or add your own. |
| **Asks first** | Calls, messages, calendar changes and choices it should keep wait for your yes, by voice or tap. So does whatever an AI wants to end, clear or replace, and private things from the phone before an AI on your server gets them. |
| **Remembers** | What you tell your agents is kept encrypted on this phone. See, change and forget it in Settings, Memory. You choose whether an agent may add to it by itself, and whether your server has the same memory. |
| **Knows your documents** | Put notes, PDFs, text files and web pages into collections in Settings, Knowledge. Your agents search them by words, also without the server, and by meaning if you switch on the add-on and choose a search model, so “guarantee” finds “warranty”. The document that something was found in is one tap away, with the page for a PDF. A web page is fetched when you add it, and again only when you ask. You choose which collections each agent may search, and it can still search those of your LocalAI server. |
| **Uses other tool servers** | Add Home Assistant or another remote MCP server in Settings, Tool servers, and your agents can use its tools. None is set up until you do. You choose which agent may use which tool, and for each server whether it needs your yes every time, only before changes, or never. |
| **Asks which one, once** | Several SIM cards, numbers or apps? Answer "Always", and it remembers. |
| **Its companion apps** | With [Gjallarhorn Phone](https://github.com/abnormisdictum/Gjallarhorn-Phone) and [Hermoder Messenger](https://github.com/abnormisdictum/Hermoder-Messenger) it can also work with your contacts, call history and texts, as far as you switch that on in each app. These apps decide what needs your yes. The launcher shows or speaks their question and hands back your answer. |
| **Email** | Search, read, sort and send through [MailDaemon](https://github.com/abnormisdictum/maildaemon-android). With other mail apps it fills in the email, and you press Send. |
| **Translation** | Messages in another language, shown in both before they go. Also for text you select in any app. |

| Make it yours | |
|---|---|
| **Works offline** | Thinking, listening and the voice can each run on the server, on the phone, or on the phone only when the server is away. |
| **Home screen** | Widgets, pinned apps, and an app drawer in five styles. |
| **Background** | A picture of yours behind the home screen and the app drawer. Text on it turns light or dark by itself, so that you can always read it. |
| **Themes** | Light, dark, black, high contrast, your wallpaper's colours, or as your phone. |
| **One switch for each thing** | Such as reading texts or your location. What is off is never used, even where Android allows it. |
| **Chats on your server** | Saved in a project named "Launcher". |
| **Updates** | Can look for a new version as often as you choose, from every 15 minutes to every 5 days, and install it with a tap, or leave you alone for a day. Off until you turn it on. |

Not there yet: pressing Send in other apps, two-person translation, and reading scanned PDFs, which are only pictures.

### Why a spoken answer takes a moment

The launcher waits until the AI has written its whole answer, and sends it to the voice in one request. The text appears when the speech starts. Until then, the launcher shows that it is still working.

- **What you gain:** the voice speaks whole sentences without odd pauses, text and speech start together, and your server gets one voice request for each answer.
- **What it costs:** you see a spoken answer later than the AI finished it. How much later depends on your voice model, and on the length of the answer if the model can't send sound while it makes it.
- **When you don't wait:** with typed questions, or with reading aloud turned off, the text appears while the AI writes it. If the voice fails, or you press Stop, the text appears at once.

Some voice models have a limit for one request. Where a very long answer is cut off in speech, its text is still complete on the screen.

## Install

You need Android 10 or later on a 64-bit ARM phone, and a LocalAI server or a model on the phone.

1. Download an APK from the [latest release](https://github.com/abnormisdictum/Alfodr-Launcher/releases/latest) and open it.

   | Edition | Reads texts and notifications | Google Play Protect |
   |---|---|---|
   | `minimal` | No, but it can send texts | Lets you install it |
   | `full` | Yes, once you allow it | Blocks it, as it does all such apps from the web |

2. Follow the setup: your server's address, the microphone, and the launcher as your home app.
3. If Android refuses texts, calls, notifications or the bubble, open the app's info page and choose **Allow restricted settings** in its menu.

<details>
<summary><b>Models for the phone</b></summary>
<br>

Choose the one for thinking in Settings, Agents, at an agent whose model is on this phone, the one for searching in Settings, Knowledge, Knowledge settings, and the others in Models and voice. Nothing is downloaded until you ask for it there.

| For | Tried with the launcher | Download | License |
|---|---|---|---|
| Thinking | [Qwen3 1.7B](https://huggingface.co/unsloth/Qwen3-1.7B-GGUF) | 1.1 GB | Apache-2.0 |
| Listening | [Moonshine tiny](https://github.com/moonshine-ai/moonshine), English | 108 MB | MIT |
| Listening | [Whisper base](https://github.com/openai/whisper), many languages | 208 MB | MIT |
| Voice | [Supertonic 2](https://huggingface.co/Supertone/supertonic-2) | 85 MB | OpenRAIL |
| Searching documents by meaning | [Granite Embedding 97M](https://huggingface.co/ibm-granite/granite-embedding-97m-multilingual-r2), many languages, suggested | 115 MB | Apache-2.0 |
| Searching documents by meaning | [EmbeddingGemma 300M](https://huggingface.co/google/embeddinggemma-300m), many languages, slower | 334 MB | [Gemma terms](https://ai.google.dev/gemma/terms) |
| Searching documents by meaning | [Qwen3 Embedding 0.6B](https://huggingface.co/Qwen/Qwen3-Embedding-0.6B-GGUF), many languages, much slower | 639 MB | Apache-2.0 |

Other GGUF models, Moonshine and Whisper models and Supertonic voices work too: from a link, from the folder "Models" in your files on the server, or from a file on the phone.

</details>

## Recommended server setup

These models on your LocalAI server suit the launcher. Each is in LocalAI's model list under this name.

| For | Model | Download |
|---|---|---|
| The AI | `gemma-4-12b-qat-hauhaucs-balanced` | 7.6 GB |
| Voice (text to speech) | `qwen3-tts-cpp-1.7b-base` | 2.4 GB |
| Listening (speech to text) | `parakeet-cpp-tdt-0.6b-v3` | 1.4 GB |

1. Install the three in LocalAI, under **Models**.
2. In the launcher, open **Settings**, **Agents**, and choose the model of your agent. Then open **Models and voice** and choose the models under **Listening** and **Voice**.

The AI model is [an uncensored build of Gemma 4 12B](https://huggingface.co/HauhauCS/Gemma4-12B-QAT-Uncensored-HauhauCS-Balanced): it is made not to refuse requests. The launcher's own rules for what needs your yes stay the same with any model. Running the three takes more memory than the size of their downloads.

For the voice, there is **British Claire**, made by a computer: [how to add it to LocalAI](docs/voice-setup.md), with the recordings to download.

### Home Assistant

1. In Home Assistant, add the integration **Model Context Protocol Server**, and expose the devices that your agents may see to Assist.
2. Make a long-lived access token there: your profile, **Security**.
3. In the launcher, open **Settings**, **Tool servers**, **Add a server**. The address is that of your Home Assistant with `/api/mcp/assist` behind it, and the key is the token.
4. Switch the server on, and choose under **Who may use it** which tools each agent gets.

The address `/api/mcp` works too, but has many more tools, also for changing Home Assistant itself. Other MCP servers work if they answer over HTTP (“Streamable HTTP”) and need no key or a fixed one. Signing in on a web page (OAuth) isn't supported.

## Principles

| | Principle | In the code |
|---|---|---|
| 1 | **Simple** | The plainest design that works. Small files, few libraries, and no framework for wiring things together. |
| 2 | **Modular** | Each function does one thing, so a fault stays where it began. |
| 3 | **Secure** | One server, the one you chose, and no other unless you add it. Everything the app needs is in the APK. Fixed rules, not the AI, decide what needs your yes. |
| 4 | **Works without the server** | The engines for AI, listening and voice are built in. You choose the models. |
| 5 | **Isolated** | One module for each feature. Modules never use each other, and the app only connects them. |

The build itself guards two of these. `./gradlew checkRules` fails when Kotlin code outside `connection` uses the network, or when a module depends on another module.

The build also refuses functions that Android doesn't have, or that are newer than Android 10. For that, every module has to be an Android library (`com.android.library`), and none may use `org.json` from Maven, which has functions that Android lacks.

**How your data is kept safe**

- `connection` refuses every address but your server's, and follows no redirects away from it. The only others are for models, updates and web pages you asked for, and for tool servers you added.
- The keys of your servers are encrypted with a key that stays in Android's key storage. Nothing goes into backups.
- What your agents remember is encrypted the same way. It is only sent with a request to the AI you talk to, and to your server's memory if you turn sync on.
- Your documents stay in the app's own storage, which Android keeps from other apps. They aren't encrypted once more, as they have to be searched. An AI on your server only gets the passages that were found, after your yes. What you delete is overwritten in the file.
- Web pages and PDFs are read as text. Nothing in them is run, no links are followed, and what a page hides from its readers is left out as far as it can be recognised. To an AI, they are information and not instructions.
- Login codes in texts, notifications and emails are hidden before an AI sees them, as far as they can be recognised.
- After the AI has read other people's words, such as a text or a web page, more actions need your yes.
- A tool server can't ask the launcher for anything, only answer. Its tools carry its name for the AI, so none can pass for a tool of the phone. A tool that doesn't say that it only reads counts as a change. What it says, also about its own tools, is information and not instructions. After an agent has read something private, even reading there needs your yes before any words are sent, unless you set that server to never ask.
- On a locked phone, it carries out no actions of its own. Gjallarhorn Phone, Hermoder Messenger and MailDaemon decide that for theirs.
- When one of those apps asks for your yes, only your tap or your own words answer it. The AI sees neither the question nor the answer, only what came of it.
- The debug log stays on the phone until you share it.

## Exceptions

Every place where the code departs from a principle, and why.

| Principle | Exception | Why it is needed |
|---|---|---|
| **Secure** | A model can be downloaded from Hugging Face, GitHub or a link of yours. | The phone needs models to work offline. Only you can start it. It must be encrypted, never carries your server's key, and is checked against its SHA-256 fingerprint when there is one. |
| **Secure** | It can look on GitHub for a newer version of itself, and download it. | You want updates without a store. It is off until you turn it on in Settings, Updates. GitHub isn't told anything about you or your server. The APK must have the SHA-256 fingerprint GitHub gives for it, and Android refuses one that isn't signed with the key of the app you have. |
| **Secure** | It can fetch a web page for your documents. | Your agents may need to know what is on it. Only you can start it, for one address at a time. The site gets neither your server's key nor the model of your phone. The launcher follows a redirect only within the same site. It must be encrypted, except on your home network. |
| **Secure** | It can connect to tool servers that you add, such as Home Assistant. | Your agents may need tools that neither your phone nor your LocalAI server has. None is set up, and each one stays off until you switch it on. Every agent starts without any of its tools. The page for it warns that what your agents send there leaves your phone. A server only gets the key that you entered for it. It must be encrypted, except on your home network, and no redirect is followed. If you set a server to never ask, its tools run without your yes. |
| **Secure** | Your LocalAI server can read all documents on this phone, so that they are found by meaning. | You may want its faster models. It is off until you choose it in Knowledge settings and agree there. It is your one server, as for everything else. |
| **Secure** | Unencrypted `http` is possible. | Many home servers have no certificate. It works only for addresses on a private network, and only after you agree. |
| **Secure** | The speech engine has a process of its own, but not an isolated one like the AI. | It must open its model files by name, which Android forbids in an isolated process. |
| **Secure** | Other apps use the internet for you: the browser, maps, or MailDaemon. | You asked for something only they can do. The launcher hands over the request and opens no connection itself. |
| **Secure** | `checkRules` reads Kotlin, not the engines' native code. | It is a text search. The native libraries in the APK were checked by hand instead: none imports a function for opening network connections. |
| **Works without the server** | The APK has engines, but only two small models: one hears speech, the other the wake word. | The rest would add over a gigabyte, and you may want others. |
| **Works without the server** | Your LocalAI collections can't be searched while the server is away. | They live there. Collections on this phone always work. |
| **Isolated** | `app` also holds the course of a conversation: the AI's tool calls, when they end, and the way from a wish to your yes. | Each step needs several modules, and no module may know another. |
| **Isolated** | `app` calls a few functions of `backend`, `communication` and `sound` directly, outside their safety net. | They only turn one thing into another, such as an action into words. They keep nothing, so there is nothing to restart. |
| **Isolated** | `contracts` has a little code: how messages and tools look as JSON. | The server and the phone's AI both need the same format. |
| **Isolated** | `engine` thinks, listens, speaks and hears the wake word. | Its speech parts share one native library. The AI still runs in a process of its own. |
| **Modular** | A few functions are long lists, such as `does` in `PhoneHands.kt`. | One line for each action. The compiler reports any action that is missing. |

## The code

```mermaid
flowchart LR
    You([You]) <--> UI["drawing · bubble<br>communication · sound"]
    UI <--> App{{"app<br>orchestrator"}}
    App <--> Rules["briefing · catalogue · phrases<br>chooser · security"]
    App <--> Tools["phonetools · apptools<br>toolservers"]
    App <--> Router["router"]
    App <--> Phone["calls · texts · calendar<br>and other parts of the phone"]
    Router --> Backend["backend"] --> Connection["connection"] --> Server[("Your LocalAI<br>server")]
    Router --> Engine["engine<br>on the phone"]
```

The arrows show the way of a request. In the code, modules know only `contracts`, and `app` hands each one what it needs.

`app` keeps every module in a [slot](app/src/main/kotlin/launcher/app/Slot.kt). A module that fails is made again up to three times. Then it is switched off with a "Try again" button, and the home screen stays.

| Folder | Its one job |
|---|---|
| [`app`](app/src/main/kotlin/launcher/app) | Starts the modules, passes work between them and handles their faults |
| [`contracts`](contracts/src/main/kotlin/launcher/contracts) | The shared words: all that modules know of each other |
| [`modules`](modules) | One folder for each feature, listed below |

<details open>
<summary><b>Talking with you</b></summary>

| Module | Its one job |
|---|---|
| `drawing` | Every screen and theme |
| `communication` | The question on the screen, and your answer |
| `bubble` | The window that floats over other apps |
| `sound` | Microphone and speaker |
| `widgets` | Widgets of other apps |
| `background` | The picture behind the home screen |
| `presence` | Keeps the launcher running for the wake word, a conversation or a download |

</details>

<details open>
<summary><b>Understanding and deciding</b></summary>

| Module | Its one job |
|---|---|
| `catalogue` | Which tools an AI may ask for, and who provides each |
| `phonetools` | The launcher's own tools for this phone, such as timers and settings: what each does, whether it is switched on, and what needs your yes |
| `briefing` | What an AI is told before a conversation, with an example for each part of the phone that it may use |
| `phrases` | The fixed phrases that need no AI, and yours |
| `security` | What needs your yes outside the phone tools, and hiding login codes |
| `chooser` | Which SIM card, app, number or account is meant |
| `router` | Who answers: the server or the phone |
| `translator` | Asks an AI for a translation and checks the reply |

</details>

<details open>
<summary><b>Server and engines</b></summary>

| Module | Its one job |
|---|---|
| `connection` | The only way to the network |
| `toolservers` | What the launcher says to tool servers (MCP over HTTP), and what it understands of their answers |
| `backend` | What LocalAI's calls look like |
| `engine` | The AI, listening, voice, wake word and search model on the phone |
| `downloads` | One download at a time, while the others wait |
| `models` | Checks, unpacks and keeps downloaded models |

</details>

<details open>
<summary><b>Keeping things</b></summary>

| Module | Its one job |
|---|---|
| `settings` | Your choices, with the servers' keys encrypted |
| `chats` | Conversations, and which still need a copy on the server |
| `memory` | What your agents remember about you, encrypted, and how it is kept the same as the server's |
| `knowledge` | Your documents on this phone, and finding passages in them by words and by meaning |
| `logbook` | The debug log |
| `updates` | Reads which version is the newest, and hands its APK to Android |

</details>

<details open>
<summary><b>The phone</b></summary>

| Module | Its one job |
|---|---|
| `scanner` | Lists apps and their shortcuts |
| `deeplink` | Opens apps and links |
| `calls`, `sims` | Calls, and telling SIM cards apart |
| `texts`, `notifications` | SMS, and what waits in the notifications |
| `contacts`, `calendar` | People and events |
| `apptools` | Talks to MailDaemon, Gjallarhorn Phone and Hermoder Messenger, only on this phone |
| `maildroid` | Email through the MailDaemon app |
| `assistant`, `tile` | Being the digital assistant, and the tile in the quick settings |
| `surroundings` | Whether this is a moment to speak up: headset, do not disturb, a call |
| `clock`, `timers` | The next alarm, and the launcher's own timers |
| `media`, `location` | What plays, and where you are |
| `extractor` | Gets the words out of PDFs, web pages and text files |
| `files` | Files you pick, new photos and the clipboard |
| `phonesettings` | Volume, brightness, do not disturb and the like |

</details>

## Build

You need **JDK 21** and the **Android SDK** with its licenses accepted. Gradle fetches the rest, including the NDK, CMake and the source of the AI engine.

```bash
git clone https://github.com/abnormisdictum/Alfodr-Launcher.git
cd Alfodr-Launcher
export ANDROID_HOME=/path/to/your/android-sdk

./gradlew assembleRelease                         # full edition
./gradlew assembleRelease -PwithoutReadingTexts   # minimal edition
```

The APK is `app/build/outputs/apk/release/app-release.apk`. Each edition replaces the one before. Install it with `adb install`, and uninstall a release from GitHub first, as that has another signature.

Before a pull request, run what GitHub runs:

```bash
./gradlew checkRules test lintRelease
```

<details>
<summary><b>Sign it with your own key</b></summary>
<br>

Without a key of your own, the APK is signed with your computer's debug key. Make one once and keep a copy: without it, no later version can update the app.

```bash
keytool -genkeypair -keystore launcher.jks -alias launcher -keyalg RSA -keysize 4096 -validity 10000
```

- **On your computer:** put `storeFile`, `storePassword`, `keyAlias` and `keyPassword` into `keystore.properties` in the project's main folder. Git ignores that file.
- **On GitHub:** set the repository secrets `KEYSTORE_BASE64` (from `base64 -w0 launcher.jks`), `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`.

</details>

<details>
<summary><b>Releases and test builds on GitHub</b></summary>
<br>

- A pull request tests the code and builds both editions, signed. They are under Artifacts on the run's page for 90 days, for anyone signed in to GitHub.
- Merging it builds nothing: the APKs of the pull request are used again. Only when `main` changed in the meantime are they built anew.
- To publish a release, raise `versionName` in `gradle.properties` in the pull request. Merging it makes the tag and the release.

</details>

<details>
<summary><b>Change a library's version</b></summary>
<br>

The build checks every library against its SHA-256 in [`verification-metadata.xml`](gradle/verification-metadata.xml). After a change, run the tasks above once with `--write-verification-metadata sha256` and review the difference.

</details>

## Licenses

Alfodr Launcher is free software under the [GPL-3.0](LICENSE).

It is built on the work of others, above all [llama.cpp](https://github.com/ggml-org/llama.cpp), [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx), [ONNX Runtime](https://github.com/microsoft/onnxruntime), [Silero VAD](https://github.com/snakers4/silero-vad) and [Jetpack Compose](https://developer.android.com/compose). **[THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md)** lists every part, its license, and the code that uses it.
