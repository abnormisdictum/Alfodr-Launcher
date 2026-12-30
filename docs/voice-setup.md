# Give LocalAI the British Claire voice

This guide adds the voice to your [LocalAI](https://localai.io) server, so that the launcher can speak with it. LocalAI copies it from a short recording and the exact words said in it.

The steps follow the documentation and source of LocalAI 5.3.1. They haven't been run from start to end on a server.

## The files

Pick the recording you like best. The words are the same for all three.

| Recording | Length | Download |
|---|---|---|
| Claire 1 | 16 seconds | [claire-british-1.wav](https://github.com/abnormisdictum/Alfodr-Launcher/raw/main/docs/voices/claire-british-1.wav) |
| Claire 2 | 15 seconds | [claire-british-2.wav](https://github.com/abnormisdictum/Alfodr-Launcher/raw/main/docs/voices/claire-british-2.wav) |
| Claire 3, the fastest speaker | 14 seconds | [claire-british-3.wav](https://github.com/abnormisdictum/Alfodr-Launcher/raw/main/docs/voices/claire-british-3.wav) |

The words, also in [transcript.txt](voices/transcript.txt). Copy them exactly:

```text
Hello, you. I've had a look at tomorrow, and it's rather a good one. Lunch with your brother at half past one, and then the whole afternoon is yours. Shall I book you a table somewhere nice? I know just the place, and I think you're going to love it.
```

Claire is not a real person. The recordings were made by a computer, with [Qwen3-TTS VoiceDesign](https://huggingface.co/Qwen/Qwen3-TTS-12Hz-1.7B-VoiceDesign) from a description of the voice.

## 1. Install the voice model

In LocalAI, open **Models**, search for `qwen3-tts-cpp-1.7b-base` and install it. Or on the server:

```bash
local-ai models install qwen3-tts-cpp-1.7b-base
```

It has to be a **Base** model. The CustomVoice and VoiceDesign models can't copy a voice from a recording.

## 2. Add the voice

1. Open **Add-ons**. If you don't have the **Voice** add-on yet, choose **Find add-ons**, install **Voice** and turn it on. Installing needs an administrator.
2. Open **Add-ons → Voice**, then the **Library** tab.
3. Choose **Add a speech voice**.
4. Name it, for example `Claire`, and upload one of the recordings.
5. Paste the words above into the transcript.
6. Confirm that you have permission to use the voice, and save.

To hear all three, add each as a voice of its own: `Claire 1`, `Claire 2` and `Claire 3`.

On a server with accounts, a voice that you add belongs to you. One that an administrator adds is there for everyone. So add it with the account whose key the launcher uses, or as an administrator.

<details>
<summary><b>Without the web page</b></summary>
<br>

Run this in the folder with the recording. Change the address, and leave out the `Authorization` line if your server asks for no key.

```bash
curl http://localhost:8080/api/voice-profiles \
  -H "Authorization: Bearer YOUR_API_KEY" \
  -F "name=Claire" \
  -F "language=en-GB" \
  -F "transcript=<transcript.txt" \
  -F "consent_confirmed=true" \
  -F "audio=@claire-british-3.wav;type=audio/wav"
```

The answer has a `voice` value that begins with `localai://voice-profiles/`. You need it for the test below.

</details>

## 3. Test it

In LocalAI, open **Text to Speech**, choose `qwen3-tts-cpp-1.7b-base`, select the saved voice and let it say something.

Or with the `voice` value from above:

```bash
curl http://localhost:8080/v1/audio/speech \
  -H "Authorization: Bearer YOUR_API_KEY" \
  -H "Content-Type: application/json" \
  -d '{"model": "qwen3-tts-cpp-1.7b-base", "input": "Hello, you. Shall we start?", "voice": "localai://voice-profiles/PROFILE_ID"}' \
  --output test.wav
```

## 4. Choose it in the launcher

1. Open **Settings**, then **Models and voice**.
2. Under **Voice**, set **Done by** to **Your server**, or to **Your server, or this phone when it is away**.
3. For **Model on your server**, choose `qwen3-tts-cpp-1.7b-base`.
4. For **Which voice**, choose the name you gave it.
5. Tap **Hear this voice**.

The voice is on your server only. A voice on the phone sounds different.

## Optional: the same voice for other apps

To use it when an app names no voice, add this to the model's settings in LocalAI, with your own `voice` value:

```yaml
tts:
  voice: localai://voice-profiles/PROFILE_ID
```
