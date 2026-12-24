# Third-party components

Suflyor is licensed under the GNU GPL v3.0 (see [LICENSE](LICENSE)). It includes the components below under their own licenses. All of them are compatible with GPL-3.0.

## Shipped inside the APK

| Component | Used for | License | Source |
|---|---|---|---|
| [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) 1.13.8 (Android AAR) | Streaming speech recognition on the device | Apache-2.0 | [v1.13.8](https://github.com/k2-fsa/sherpa-onnx/tree/v1.13.8) |
| [ONNX Runtime](https://github.com/microsoft/onnxruntime) (`libonnxruntime.so`, from the AAR) | Runs the neural network | MIT | https://github.com/microsoft/onnxruntime |
| [tinyasr](https://github.com/dkaraush/tinyasr) by Telegram, at commit 39021c5372df3d311c9968583c60331e03ab097b (`libtinyasr_jni.so`, with the JNI layer from `tools/tinyasr`) | Streaming speech recognition for the languages with a tinyasr pack | GPL-3.0-or-later | Source: the commit above; build: `tools/tinyasr/build.py` |
| [vosk-model-small-streaming-ru](https://huggingface.co/alphacep/vosk-model-small-streaming-ru), int8 export by sherpa-onnx | Russian speech model | Apache-2.0 | [model](https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-small-ru-vosk-int8-2025-08-16) |
| Streaming Zipformer for English by the [icefall](https://github.com/k2-fsa/icefall) project (LibriSpeech, 2023-05-17), exported by sherpa-onnx | English speech model | Apache-2.0 | [model](https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-en-2023-06-26), [checkpoint](https://huggingface.co/Zengwei/icefall-asr-librispeech-streaming-zipformer-2023-05-17) |
| LibriSpeech BPE-500 vocabulary (icefall) | Script-word hints for the English model | Apache-2.0 | [vocab](https://huggingface.co/csukuangfj/icefall-asr-librispeech-conformer-ctc-jit-bpe-500-2021-11-09) |
| [seda-v0.2-tiny](https://huggingface.co/atasoglu/seda-v0.2-tiny), streaming Zipformer2 transducer (c16 int8) | Turkish speech model | CC BY-SA 4.0 | [model](https://huggingface.co/atasoglu/seda-v0.2-tiny) |
| AndroidX: Jetpack Compose, Activity, Core | User interface | Apache-2.0 | https://developer.android.com/jetpack/androidx |
| Kotlin standard library | Runtime | Apache-2.0 | https://github.com/JetBrains/kotlin |
| kotlinx.coroutines | Runtime used by Compose | Apache-2.0 | https://github.com/Kotlin/kotlinx.coroutines |
| Material Design icons (vector paths) | Icons | Apache-2.0 | https://github.com/google/material-design-icons |

### Linked into `libsherpa-onnx-jni.so` by the sherpa-onnx build

The prebuilt sherpa-onnx library also contains code the app does not call (text-to-speech, speaker diarization). It comes from these projects:

| Component | License | Source |
|---|---|---|
| [espeak-ng](https://github.com/k2-fsa/espeak-ng) (fork used by sherpa-onnx for text-to-speech) | GPL-3.0-or-later | https://github.com/k2-fsa/espeak-ng |
| [piper-phonemize](https://github.com/csukuangfj/piper-phonemize) | MIT | https://github.com/csukuangfj/piper-phonemize |
| [OpenFst](https://www.openfst.org/) | Apache-2.0 | https://www.openfst.org/ |
| [kaldifst](https://github.com/k2-fsa/kaldifst), [kaldi-decoder](https://github.com/k2-fsa/kaldi-decoder), [kaldi-native-fbank](https://github.com/csukuangfj/kaldi-native-fbank) | Apache-2.0 | https://github.com/k2-fsa |
| [simple-sentencepiece](https://github.com/pkufool/simple-sentencepiece) | Apache-2.0 | https://github.com/pkufool/simple-sentencepiece |
| [nlohmann/json](https://github.com/nlohmann/json) | MIT | https://github.com/nlohmann/json |

The corresponding source for these binaries is the sherpa-onnx [v1.13.8 tag](https://github.com/k2-fsa/sherpa-onnx/tree/v1.13.8) together with the dependency versions its CMake files pin. If you need a copy of that source and cannot get it from there, open an issue and it will be provided.

The English model was trained on [LibriSpeech](https://www.openslr.org/12) by V. Panayotov, G. Chen, D. Povey and S. Khudanpur (CC BY 4.0).

## Speech packs (separate downloads, not in the APK)

| Component | Used for | License | Source |
|---|---|---|---|
| Kroko ASR community models (64-L streaming Zipformer2) for Portuguese, Spanish, French, Italian, Dutch and Swedish, by Banafo | Speech packs `suflyor-speech-<lang>-1.zip` | CC BY-SA | [Banafo/Kroko-ASR](https://huggingface.co/Banafo/Kroko-ASR) at revision d45212aeb212dd66083dd22710c9954f40ff8cc1 |
| Kroko ASR community model for Hebrew (64-L), by Banafo | Speech pack `suflyor-speech-he-1.zip` | CC BY-SA | [Banafo/Kroko-ASR](https://huggingface.co/Banafo/Kroko-ASR) at revision d45212aeb212dd66083dd22710c9954f40ff8cc1 |
| Streaming Zipformer for Korean trained on KsponSpeech by johnBamma, sherpa-onnx export | Speech pack `suflyor-speech-ko-1.zip` | Apache-2.0 | [k2-fsa/sherpa-onnx-streaming-zipformer-korean-2024-06-16](https://huggingface.co/k2-fsa/sherpa-onnx-streaming-zipformer-korean-2024-06-16) at revision ba6078bca4daf3f0dd37f79d0ab505af71df14a6 |
| Streaming Zipformer for Mandarin, 14M parameters, k2-fsa | Speech pack `suflyor-speech-zh-1.zip` | Apache-2.0 | [csukuangfj/sherpa-onnx-streaming-zipformer-zh-14M-2023-02-23](https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-zh-14M-2023-02-23) at revision 204ad334e2e683fd295359930cc16fc0432a23ac |
| Mandarin readings (kMandarin) from the Unicode Han Database (Unihan) 16.0 | `zh_pinyin.txt` in the APK: matching Chinese characters that sound alike | Unicode License v3 | [Unihan](https://www.unicode.org/charts/unihan.html), built by `tools/zh-pinyin/build.py` |
| Streaming Zipformer for Arabic (multilingual, 2025-02) by [PengChengStarling](https://github.com/yangb05/PengChengStarling), sherpa-onnx export | Speech pack `suflyor-speech-ar-1.zip` | Apache-2.0 | [csukuangfj/sherpa-onnx-streaming-zipformer-ar_en_id_ja_ru_th_vi_zh-2025-02-10](https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-ar_en_id_ja_ru_th_vi_zh-2025-02-10) at revision c6726c1147387ad2a11148b33973135d92a55e6c |
| Kroko ASR community model for German (2025-08), sherpa-onnx export | Speech pack `suflyor-speech-de-1.zip` | CC BY-SA | [csukuangfj/sherpa-onnx-streaming-zipformer-de-kroko-2025-08-06](https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-de-kroko-2025-08-06) at revision 887db3d083240198c2d2b99fb66cfcfe6948ced8 |
| tinyasr models (int4) by Telegram: `hi-mr-ur`, `en-ru-uk`, `be`, `bg-sr-hr-bs-sl-mk`, `pl-cs-sk`, `ro-sq`, `el`, `nl-sv-no-da-is-af`, `hu-fi-et`, `id-ms`, `lt-lv`, `tr-az`, `ka-hy` | The 28 speech packs of the `speech-packs-5` release, `suflyor-speech-<lang>-1.zip` | GPL-3.0-or-later | [dkaraush/tinyasr](https://github.com/dkaraush/tinyasr) at commit 39021c5372df3d311c9968583c60331e03ab097b |
| [Silero VAD](https://github.com/snakers4/silero-vad) by Silero Team, as shipped with tinyasr | Finds pauses, in the same pack | MIT | [dkaraush/tinyasr](https://github.com/dkaraush/tinyasr) at the same commit |

For the online APK, the Russian, English and Turkish models listed under "Shipped inside the APK" are also packs (`suflyor-speech-ru-1.zip`, `-en-1`, `-tr-1` in the `speech-packs-2` release), with the same files and licenses.

Each pack contains the model files unchanged (split out of Kroko's `.data` container by `tools/speech-packs/build.py`, or taken as exported for German; unpacked from gzip for tinyasr), a `LICENSE.md` with the attribution and a `manifest.json`.

## Not stored in this repository

The speech library and model are not committed. The `fetchSpeechAssets` Gradle task downloads them from the sources above, from pinned revisions, and checks every file against a pinned SHA-256 (see `app/build.gradle.kts`).

License texts: [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0) · [MIT](https://opensource.org/license/mit) · [GPL-3.0](LICENSE)
