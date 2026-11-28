# Офлайн-распознавание речи на Pixel 3 XL: какие движки реально подходят

Исследование к issue mishazawa/tttt#4. Дата: 2026-11-28.

**Вопрос.** Какие офлайн-движки ASR реально запустить на Pixel 3 XL (Android 12 / API 31, Snapdragon 845, 4 ГБ RAM) для голосовых заметок до ~5 минут на суржике: украинский и русский вперемешку в одном предложении, иногда английские слова. Облако запрещено, однократная загрузка модели допустима.

**Как читать.** Каждое утверждение помечено ссылкой на источник (список в конце, `[S1]` и т. д.). Всё, что помечено **«оценка»**, — это мой расчёт или экстраполяция, а не измерение. Замеров именно на Snapdragon 845 ни для одного движка в первичных источниках я не нашёл: все приведённые RTF сняты на десктопе или на других устройствах.

**Ограничение среды.** Из облачной сессии были недоступны `huggingface.co`, `alphacephei.com`, `arxiv.org` и `k2-fsa.github.io`. Документацию sherpa-onnx я читал по исходникам сайта в репозитории `k2-fsa/sherpa` (`docs/source/onnx/...`), а список моделей — по странице релиза `asr-models` на GitHub. Карточки моделей на Hugging Face и статью Whisper напрямую прочитать не удалось. Где факт взят из поисковой выдачи, а не из первоисточника, это отмечено.

---

## Короткий ответ

1. **Настоящего потокового (streaming) движка, который знает и украинский, и русский одновременно, нет.** Потоковые модели в sherpa-onnx и Vosk, покрывающие русский, только русские (T-one, Vosk streaming Zipformer2) [S5][S6]. «Текст во время записи» для суржика реалистичен только как *simulated streaming*: VAD режет речь на фразы, а офлайн-модель распознаёт каждую фразу после паузы. Такой режим есть в sherpa-onnx «из коробки» [S7].
2. **Для суржика лучше всего подходят многоязычные модели с общим словарём, где язык не нужно выбирать заранее.** В экосистеме sherpa-onnx их две:
   - NVIDIA **Multilingual FastConformer Hybrid Large** (be, de, en, es, fr, hr, it, pl, **ru, uk**; ~114M параметров; int8-архив 97.5 MB) [S8][S9];
   - NVIDIA **Parakeet TDT 0.6B v3** (25 европейских языков, включая ru, uk, en; автоопределение языка; int8 ≈ 640 MB) [S10][S11].
3. **Whisper (whisper.cpp или sherpa-onnx)** работает, но плохо подходит для смешанной речи. Язык определяется один раз на вызов `whisper_full`, а не на каждое слово [S2]. Маленькие модели слабы на украинском: на Common Voice 10 uk WER у tiny 63%, у base 52%, у small 31% [S13]. Sherpa-onnx вдобавок обрабатывает Whisper только первые 30 секунд входа [S4], так что VAD-нарезка обязательна в обоих вариантах.
4. **Vosk** даёт настоящий streaming, но модели одноязычные (отдельно uk и ru), а украинская v3 в стороннем бенчмарке показывает 53% WER [S13]. Для суржика это худший вариант.
5. **Встроенный `SpeechRecognizer` Android 12** не подходит. На API 31 нельзя подать файл (`EXTRA_AUDIO_SOURCE` появился в API 33), нельзя проверить или скачать языковую модель (API 33), а детекция и переключение языка появились только в API 34 [S15][S16]. Документация прямо говорит, что API не рассчитан на непрерывное распознавание [S15].

**Шорт-лист для замеров на устройстве:** (1) sherpa-onnx + Multilingual FastConformer (CTC int8); (2) sherpa-onnx + Parakeet TDT 0.6B v3 int8; (3) whisper.cpp `small-q5_1` / `base-q8_0` + Silero VAD как базовая линия. Подробности в разделе «Рекомендация».

---

## Сводная таблица

| Движок / модель | Streaming | uk+ru в одной модели | Размер загрузки | Скорость (источник) | Android-интеграция | Лицензия (движок / модель) |
|---|---|---|---|---|---|---|
| sherpa-onnx + Multilingual FastConformer CTC int8 | simulated (VAD + офлайн) | **да**, общий словарь на 10 языков [S9] | 97.5 MB [S8] | замеров нет; ~114M параметров → **оценка** RTF ≪ 1 на SD845 | AAR (JitPack / GitHub Releases) [S3][S12] | Apache-2.0 / NGC Terms of Use, отдельная лицензия не найдена [S17] |
| sherpa-onnx + Parakeet TDT 0.6B v3 int8 | simulated | **да**, 25 языков, автоопределение [S10][S11] | 640 MB распакованная (encoder 622 MB) [S10] | RTF 0.325 на 2 потоках, **десктоп**, 3.8 с аудио [S10] | AAR; есть готовый APK [S10] | Apache-2.0 / CC-BY-4.0 по HF и NGC, но build.nvidia.com ссылается на NVIDIA Open Model License [S11] |
| whisper.cpp tiny/base/small (q5_1, q8_0) | нет (только файл/чанки) | многоязычная модель, но язык один на вызов [S2] | 75 / 142 / 466 MiB fp16; q5/q8 меньше [S1][S14] | iPhone 13 mini, base, encode 1091 мс на 4 потоках [S18]; SD845 — **оценка** ниже | JNI через NDK/CMake, пример `whisper.android` [S1][S14] | MIT / MIT |
| sherpa-onnx + Whisper (tiny/base/small, int8 ONNX) | simulated | как выше; язык задаётся на поток [S12] | архивы 111 / 198 / 610 MB [S8] | замеров на ARM нет | AAR | Apache-2.0 / MIT |
| Vosk (Kaldi) uk v3 / ru 0.22 | **да**, настоящий streaming | **нет**, отдельные модели | small-ru 45 MB, small-uk-v3-nano 73 MB (из поисковой выдачи по alphacephei.com) | «работает на Raspberry Pi и смартфонах» [S19] | `com.alphacephei:vosk-android:0.3.75` на Maven Central [S20] | Apache-2.0 / Apache-2.0 (small-ru) |
| sherpa-onnx streaming T-one / Vosk streaming Zipformer2 | **да** | **нет**, только ru | 123 MB / 23 MB (int8) [S8] | — | AAR | Apache-2.0 / см. LICENSE в архиве |
| Moonshine v2 base-uk (sherpa-onnx) | simulated | **нет**, только uk | 135 MB [S21] | RTF 0.117, **десктоп** [S21] | AAR | Apache-2.0 / Moonshine Community License, некоммерческая (по документации Moonshine) |
| Android `SpeechRecognizer` (on-device) | да (микрофон) | нет; детекция языка с API 34 | системная | — | системный API | — |

---

## 1. whisper.cpp

**Что это.** C/C++-порт Whisper на ggml, лицензия MIT [S1]. Актуальная версия в `CMakeLists.txt` — 1.9.6 [S14].

**Streaming или файл.** Whisper обрабатывает окна по 30 секунд. Настоящего streaming нет, есть только нарезка на чанки (пример `stream` в репозитории) или VAD-сегментация. В whisper.cpp встроен VAD на Silero (`--vad`, модель `ggml-silero-v6.2.0.bin`) с параметрами `--vad-max-speech-duration-s`, `--vad-min-silence-duration-ms` и другими [S1].

**Смешанный uk/ru.**
- Язык определяется **один раз за вызов `whisper_full`**, по аудио с текущим смещением, и дальше фиксируется для всего вызова (`src/whisper.cpp`, блок `auto-detect language if not specified`) [S2]. Для 5-минутной заметки одним вызовом весь текст будет «на одном языке». Определять язык по фразам можно, только если самим резать аудио (VAD) и вызывать `whisper_full` на каждый сегмент.
- При принудительном языке (`language="uk"`) русские фрагменты, по многочисленным сообщениям пользователей, переводятся или транслитерируются в выбранный язык. Первичного бенчмарка на суржике я не нашёл, это **нужно проверить на устройстве**. Карточка модели Whisper сама предупреждает о галлюцинациях («texts that are not actually spoken») и неравномерном качестве по языкам [S22]. На форуме OpenAI есть жалобы, что при неверном определении языка Whisper переводит речь вместо транскрипции [S23].
- В `whisper_full_params` есть `initial_prompt` и `carry_initial_prompt` [S2]. *Гипотеза для проверки:* промпт с примером суржика может уменьшить «нормализацию» в один язык.

**Качество на украинском** (Common Voice 10 uk, сводка egorsmkv/speech-recognition-uk; источник вторичный, но специализированный) [S13]:

| Модель | WER | CER |
|---|---|---|
| tiny | 63.08% | 18.59% |
| base | 52.1% | 14.08% |
| small | 30.57% | 7.64% |
| medium | 18.73% | 4.4% |
| large-v3-turbo | 22.83% | 7.05% |

Цифры для русского (FLEURS, приложение статьи Whisper) получить не удалось: arxiv.org недоступен из среды. По общему профилю Whisper русский распознаётся заметно лучше украинского, но это **непроверенное утверждение**.

**Размеры и память** (из README whisper.cpp, fp16) [S1]: tiny 75 MiB / ~273 MB RAM, base 142 MiB / ~388 MB, small 466 MiB / ~852 MB, medium 1.5 GiB / ~2.1 GB. Квантованные варианты, которые скачивает `download-ggml-model.sh`: `tiny-q5_1`, `tiny-q8_0`, `base-q5_1`, `base-q8_0`, `small-q5_1`, `small-q8_0`, `medium-q5_0`, `large-v3-turbo-q5_0` (547 MiB) и другие [S14]. Размеры q5_1/q8_0 для tiny/base/small в README не указаны. **Оценка:** q5_1 весит примерно 35–40% от fp16 (small-q5_1 ≈ 180–190 MB), q8_0 — примерно 55% (small-q8_0 ≈ 250 MB).

**Скорость.** Единственная мобильная ARM-строка в официальном bench-issue — iPhone 13 mini, base, 4 потока, encode 1091 мс (октябрь 2022, старая версия кода) [S18]. Android-строк там нет.
- **Оценка для SD845:** ядра Kryo 385 Gold (на базе Cortex-A75) примерно в 2–3 раза медленнее A15. Encode окна для base займёт порядка 2–4 с на 30-секундное окно, плюс декодирование. Получается RTF ≈ 0.15–0.3 для base и ≈ 0.5–1.0 для small. Для 5-минутной заметки это ~1–1.5 мин (base) и ~3–5 мин (small). Требует замера.
- Поддерживает ли SD845 инструкции `dotprod` (`asimddp`), от которых зависят быстрые int8-ядра ggml, я в первичных источниках не нашёл. Известно только, что это ARMv8.2-A [S24]. На устройстве это проверяется через `/proc/cpuinfo`.

**Интеграция с AGP 9 / Gradle 9.** Готового AAR на Maven Central нет. Официальный пример `examples/whisper.android` собирает нативную часть через `externalNativeBuild { cmake }`, использует `ndkVersion "25.2.9519653"`, `minSdk 26`, Groovy DSL, и принудительно ставит `-DCMAKE_BUILD_TYPE=Release`, потому что в Debug нативный код без оптимизаций очень медленный [S14]. Для нашего проекта это значит:
- в `scripts/setup-android-env.sh` придётся добавить в `SDK_PACKAGES` пакеты `ndk;<версия>` и `cmake;<версия>`, иначе CI не соберёт JNI;
- исходники whisper.cpp нужно подключить как git submodule или скачивать (CMake `FetchContent`);
- JNI-обвязку на Kotlin придётся написать самим (в примере она на Kotlin, её можно взять за основу).

**Лицензия.** Код MIT [S1]. Веса Whisper — MIT (репозиторий openai/whisper).

**Distil-Whisper** не подходит: whisper.cpp поддерживает его «initial support» без chunk-стратегии [S14], а дистиллированные модели в основном англоязычные.

---

## 2. sherpa-onnx (k2-fsa)

**Что это.** Рантайм на ONNX Runtime для ASR, TTS, VAD и прочего, с Kotlin/Java API для Android. Лицензия Apache-2.0. Текущая версия 2.0.3 [S12].

**Интеграция с Android.**
- Готовый AAR. Официальная документация подключает его через JitPack: `implementation("com.github.k2-fsa.sherpa-onnx:sherpa-onnx:v1.13.5")` в Kotlin DSL (пример — Compose-демо `SherpaOnnxSimulateStreamingAsrWearOs`) [S3].
- `jitpack.yml` в репозитории показывает, что JitPack лишь перепубликует `sherpa-onnx-2.0.3.aar` из GitHub Releases [S12]. AAR весит ~52 MB (проверено HEAD-запросом); `minSdk = 21` [S12].
- **Для CI и облачной сессии:** из облачного контейнера `jitpack.io` не открывается (проверено, соединение отклонено), а `github.com/.../releases/download/...` открывается. Варианты: разрешить `jitpack.io` в сети окружения, либо скачивать AAR из GitHub Releases в `app/libs/` (скриптом в setup или в CI) и подключать как `implementation(files(...))`. NDK не нужен, потому что нативные `.so` уже внутри AAR.
- Kotlin API: `OfflineRecognizer`, `OnlineRecognizer`, `Vad` (Silero VAD) [S12].

**Simulated streaming.** Это готовый режим «VAD + непотоковая модель» с отдельными APK-демо: «It uses a non-streaming ASR model for real-time/streaming speech recognition» [S7]. Для суржика это основной способ показывать текст во время записи. Задержка ≈ длительность паузы, по которой VAD закрывает сегмент, плюс время распознавания сегмента (**оценка**: 0.5–2 с).

### 2a. NVIDIA Multilingual FastConformer Hybrid Large (be/de/en/es/fr/hr/it/pl/ru/uk)

- Описание из скрипта экспорта sherpa-onnx (цитата с NGC): «Multilingual FastConformer Hybrid (Transducer and CTC) Large model (around 114M parameters) with Punctuation and Capitalization. It is trained on the NeMo PnC Belarusian, German, English, Spanish, French, Croatian, Italian, Polish, Russian, and Ukrainian ASR sets that contain ~20,000 hours of speech in total… SentencePiece tokenizer with vocabulary size 256 per language (2560 total)» [S9].
- Готовые архивы в релизе `asr-models`: `sherpa-onnx-nemo-fast-conformer-ctc-be-de-en-es-fr-hr-it-pl-ru-uk-20k-int8.tar.bz2` (97.5 MB) и fp32 (415 MB) [S8][S9]. Есть и transducer-вариант (`...-transducer-...-20k`) [S25].
- **Почему подходит для суржика.** Одна модель, общий словарь, на входе не нужно указывать язык. Каждый токен декодируется независимо (CTC), поэтому теоретически модель может переключать язык посреди фразы. Пунктуация и регистр выдаются сразу.
- **Риски.** Публичных WER для ru/uk я не нашёл [S17]. Английского в обучении меньше, чем в Parakeet. Модель непотоковая: нужен VAD. Лицензия на NGC: «NGC Terms of Use, если не указано иное» [S17]. Её нужно уточнить до публикации APK с моделью; для личного использования с загрузкой модели при первом запуске это менее критично.
- **Скорость:** замеров нет. **Оценка:** 114M параметров ≈ размер Whisper base, но без авторегрессионного декодера (CTC). На SD845 ожидаю RTF ≈ 0.05–0.15, RAM ≈ 200–400 MB для int8.

### 2b. NVIDIA Parakeet TDT 0.6B v3 (25 европейских языков)

- В sherpa-onnx: `sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8`. Языки включают Russian (ru) и Ukrainian (uk) [S10]. Модель сама определяет язык без подсказки (карточка на build.nvidia.com, по поисковой выдаче) [S11].
- Файлы: `encoder.int8.onnx` 622 MB, `decoder.int8.onnx` 12 MB, `joiner.int8.onnx` 6.1 MB, всего ≈ 640 MB [S10].
- Скорость из документации: RTF 0.325 на 2 потоках для 3.8-секундного файла, **на десктопе** [S10].
- **Оценка для SD845:** encoder 0.6B int8 на 4 больших ядрах, RTF ≈ 0.5–1.5. Пиковая RAM ≈ 0.9–1.3 GB. На 4 GB устройства это возможно, но рискованно (low-memory killer). Это главный вопрос для замера.
- Есть **готовый APK** `sherpa-onnx-1.12.40-arm64-v8a-simulated_streaming_asr-multi-parakeet_tdt_0.6b_v3.apk`: его можно поставить на Pixel и проверить суржик ещё до написания кода [S10].
- Лицензия модели: CC-BY-4.0 по Hugging Face и NGC; build.nvidia.com упоминает NVIDIA Open Model License [S11]. Перед релизом стоит перепроверить.

### 2c. Whisper в sherpa-onnx

- Поддерживаются `tiny`, `base`, `small`, `medium`, `turbo` и другие; есть int8 ONNX [S26]. Архивы: tiny 111 MB, base 198 MB, small 610 MB, turbo 538 MB [S8].
- **Важно:** реализация обрабатывает только первые 30 секунд входа: «Only waves less than 30 seconds are supported. We process only the first 30 seconds and discard the remaining data» (`offline-recognizer-whisper-impl.h`) [S4]. VAD-нарезка обязательна.
- В 2.0.2 добавили `language` как per-stream override и выдачу распределения вероятностей языка (`lang_probs`) [S12]. Это удобно для выбора языка по фразе (uk или ru) после VAD.
- Плюс: один рантайм с вариантами 2a и 2b, то есть сравнивать можно в одной кодовой базе. Минус: int8 ONNX-декодер Whisper крупный (у tiny.en 105 MB [S26]), whisper.cpp с q5 экономнее по памяти (**оценка**).

### 2d. Только-русские и только-украинские модели в sherpa-onnx

- Streaming: `sherpa-onnx-streaming-t-one-russian-2025-09-08` (123 MB) и `sherpa-onnx-streaming-zipformer-small-ru-vosk-int8-2025-08-16` (23 MB) [S5][S8]. Карточка Vosk streaming-ru даёт 13.7% WER на Common Voice ru (по поисковой выдаче) [S6].
- Не-streaming ru: GigaAM v2 (transducer/CTC, ~160 MB), `zipformer-ru-int8-2025-04-20` (57 MB) [S8].
- uk: Moonshine v2 `base-uk` (135 MB, RTF 0.117 на десктопе) [S21]. Лицензия, по документации Moonshine, некоммерческая (Community License); на суржике модель будет «украинизировать» русские слова (**ожидание**).
- Для суржика всё это годится только в схеме «два распознавателя + выбор по уверенности», которая сложнее и хуже многоязычной модели. Держать как запасной вариант.

### 2e. Прочие многоязычные модели в sherpa-onnx, отсеянные

- **Qwen3-ASR**: в списке языков есть ru, но нет uk [S27].
- **Omnilingual ASR (Meta)**: 1600+ языков, CTC 300M и 1B, int8 [S28]. Покрывает uk и ru, но 300M — тяжёлый кандидат без явного преимущества над FastConformer. Можно добавить четвёртым, если первые два разочаруют.
- **Dolphin**: восточные языки, ru/uk не заявлены [S8].
- **Canary 180M flash**: только en/es/de/fr [S8].

---

## 3. Vosk (Kaldi)

- Офлайн, **настоящий streaming** с «zero-latency response», Apache-2.0, есть Android [S19]. На Maven Central лежит `com.alphacephei:vosk-android:0.3.75` (AAR, зависимость `net.java.dev.jna:jna:5.18.1`, Apache-2.0) [S20]. Демо: `minSdkVersion 21`, ABI armeabi-v7a/arm64-v8a/x86/x86_64, модель распаковывается из assets через `StorageService.unpack`. `SpeechService` работает с микрофона, `SpeechStreamService` — с `InputStream`, то есть с файла [S29]. NDK не нужен.
- Модели одноязычные. По странице alphacephei.com/vosk/models (в среде недоступна, данные из поисковой выдачи): `vosk-model-small-ru-0.22` 45 MB (WER 22.7 / 32.0 / 29.9 / 11.8 на разных тестах), `vosk-model-small-uk-v3-nano` 73 MB (WER «TBD»). Есть крупные модели uk v3 и ru 0.42 (~1.8 GB).
- Качество uk: в сводке egorsmkv Vosk v3 показывает WER 53.25% / CER 38.78% на CV10 [S13]. Подозрительно высокий CER может означать проблему нормализации в бенчмарке, но в любом случае это хуже Whisper small.
- Словарь у Kaldi-моделей фиксирован. Русское слово в украинской модели будет заменено на ближайшее украинское (**ожидание по устройству Kaldi-декодера с лексиконом**).
- **Вывод:** для суржика не подходит как основной движок. Можно взять как дешёвый живой превью-текст во время записи, а финальную транскрипцию делать другой моделью.

---

## 4. Встроенный `SpeechRecognizer` Android 12

Факты из документации [S15][S16]:
- `SpeechRecognizer.createOnDeviceSpeechRecognizer()` и `isOnDeviceRecognitionAvailable()` — **API 31**, то есть на Pixel 3 XL доступны.
- `EXTRA_PREFER_OFFLINE` — API 23, но «Depending on the recognizer implementation, these values may have no effect».
- `EXTRA_AUDIO_SOURCE` (распознать уже записанный файл или поток) — **API 33**. На API 31 доступен только живой микрофон.
- `checkRecognitionSupport()` и `triggerModelDownload()` — **API 33**. На API 31 нельзя программно узнать, установлен ли офлайн-пакет языка, и запросить его загрузку.
- `EXTRA_SEGMENTED_SESSION` (длинная сессия) — API 33. Детекция и переключение языка (`EXTRA_ENABLE_LANGUAGE_DETECTION`, `EXTRA_ENABLE_LANGUAGE_SWITCH`) — **API 34**.
- В описании класса: «this API is not intended to be used for continuous recognition».
- Есть ли офлайн-пакет **украинского** для on-device распознавателя Google на Android 12, подтвердить в первоисточниках не удалось. Это проверяется только на устройстве.

**Вывод:** для 5-минутных заметок на суржике не подходит: один язык на сессию, нет распознавания файла, сессия обрывается на паузах, а наличие офлайн-uk не гарантировано.

---

## Рекомендация: шорт-лист для замеров на устройстве

1. **sherpa-onnx + Multilingual FastConformer CTC int8 (ru/uk/en, 97.5 MB).**
   Единственная найденная *компактная* модель, где ru и uk — родные языки одного словаря. Скорее всего, быстрее реального времени на SD845 и умещается в память с запасом. AAR не требует NDK в CI. Даёт пунктуацию.
2. **sherpa-onnx + Parakeet TDT 0.6B v3 int8 (~640 MB).**
   Вероятно, лучшее качество и лучший английский, автоопределение языка. Вопрос в том, потянет ли SD845 с 4 GB по скорости и памяти. Проверить можно сразу, без кода, через готовый APK simulated-streaming [S10]. Если окажется слишком медленной для живого текста, её можно использовать для фоновой финальной транскрипции после записи.
3. **whisper.cpp `base-q8_0` и `small-q5_1` + Silero VAD с определением языка по сегменту** (или тот же Whisper через sherpa-onnx, чтобы остаться в одном рантайме).
   Базовая линия, с которой сравнивают все остальные, и самый зрелый вариант с большим сообществом. Ожидаемые слабости: суржик внутри одного сегмента сводится к одному языку, tiny/base слабы на uk [S13], а для whisper.cpp в CI нужен NDK/CMake.

Почему именно так: варианты 1 и 2 используют один рантайм (sherpa-onnx). Если победит любой из них, интеграция одна и та же: AAR + VAD + `OfflineRecognizer`, и модели можно менять загрузкой файла. Вариант 3 отвечает на вопрос, стоит ли тащить NDK ради Whisper.

Что не брать: Vosk (одноязычные модели, слабый uk), встроенный `SpeechRecognizer` (ограничения API 31), Moonshine-uk (один язык, некоммерческая лицензия), Qwen3-ASR (нет uk).

---

## Открытые вопросы, на которые должен ответить замер

1. **Качество на суржике.** Нужен тестовый набор из 10–20 реальных заметок владельца с эталонной расшифровкой. Отдельно считать: WER; долю русских слов, «переведённых» в украинский и наоборот; английские вставки; галлюцинации на тишине.
2. **RTF на Pixel 3 XL** для каждого кандидата при 2 и 4 потоках, на 5-минутной записи. Нагрев и троттлинг на длинной записи: SD845 греется, и RTF к концу может вырасти.
3. **Пиковая RAM (PSS)** при загрузке и распознавании. Особенно для Parakeet 0.6B: выживает ли процесс в фоне при 4 GB и не убивает ли его LMK.
4. **Время загрузки модели** (холодный старт) и размер на диске после распаковки.
5. **Задержка simulated streaming:** через сколько миллисекунд после паузы появляется текст фразы и какие параметры VAD (min silence, max speech) дают разумные сегменты для речи владельца.
6. **Поведение Whisper:** авто-язык по сегменту vs принудительный `uk` vs `ru`; помогает ли `initial_prompt` с суржиком.
7. **CPU-фичи SD845:** есть ли `asimddp` (dotprod) и `fphp` в `/proc/cpuinfo`. От этого зависит выбор квантования (q8_0 vs q5_1) в whisper.cpp и скорость int8 в ONNX Runtime.
8. **Лицензии моделей** NVIDIA: NGC Terms of Use для Multilingual FastConformer и CC-BY-4.0 vs NVIDIA Open Model License для Parakeet v3. Можно ли распространять приложение, которое скачивает эти модели.
9. **Есть ли офлайн-uk у Google on-device распознавателя** на этом телефоне. Только для полноты; на выбор это, скорее всего, не повлияет.

---

## Источники

- [S1] whisper.cpp README: размеры и память моделей, квантование, VAD, Android-пример, лицензия MIT. https://github.com/ggml-org/whisper.cpp
- [S2] whisper.cpp `src/whisper.cpp` (автоопределение языка в `whisper_full_with_state`) и `include/whisper.h` (`language`, `detect_language`, `initial_prompt`, `carry_initial_prompt`). https://github.com/ggml-org/whisper.cpp/blob/master/src/whisper.cpp
- [S3] sherpa-onnx docs, «Java for Android» (JitPack, Kotlin DSL). https://github.com/k2-fsa/sherpa/blob/master/docs/source/onnx/java-api/android.rst
- [S4] sherpa-onnx `sherpa-onnx/csrc/offline-recognizer-whisper-impl.h` (ограничение 30 с). https://github.com/k2-fsa/sherpa-onnx/blob/master/sherpa-onnx/csrc/offline-recognizer-whisper-impl.h
- [S5] sherpa-onnx docs, T-one CTC models (streaming, Russian). https://github.com/k2-fsa/sherpa/blob/master/docs/source/onnx/pretrained_models/online-ctc/t-one-ctc-models.rst
- [S6] Карточка alphacep/vosk-model-small-streaming-ru (по поисковой выдаче; HF недоступен из среды). https://huggingface.co/alphacep/vosk-model-small-streaming-ru
- [S7] sherpa-onnx docs, Android prebuilt APK (simulated streaming). https://github.com/k2-fsa/sherpa/blob/master/docs/source/onnx/android/prebuilt-apk.rst
- [S8] sherpa-onnx релиз `asr-models`: список файлов и размеры. https://github.com/k2-fsa/sherpa-onnx/releases/tag/asr-models
- [S9] sherpa-onnx `scripts/nemo/fast-conformer-hybrid-transducer-ctc/run-ctc-non-streaming.sh` (описание модели с NGC, имена архивов). https://github.com/k2-fsa/sherpa-onnx/blob/master/scripts/nemo/fast-conformer-hybrid-transducer-ctc/run-ctc-non-streaming.sh
- [S10] sherpa-onnx docs, parakeet-tdt-0.6b-v3 (языки, файлы, APK, RTF). https://github.com/k2-fsa/sherpa/blob/master/docs/source/onnx/pretrained_models/offline-transducer/nemo/parakeet-tdt-0.6b-v3.rst и вывод `code-nemo/sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8.txt`
- [S11] NVIDIA parakeet-tdt-0.6b-v3: карточки на HF / NGC / build.nvidia.com (лицензия, автоопределение языка; по поисковой выдаче). https://huggingface.co/nvidia/parakeet-tdt-0.6b-v3, https://build.nvidia.com/nvidia/parakeet-tdt-0_6b/modelcard
- [S12] sherpa-onnx репозиторий: `CMakeLists.txt` (версия 2.0.3), `CHANGELOG.md` (2.0.2: per-stream language для Whisper, lang probs), `jitpack.yml`, `android/SherpaOnnxAar/sherpa_onnx/build.gradle.kts` (minSdk 21), `sherpa-onnx/kotlin-api/`. https://github.com/k2-fsa/sherpa-onnx
- [S13] egorsmkv/speech-recognition-uk: сводка WER украинских моделей на Common Voice 10. https://github.com/egorsmkv/speech-recognition-uk
- [S14] whisper.cpp `models/README.md`, `models/download-ggml-model.sh`, `examples/whisper.android/` (`build.gradle`), `CMakeLists.txt`. https://github.com/ggml-org/whisper.cpp/tree/master/examples/whisper.android
- [S15] Android `SpeechRecognizer` reference. https://developer.android.com/reference/android/speech/SpeechRecognizer
- [S16] Android `RecognizerIntent` reference. https://developer.android.com/reference/android/speech/RecognizerIntent
- [S17] NGC: stt_multilingual_fastconformer_hybrid_large_pc (лицензия, языки; по поисковой выдаче). https://catalog.ngc.nvidia.com/orgs/nvidia/teams/nemo/models/stt_multilingual_fastconformer_hybrid_large_pc
- [S18] whisper.cpp issue #89 «Benchmark results». https://github.com/ggml-org/whisper.cpp/issues/89
- [S19] alphacep/vosk-api README. https://github.com/alphacep/vosk-api
- [S20] Maven Central: com.alphacephei:vosk-android 0.3.75 (POM). https://repo1.maven.org/maven2/com/alphacephei/vosk-android/
- [S21] sherpa-onnx docs, Moonshine (v2 base-uk: файлы, RTF). https://github.com/k2-fsa/sherpa/tree/master/docs/source/onnx/moonshine
- [S22] openai/whisper model card (галлюцинации, неравномерность по языкам). https://github.com/openai/whisper/blob/main/model-card.md
- [S23] OpenAI community: «Whisper 3 detects incorrect language, translates instead of transcribes». https://community.openai.com/t/whisper-3-detects-incorrect-language-translates-instead-of-transcribes/828870
- [S24] WikiChip SDM845 (ARMv8.2, Kryo 385 Gold/Silver). https://en.wikichip.org/wiki/qualcomm/snapdragon_800/845
- [S25] sherpa-onnx docs, Lazarus generate-subtitles (transducer-вариант мультиязычной FastConformer). https://github.com/k2-fsa/sherpa/blob/master/docs/source/onnx/lazarus/generate-subtitles.rst
- [S26] sherpa-onnx docs, Whisper tiny.en (список моделей, размеры int8). https://github.com/k2-fsa/sherpa/blob/master/docs/source/onnx/pretrained_models/whisper/tiny.en.rst
- [S27] sherpa-onnx docs, Qwen3-ASR (список языков). https://github.com/k2-fsa/sherpa/blob/master/docs/source/onnx/qwen3-asr/index.rst
- [S28] sherpa-onnx docs, Omnilingual ASR models. https://github.com/k2-fsa/sherpa/blob/master/docs/source/onnx/omnilingual-asr/models.rst
- [S29] alphacep/vosk-android-demo: `app/build.gradle`, `VoskActivity.java`. https://github.com/alphacep/vosk-android-demo
