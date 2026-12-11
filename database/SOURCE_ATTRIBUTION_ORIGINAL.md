# Open vocabulary data attribution

`open_vocabulary_seed.sql` is a derived vocabulary dataset distributed under **CC BY-SA 4.0**. Keep this notice with the SQL file and any redistributed copy.

## English–Vietnamese dictionary

- Source: [Skypedia English–Vietnamese Dictionary](https://github.com/skypediacode/english-vietnamese-dictionary), created by Skypedia and derived from the [MinhQND Dictionary](https://github.com/minhqnd/dictionary) and other referenced open linguistic resources.
- License: [Creative Commons Attribution–ShareAlike 4.0 International](https://creativecommons.org/licenses/by-sa/4.0/).
- Imported fields: English headword, Vietnamese definitions, and source part-of-speech codes.
- Deliberately excluded: IPA and example sentences. The source attribution says that some IPA values were backfilled by a G2P pipeline and that example sentences were generated; neither field is imported into MySQL.
- Changes: definitions for one headword are combined into one MySQL row; duplicate headwords are normalized and merged; the existing database is checked case-insensitively so the seed does not duplicate a word already present under another category.

## English IPA

- Source: [`en_US.txt` in open-dict-data/ipa-dict](https://github.com/open-dict-data/ipa-dict/blob/master/data/en_US.txt).
- License: The repository states MIT applies unless a third-party dataset has its own terms. Its README identifies the US English data as based on modified `cmudict-ipa`, which derives from the CMU Pronouncing Dictionary. The repository's [MIT notice](https://github.com/open-dict-data/ipa-dict/blob/master/LICENSE) and the original [CMUdict redistribution notice](https://github.com/cmusphinx/cmudict/blob/master/LICENSE) are both included in `database/source/`.
- Imported fields: US English IPA copied verbatim only when the normalized English headword exactly matches. No pronunciation is generated or inferred.
- Changes: IPA is joined to the Vietnamese dictionary on normalized headword; unmatched words have `ipa` set to `NULL`.
- Source file SHA-256: `2AF6F154A5C363275F052D1F85ACEDEF38ED185CA9745AA4314BE77F6B70DE67`.
- Included notice hashes: `ipa_LICENSE.txt` `2C6A7E4C71F834A8FC0114FA4F65CA85E80BC4B4DC7ED08746963A09A7B0D177`; `cmudict_LICENSE.txt` `BD4CE8E44170A5F9F481310CA85C51DE3C4F851A65E679B40E603B143BD3542A`.

## Frequency ranking

- Source: [Nonkid open data](https://nonkid.com/open-data), “5,000 common English words”.
- License: [Creative Commons Attribution 4.0 International](https://creativecommons.org/licenses/by/4.0/).
- The included `database/source/common_english_words.csv` contains only `rank` and `word`. Definition and example columns were removed and are not used.
- Nonkid says its order comes from [wordfreq](https://github.com/rspeer/wordfreq); the wordfreq data is licensed CC BY-SA 4.0. The rank is used only to derive approximate study bands (top 1,500, next 2,000, remaining ranked words). These bands are not official CEFR levels. Dictionary entries outside the ranked list default to `ADVANCED` because no verified level is available.

## Reuse

This SQL is a database-compatible adaptation of the sources above. It is provided under CC BY-SA 4.0, with attribution and changes recorded here. The project does not import the Vietnamese dictionary source's generated examples or generated IPA values; its IPA values come only from the separately attributed open-dict-data source.
