# Speech models and how they were chosen

## All languages

| Language | Size of the pack | Engine |
|---|---|---|
| Afrikaans | 40 MB | tinyasr |
| Arabic (Egyptian) | 253 MB | sherpa-onnx |
| Armenian | 39 MB | tinyasr |
| Azerbaijani | 33 MB | tinyasr |
| Belarusian | 39 MB | tinyasr |
| Bosnian | 39 MB | tinyasr |
| Bulgarian | 39 MB | tinyasr |
| Chinese | 27 MB | sherpa-onnx |
| Croatian | 39 MB | tinyasr |
| Czech | 34 MB | tinyasr |
| Danish | 40 MB | tinyasr |
| Dutch | 120 MB | sherpa-onnx |
| English | 60 MB | sherpa-onnx |
| Estonian | 40 MB | tinyasr |
| Finnish | 40 MB | tinyasr |
| French | 120 MB | sherpa-onnx |
| Georgian | 39 MB | tinyasr |
| German | 55 MB | sherpa-onnx |
| Greek | 38 MB | tinyasr |
| Hebrew | 119 MB | sherpa-onnx |
| Hindi | 34 MB | tinyasr |
| Hungarian | 40 MB | tinyasr |
| Icelandic | 40 MB | tinyasr |
| Indonesian | 33 MB | tinyasr |
| Italian | 119 MB | sherpa-onnx |
| Korean | 123 MB | sherpa-onnx |
| Latvian | 39 MB | tinyasr |
| Lithuanian | 39 MB | tinyasr |
| Macedonian | 39 MB | tinyasr |
| Malay | 33 MB | tinyasr |
| Norwegian | 40 MB | tinyasr |
| Polish | 34 MB | tinyasr |
| Portuguese | 119 MB | sherpa-onnx |
| Romanian | 39 MB | tinyasr |
| Russian | 23 MB | sherpa-onnx |
| Serbian | 39 MB | tinyasr |
| Slovak | 34 MB | tinyasr |
| Slovenian | 39 MB | tinyasr |
| Spanish | 120 MB | sherpa-onnx |
| Swedish | 120 MB | sherpa-onnx |
| Turkish | 6 MB | sherpa-onnx |
| Ukrainian | 35 MB | tinyasr |

Russian, English and Turkish are inside Suflyor Offline. In the app the packs are in Settings → Voice following → Speech languages.

## The first languages

Measured on 2026-11-04. Test audio: 10 to 20 clips per language from the test split of Multilingual LibriSpeech (read audiobooks), FLEURS dev for Swedish, Common Voice for Turkish. "WER" is the share of wrong words after lowercasing and removing punctuation, measured on a laptop with sherpa-onnx 2.0.1 (2 threads). The phone numbers come from the debug bench (`AsrBench`) on a Galaxy S24 FE with the app in the foreground: 2 to 3 minutes of speech joined from the clips, with the script made of their transcripts.

| Language | Model | Size of the pack | WER | Phone: load | Phone: real-time factor | Tracker on the phone |
|---|---|---|---|---|---|---|
| Portuguese | Kroko PT community 64-L | 119 MB | 8.3% | 1.5 s | 0.043 | 364 of 364 words |
| Spanish | Kroko ES community 64-L | 120 MB | 4.6% | 1.6 s | 0.043 | 336 of 337 |
| German | Kroko DE 2025-08, sherpa-onnx export | 55 MB | 8.0% | 1.3 s | 0.032 | 310 of 310 |
| French | Kroko FR community 64-L | 120 MB | 9.6% | 1.8 s | 0.043 | 446 of 446 |
| Italian | Kroko IT community 64-L | 119 MB | 19% | 1.9 s | 0.043 | 351 of 351 |
| Dutch | Kroko NL community 64-L | 120 MB | 13.5% | 1.9 s | about 0.04 | 421 of 421 |
| Swedish | Kroko SV community 64-L | 120 MB | 11.3% | 1.9 s | 0.041 | 213 of 213 |
| Hebrew | Kroko IW community 64-L | 119 MB | 32% (FLEURS) | 1.7 s | 0.043 | 165 of 169 |
| Korean | Zipformer ko KsponSpeech 2024-06 | 123 MB | 26% of syllables (FLEURS) | 0.8 s | 0.061 | 550 of 550 syllables |
| Chinese | Zipformer zh 14M 2023-02 | 27 MB | 18% of characters (FLEURS) | 0.4 s | 0.023 | 280 of 280 characters |
| Arabic (Egyptian) | Zipformer ar multilingual 2025-02 int8 | 253 MB | | | | |
| Russian (TTS) | Zipformer ru small, built in and as a pack | 23 MB | | 0.8 s | 0.034 | 105 of 105 |

Kroko models recognize in steps of 1.28 s (the built-in Russian, English and Turkish models: 0.32 s), so with a pack the text moves about a second later.

## Not used

- **Bookbot robust-es** (Spanish zipformer, 26 MB): printed nothing usable on MLS (100% WER).
- **Kroko DE, current `.data` file**: 11% WER against 8% for the August 2025 export, at twice the size.
- **Nemotron 3.5 ASR streaming 0.6B** (NVIDIA, int8, 320 ms chunks, 35 languages, 680 MB): 8.3% WER on six Portuguese clips, the same as Kroko. On the S24 FE: load 2.3 s, real-time factor 0.255, the tracker reached 364 of 364 words. It runs in real time on this phone, with shorter steps than Kroko, but takes about six times the computing of a Kroko model, so more battery and heat, and a mid-range phone may not keep up. A candidate for a "large universal pack" (Japanese, Hindi, Ukrainian, Polish, Vietnamese and others) if it is measured on a weaker phone first.
- When the app is in the background, Android gives it slow cores: the same Kroko benches ran at a real-time factor of about 0.2 instead of 0.04. Still five times faster than speech.

## Chinese, Korean, Hebrew, Arabic

- The Korean and Chinese recognizers print no spaces, so the tracker follows them character by character (`CharNorm`): every Han character or Hangul syllable is one unit, it matches 14 recent units at once instead of 8, and two different characters still match when they sound the same (Chinese: the same Mandarin reading without tones, from Unihan; Korean: the same initial consonant and vowel).
- Arabic (Egyptian) uses `WordNorm.AR` with tashkeel/tatweel stripping, hamza/alef-maqsura/taa-marbuta folding, Eastern-to-Western digit mapping, Egyptian phonetic folding (`ق`/`ث`/`ذ`/`ظ`), clitic prefixes (`و`, `ال`, `وال`, `بال`, `لل`, `بي`, `بت`, `هـ` and others) and the `ما...ش` negation ("ما قولتش" heard for "مقولتش"), paired with the PengChengStarling streaming Zipformer (`sherpa-onnx-streaming-zipformer-ar_en_id_ja_ru_th_vi_zh-2025-02-10`, Apache-2.0, 0.32 s chunks).
- FLEURS clips are recorded much quieter than a phone microphone; at their original level the Korean model printed nothing for half of them. The numbers above are with the clips normalized to a peak of 0.6.
- Not used: the large Chinese Zipformer (161 MB, 10% wrong characters, real-time factor 0.14 on the laptop): no license is stated for its weights.

## tinyasr, the second engine

[tinyasr](https://github.com/dkaraush/tinyasr) is Telegram's streaming recognizer with int4 models for about 75 languages, 30 to 38 MB each. The app uses it for languages without a small sherpa-onnx model, Hindi first. Measured on 2026-12-24 on a laptop, 40 FLEURS dev clips in Hindi (455 s, 996 words), one thread, 100 ms chunks:

| Model | WER | Processor time per second of audio | Slowest chunk |
|---|---|---|---|
| tinyasr hi-mr-ur, beam 4 | 9.0% | 0.450 s | 637 ms |
| tinyasr hi-mr-ur, greedy, `low_cpu` (used in the app) | 10.0% | 0.263 s | 510 ms |
| betterflow CTC for sherpa-onnx, 66 MB | 34.5% | 0.206 s | 128 ms |

The app's own code (JNI, `TinyAsr`, tracker) on the same laptop with two threads: 5 minutes of Hindi, 613 of 613 words; 5 minutes of Russian with the en-ru-uk model, 471 of 471.

On a Galaxy S24 FE, the screen on and no camera:

| Model | Processor time per second of audio | Slowest 100 ms chunk | Tracker |
|---|---|---|---|
| Russian, the built-in model | 0.094 s | 32 ms | 471 of 471 |
| Russian, tinyasr | 0.265 s | 298 ms | 471 of 471 |
| Hindi | 0.318 s | 288 ms | 613 of 613 |
| Polish | 0.270 s | 301 ms | 330 of 330 |
| Romanian | 0.731 s | 539 ms | 391 of 391 |
| Danish | 0.641 s | 460 ms | 291 of 291 |

Fed at the speed of speech, Hindi took 0.42 of one core for 10 minutes and was at most 0.25 s behind; Romanian took 0.83 for 3 minutes and was at most 0.47 s behind. The battery temperature did not change during either run.

Telegram's models come in two sizes of computing: the files in the newer format (`TZF7`) need two to three times more than the older ones, at about the same file size. 27 more languages were run on a laptop over 3 minutes of FLEURS dev speech each, and the tracker reached the end of the script in all of them. The share of wrong words, on 200 to 390 words per language:

- lighter models: Ukrainian 12.1%, Polish 7.9%, Czech 6.8%, Slovak 6.8%, Indonesian 9.2%, Malay 10.9%, Azerbaijani 8.8%;
- heavier models: Belarusian 13.0%, Bulgarian 8.2%, Serbian 1.4%, Croatian 12.2%, Bosnian 9.5%, Macedonian 3.9%, Slovenian 12.0%, Romanian 11.8%, Greek 6.3%, Danish 18.9%, Norwegian 11.0%, Afrikaans 19.4%, Finnish 7.9%, Hungarian 14.6%, Estonian 12.0%, Lithuanian 16.3%, Latvian 10.1%, Georgian 14.3%, Armenian 18.6%, Icelandic 12.1%.

The language of a script is detected by its alphabet, letters and function words. Bosnian is taken for Croatian, and Malay often for Indonesian: choose these by hand.

## Next languages

tinyasr has models for more languages, and each group has an issue with what it needs: [Japanese](https://github.com/olerast67/voice-teleprompter-android/issues/212), [Vietnamese](https://github.com/olerast67/voice-teleprompter-android/issues/213), [Thai and Lao](https://github.com/olerast67/voice-teleprompter-android/issues/214), [Bengali and Assamese](https://github.com/olerast67/voice-teleprompter-android/issues/216), [Persian and Urdu](https://github.com/olerast67/voice-teleprompter-android/issues/220), [Albanian](https://github.com/olerast67/voice-teleprompter-android/issues/226) and the others from #212 to #223.

One large pack for many languages: NVIDIA's Nemotron streaming model covers 35 languages (Japanese, Hindi, Ukrainian, Polish, Vietnamese and others). It keeps up with speech on a Galaxy S24 FE, but it is 680 MB and needs six times the computing of the current packs, so it waits for reports from mid-range phones ([#165](https://github.com/olerast67/voice-teleprompter-android/issues/165)).
