# Лицензия модели `stt_multilingual_fastconformer_hybrid_large_pc` (sherpa-onnx int8 export)

Исследование по issue mishazawa/tttt#15. Дата: 2026-11-28.

Вопрос: под какой лицензией распространяется модель
`sherpa-onnx-nemo-fast-conformer-ctc-be-de-en-es-fr-hr-it-pl-ru-uk-20k-int8.tar.bz2`
(релиз `asr-models` в k2-fsa/sherpa-onnx), экспорт NVIDIA NeMo
`stt_multilingual_fastconformer_hybrid_large_pc`, и что она разрешает для
open-source APK без денег.

## Вердикт (коротко)

- **Явной открытой лицензии у модели нет.** NGC-карточка, судя по всему,
  ставит модель под **NGC Terms of Use**, а не под CC-BY-4.0 или NVIDIA Open
  Model License. Это видно только по выдержкам из поиска: сама страница NGC из
  контейнера недоступна. Открытой копии на Hugging Face для этой модели найти
  не удалось.
- **sherpa-onnx не добавляет и не меняет лицензию.** В архиве нет ни LICENSE,
  ни README. В метаданных ONNX есть только `model_author = NeMo` и ссылка на
  страницу NGC. Код sherpa-onnx под Apache-2.0, но на веса это не
  распространяется.
- **Текст NGC Terms of Use получить не удалось** (все хосты NVIDIA
  заблокированы). Поэтому ответить точно, что разрешено, нельзя. Косвенные
  признаки (см. ниже) говорят, что NGC ToU — это лицензия на собственное
  использование, а не на перераспространение.
- **Уверенность: низкая–средняя.** Уверенно можно сказать одно: у модели нет
  ясной открытой лицензии. Что именно запрещает NGC ToU, не проверено.

| Вопрос | Ответ | Уверенность |
| --- | --- | --- |
| (1) APK качает модель из релиза sherpa-onnx | Серая зона. Приложение само веса не распространяет, но направляет пользователя к копии, которую выложила третья сторона, и неясно, имела ли она на это право | низкая |
| (2) Перевыложить файлы модели в свой GitHub Release | Скорее **не разрешено** без явного согласия NVIDIA: нет лицензии, дающей право на redistribution | средняя |
| (3) Атрибуция / текст лицензии в приложении | Формального обязательного текста не найдено (это не CC-BY). Разумный минимум описан ниже | низкая |
| (4) Некоммерческие и другие ограничения | Неизвестны: текст NGC ToU не прочитан. Явного «non-commercial» в найденных выдержках нет | низкая |

## Что удалось проверить и откуда

### 1. Происхождение архива (первичный источник: код sherpa-onnx на GitHub)

Архив собирает workflow
`.github/workflows/export-nemo-fast-conformer-hybrid-transducer-ctc-non-streaming.yaml`
(k2-fsa/sherpa-onnx, HEAD `4ef1e51d`), вызывая
`scripts/nemo/fast-conformer-hybrid-transducer-ctc/run-ctc-non-streaming.sh`:

```bash
url=https://catalog.ngc.nvidia.com/orgs/nvidia/teams/nemo/models/stt_multilingual_fastconformer_hybrid_large_pc
name=$(basename $url)
...
./export-onnx-ctc-non-streaming.py --model $name --doc "$doc"

d=sherpa-onnx-nemo-fast-conformer-ctc-be-de-en-es-fr-hr-it-pl-ru-uk-20k-int8
```

Скрипт `export-onnx-ctc-non-streaming.py` скачивает веса через
`nemo_asr.models.ASRModel.from_pretrained(model_name=...)`, то есть с NGC.
Затем экспортирует только CTC-ветку и делает int8 через `quantize_dynamic`.
Шаг «Release» в workflow заливает `*.tar.bz2` в `k2-fsa/sherpa-onnx`, tag
`asr-models`, и параллельно в `huggingface.co/csukuangfj/<model>`.

Ни скрипт, ни workflow не кладут в пакет файл лицензии. Для сравнения: у
экспорта Parakeet v3 (`scripts/nemo/parakeet-tdt-0.6b-v3/README.md`) есть
`license: cc-by-4.0` и раздел «Attribution». У этой модели такого README нет.

### 2. Содержимое архива (проверено скачиванием из GitHub Release)

`tar tjvf` архива (102 261 698 байт, файлы датированы 2025-07-08):

```
model.int8.onnx   (132 445 134 bytes)
tokens.txt
test_wavs/{en,de,es,fr,hr,it,po,ru,uk}-*.wav
```

Файлов LICENSE, README или NOTICE **нет**. В метаданных `model.int8.onnx`
среди прочего есть:

```
model_author = NeMo
url          = https://catalog.ngc.nvidia.com/orgs/nvidia/teams/nemo/models/stt_multilingual_fastconformer_hybrid_large_pc
comment      = Only the CTC branch is exported
```

Ключа `license` нет. Вывод: sherpa-onnx публикует производную (экспорт и
квантизацию) без собственной лицензии на веса, а права наследуются от
исходной модели на NGC.

Сам sherpa-onnx лицензирован под Apache-2.0 (`LICENSE` в корне репозитория).
Это лицензия на код, а не на веса NVIDIA.

### 3. Лицензия исходной модели на NGC (только по результатам поиска)

Хосты `catalog.ngc.nvidia.com`, `ngc.nvidia.com`, `api.ngc.nvidia.com`,
`docs.nvidia.com`, `developer.download.nvidia.com` и `forums.developer.nvidia.com`
из контейнера недоступны (proxy 403 или DNS). Всё в этом разделе взято
**только из выдержек веб-поиска**, саму страницу я не видел.

По выдержкам, страница модели на NGC (версия 1.21.0, изменена 2023-07-20)
говорит примерно так:

> «License to use this model is covered by the NGC TERMS OF USE unless another
> License/Terms Of Use/EULA is clearly specified»

и

> «By downloading the public and release version of the model, you accept the
> terms and conditions of the NGC TERMS OF USE»

(цитаты восстановлены из сниппетов поисковика, дословность не гарантирована).

Для сравнения, по тем же выдержкам у соседних моделей лицензии разные:
`stt_it_fastconformer_hybrid_large_pc` выходит под «CC-BY-4 License» (и лежит
на Hugging Face), а `stt_multilingual_fastconformer_hybrid_large_pc_blend_eu`
под тем же NGC ToU.

Hugging Face: поиск не нашёл репозитория
`nvidia/stt_multilingual_fastconformer_hybrid_large_pc`, и проверить напрямую
нельзя (huggingface.co заблокирован). Это **не доказано**: такой репозиторий
может существовать. Проверить его стоит в первую очередь (см. «Что можно
сделать»).

### 4. Позиция NVIDIA о лицензии NeMo-чекпойнтов (первичный источник: GitHub)

NVIDIA-NeMo/NeMo, Discussion #1681 «Licence of pretrained models»
(прочитано через WebFetch):

- 2021-01-28, okuchaiev (NVIDIA, отмечено как ответ):
  > «NeMo software is released under Apache 2.0 license»
  > «Pre-trained checkpoints which you can find on NVIDIA NGC are under CC-BY-4
  > unless another License is clearly specified for the model.»
- 2022-06-16, okuchaiev, обновление:
  > «Unless specified otherwise, NeMo models on NGC are under CC-BY-4.0 license.»
  > «Going forward we plan on clearly specify a license with each individual
  > model, so please pay attention to the model cards.»
- 2024-10-28, gullabi (пользователь):
  > «It seems the NGC TOU has changed, I cannot find the above commented
  > passage, neither any mention of an open license in the model cards.»
- 2024-10-29, GreatHalf (пользователь):
  > «It appears to me that all Nvidia models published on huggingface still
  > have their cc-by-4.0 license.» … «NGC-exclusive models however are harder
  > to figure out.»

Как это читать: правило «по умолчанию CC-BY-4.0» действует, только если на
карточке не указано иное. У нашей модели, по выдержкам, указано иное: NGC
Terms of Use. То есть правило по умолчанию к ней, скорее всего, **не
применяется**. Модель 2023 года, а заявление 2022 года сделано в обсуждении,
а не в лицензионном документе. Опираться на него можно лишь как на довод в
переписке с NVIDIA.

### 5. Что известно о NGC Terms of Use (только вторичные источники)

Текст NGC ToU прочитать не удалось. Из поиска:

- Пост на NVIDIA Developer Forums («Can I allow users of my cloud computing
  environment to use NGC docker containers?») пересказывает NGC ToU как
  «non-exclusive, non-transferable, non-sublicensable license» для
  собственного использования зарегистрированным пользователем, **без права
  перераспространения**. Речь там о контейнерах, это прочтение пользователя, а
  не официальный текст.
- Другие договоры NVIDIA (NVIDIA Cloud Agreement, Product-Specific Terms for AI
  Products, Model Evaluation License) регулируют другие продукты. На эту модель
  их переносить нельзя.

Отдельного условия «только некоммерческое использование» в выдержках не
встретилось. Но отсутствие в выдержке ничего не доказывает.

## Разбор по пунктам вопроса

**(1) APK, который при первом запуске качает архив из релиза sherpa-onnx.**
Приложение не содержит весов и не распространяет их само: файл отдаёт
GitHub-релиз k2-fsa. Юридически это слабее, чем перевыкладывание. Но:
- если NGC ToU запрещает redistribution, то сама копия в `asr-models` может
  быть неразрешённой, а приложение массово направляет к ней пользователей;
- пользователь при этом не принимает NGC ToU, хотя страница NGC делает
  принятие условием скачивания.
Практический риск для личного некоммерческого проекта низкий (k2-fsa
распространяет эти файлы открыто с 2025 года), но **правового основания,
которое можно процитировать, нет**.

**(2) Перевыложить файлы в собственный GitHub Release.**
Это прямое перераспространение весов NVIDIA (в виде производной: экспорт и
int8). Без CC-BY-4.0 или явного разрешения права на это не видно. Если
окажется, что модель на самом деле под CC-BY-4.0 (например, найдётся HF-копия
с `license: cc-by-4.0`), то перевыкладывание допустимо с атрибуцией и пометкой
об изменениях.

**(3) Атрибуция и текст лицензии в приложении.**
Обязательного текста для NGC ToU не найдено. Если модель используется, разумный
минимум (не юридическое требование, а хорошая практика) такой: на экране
«О приложении / Лицензии» указать «Speech recognition model:
stt_multilingual_fastconformer_hybrid_large_pc by NVIDIA (NeMo), exported to
ONNX by the sherpa-onnx project (Apache-2.0)», дать ссылку на карточку NGC и
пометку «NVIDIA does not endorse this app». Если лицензия окажется CC-BY-4.0,
атрибуция обязательна (CC BY 4.0, Section 3(a)): автор, ссылка на лицензию,
указание на изменения (CTC-only export, int8 quantization).

**(4) Некоммерческие и прочие ограничения.**
Неизвестны. Проект некоммерческий, поэтому non-commercial-оговорка, если она
есть, вероятно, не помешала бы пункту (1). Главное ожидаемое ограничение NGC ToU
другое: запрет на перераспространение и сублицензирование (см. раздел 5, не
проверено).

## Что не удалось проверить

- Полный текст карточки на NGC (раздел License) и сам текст NGC Terms of Use:
  хосты NVIDIA заблокированы в контейнере.
- Существует ли `huggingface.co/nvidia/stt_multilingual_fastconformer_hybrid_large_pc`
  и какая там лицензия: huggingface.co заблокирован, поиск ничего не нашёл.
- Что указано в HF-зеркале `csukuangfj/sherpa-onnx-nemo-fast-conformer-ctc-be-de-en-es-fr-hr-it-pl-ru-uk-20k-int8`:
  заблокировано. По коду workflow README туда не кладётся.
- Документация k2-fsa.github.io/sherpa: в исходниках `k2-fsa/sherpa`
  (`docs/source/onnx/...`) эта модель вообще не описана, лицензионных пометок
  нет.

## Что владелец может сделать (решение за владельцем)

1. **Открыть карточку NGC в браузере** и прочитать раздел License и ссылку на
   NGC Terms of Use. Проверить, нет ли там CC-BY-4.0 или другой открытой
   лицензии. Это 5 минут, и вопрос может закрыться сразу.
2. **Проверить Hugging Face**: `huggingface.co/nvidia/stt_multilingual_fastconformer_hybrid_large_pc`.
   Если там `license: cc-by-4.0`, то пункты (1)–(3) решаются: атрибуция плюс
   пометка об изменениях.
3. **Спросить**: issue в NVIDIA-NeMo (по образцу Discussion #1681) или
   в k2-fsa/sherpa-onnx (на каком основании перераспространяются NGC-only
   модели в `asr-models`).
4. **Выбрать модель с ясной лицензией.** Например, `parakeet-tdt-0.6b-v3`
   (CC-BY-4.0; у sherpa-onnx есть экспорт с README и атрибуцией). У неё 25
   европейских языков, включая ru, uk, pl, hr, de, en, es, fr, it, но **нет
   белорусского (be)**. Модель крупнее (0.6B против ~114M параметров) и
   устроена как transducer, а не CTC. Это влияет на размер загрузки и скорость
   на Pixel 3 XL, проверять отдельно. Ещё вариант: монолингвальные FastConformer
   на HF под CC-BY-4.0 (`stt_ru_…`, `stt_it_…` и т. п.), если их лицензию
   подтвердить на HF.
5. **Принять риск осознанно:** оставить скачивание из релиза sherpa-onnx (без
   перевыкладывания), с атрибуцией и пометкой в README, что лицензия весов не
   подтверждена.

## Источники

Первичные (прочитаны напрямую):
- k2-fsa/sherpa-onnx @ `4ef1e51d`:
  `.github/workflows/export-nemo-fast-conformer-hybrid-transducer-ctc-non-streaming.yaml`,
  `scripts/nemo/fast-conformer-hybrid-transducer-ctc/run-ctc-non-streaming.sh`,
  `scripts/nemo/fast-conformer-hybrid-transducer-ctc/export-onnx-ctc-non-streaming.py`,
  `scripts/nemo/fast-conformer-hybrid-transducer-ctc/README.md`,
  `scripts/nemo/parakeet-tdt-0.6b-v3/README.md`, `LICENSE`.
- Архив https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-nemo-fast-conformer-ctc-be-de-en-es-fr-hr-it-pl-ru-uk-20k-int8.tar.bz2
  (содержимое и метаданные ONNX).
- k2-fsa/sherpa @ `f1ec22ef`: `docs/source/onnx/pretrained_models/offline-ctc/nemo/`
  (модель не описана).
- https://github.com/NVIDIA-NeMo/NeMo/discussions/1681

Только из результатов поиска (не открыты, дословность не гарантирована):
- https://catalog.ngc.nvidia.com/orgs/nvidia/teams/nemo/models/stt_multilingual_fastconformer_hybrid_large_pc
- https://catalog.ngc.nvidia.com/orgs/nvidia/nemo/models/stt_it_fastconformer_hybrid_large_pc/-
- https://catalog.ngc.nvidia.com/orgs/nvidia/nemo/models/stt_multilingual_fastconformer_hybrid_large_pc_blend_eu/-
- https://forums.developer.nvidia.com/t/can-i-allow-users-of-my-cloud-computing-environment-to-use-ngc-docker-containers/64176
