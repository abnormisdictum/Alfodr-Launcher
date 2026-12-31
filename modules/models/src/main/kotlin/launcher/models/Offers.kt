package launcher.models

import launcher.contracts.Offer
import launcher.contracts.Use

/** Models that were tried with the launcher. Nothing is downloaded until the person asks for it. */
val OFFERS = listOf(
    Offer("Moonshine tiny", SPEECH + "asr-models/sherpa-onnx-moonshine-tiny-en-int8.tar.bz2", "English only, quick", Use.HEAR, 107_600_538, "d5fe6ec4334fef36255b2a4010412cad4c007e33103fec62fb5d17cad88086f2"),
    Offer("Whisper base", SPEECH + "asr-models/sherpa-onnx-whisper-base.tar.bz2", "Many languages, slower", Use.HEAR, 207_557_382, "911b2083efd7c0dca2ac3b358b75222660dc09fb716d64fbfc417ba6c99ff3de"),
    Offer("Qwen3 1.7B", "https://huggingface.co/unsloth/Qwen3-1.7B-GGUF/resolve/d7f544eead698dbd1f15126ef60b45a1e1933222/Qwen3-1.7B-Q4_K_M.gguf", "Does what you ask on the phone, and answers simple questions", Use.CHAT, 1_107_409_472, "b139949c5bd74937ad8ed8c8cf3d9ffb1e99c866c823204dc42c0d91fa181897"),
    Offer("Supertonic 2", SPEECH + "tts-models/sherpa-onnx-supertonic-tts-int8-2026-03-06.tar.bz2", "A clear voice", Use.SPEAK, 84_692_981, "8c74359f63edd5045d47747f65331f0f6dbcbc91d7e898dd756d631295fe3259"),
    // IBM has no file in this form. This one was compared with IBM's own: every weight and every token is the same, only packed smaller.
    Offer("Granite Embedding 97M", "https://huggingface.co/mykor/granite-embedding-97m-multilingual-r2-GGUF/resolve/45ce642d3fab2033d167ec09641a159010f7d9d9/granite-embedding-97M-multilingual-r2-Q8_0.gguf", "Many languages, quick, suggested. Apache 2.0", Use.SEARCH, 115_061_088, "25155b89638e501ac33495fa278d551d7545e1e2f62722a499bba1f064c080f2"),
    Offer("Qwen3 Embedding 0.6B", "https://huggingface.co/Qwen/Qwen3-Embedding-0.6B-GGUF/resolve/370f27d7550e0def9b39c1f16d3fbaa13aa67728/Qwen3-Embedding-0.6B-Q8_0.gguf", "Many languages, much slower. Apache 2.0", Use.SEARCH, 639_150_592, "06507c7b42688469c4e7298b0a1e16deff06caf291cf0a5b278c308249c3e439"),
    Offer("EmbeddingGemma 300M", "https://huggingface.co/ggml-org/embeddinggemma-300M-GGUF/resolve/0f741b5a6585bd53aeb15cd1372c56f2a0f65e12/embeddinggemma-300M-Q8_0.gguf", "Many languages, slower. Google's Gemma terms", Use.SEARCH, 333_590_944, "b5ce9d77a3fc4b3b39ccb5643c36777911cc4eb46a66962eadfa3f5f60490d63"),
)

private const val SPEECH = "https://github.com/k2-fsa/sherpa-onnx/releases/download/"
