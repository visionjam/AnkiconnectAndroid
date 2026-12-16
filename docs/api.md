# Actions

All actions here work exactly the same as [Anki-Connect](https://git.sr.ht/~foosoft/anki-connect#supported-actions) unless specified otherwise.

> Applies to the personal build **2.0.0-vj.1** (Kotlin + Compose Material 3 rewrite). The action
> set, parameter shapes and JSON envelopes are unchanged from 1.18.0-vj.2.

All calls support the version `<= 4` and `> 4` format.
Versions `<= 4` returns the plain result on success (with no JSON object wrapping said result).
However, versions `> 4` returns a JSON of the following format on success:
```
{
    "result": (result),
    "error": null
}
```

On error, all versions will send the following:
```
{
    "result": null,
    "error": (error)
}
```

Do not expect the error message to be the exact same as the PC Anki-Connect error messages.

<br>

## Authentication

Like the desktop Anki-Connect add-on, this app generates an API key (Settings → Security). Requests
from outside localhost must include it. By default apps on the phone (localhost) do **not** need the
key; enable `Require API key from this device too` to change that.

The key can be supplied in any of these ways:

* a top-level `key` field in the JSON body (Anki-Connect compatible), e.g.
  `{"action":"version","version":6,"key":"..."}`
* a `key` query parameter, e.g. `/localaudio/get/?term=...&reading=...&key=...`
* an `X-Api-Key` header

A request without a valid key gets (same message and shape as desktop Anki-Connect):

```
{
    "result": null,
    "error": "valid api key must be provided"
}
```

`requestPermission` is exempt from the key check, like desktop Anki-Connect, so a client can
discover whether a key is required before it has one.

`Require API key` can be turned off, but that leaves the server open to anything that can reach it.

<br>

## Deck Actions

### `deckNames`
* See: [Anki-Connect `deckNames`](https://git.sr.ht/~foosoft/anki-connect#codedecknamescode)
* Used by Yomichan

### `deckNamesAndIds`
* See: [Anki-Connect `deckNamesAndIds`](https://git.sr.ht/~foosoft/anki-connect#codedecknamesandidscode)
* Used by Yomichan

<br>

## Model Actions

### `modelNames`
* See: [Anki-Connect `modelNames`](https://git.sr.ht/~foosoft/anki-connect#codemodelnamescode)
* Used by Yomichan

### `modelNamesAndIds`
* See: [Anki-Connect `modelnamesandids`](https://git.sr.ht/~foosoft/anki-connect#codemodelnamesandidscode)
* Used by Yomichan

### `modelFieldNames`
* See: [Anki-Connect `modelFieldNames`](https://git.sr.ht/~foosoft/anki-connect#codemodelfieldnamescode)
* Used by Yomichan

### `modelStyling`
* See: [Anki-Connect `modelStyling`](https://git.sr.ht/~foosoft/anki-connect#codemodelstylingcode)
* Reads `params.modelName` and returns `{"css": "..."}` from AnkiDroid's note type (`models/<mid>`).
* Added by this custom build; upstream Lolle 1.17.5 does not implement it.

### `updateModelStyling`
* See: [Anki-Connect `updateModelStyling`](https://git.sr.ht/~foosoft/anki-connect#codeupdatemodelstylingcode)
* Takes `params.model = {name, css}` and writes only the `CSS` column of the note type.
  AnkiDroid rejects any other column on this route (notably `FIELD_NAMES`).
* **Note types are schema data**: the first AnkiWeb sync after a change asks for a one-way
  (full) upload. Batch style edits instead of changing them repeatedly.

### `modelTemplates`
* See: [Anki-Connect `modelTemplates`](https://git.sr.ht/~foosoft/anki-connect#codemodeltemplatescode)
* Returns `{"<template name>": {"Front": "...", "Back": "..."}}` from
  `models/<mid>/templates`.

### `updateModelTemplates`
* See: [Anki-Connect `updateModelTemplates`](https://git.sr.ht/~foosoft/anki-connect#codeupdatemodeltemplatescode)
* Takes `params.model = {name, templates: {"Card 1": {Front, Back}}}`. AnkiDroid refuses bulk
  template updates and refuses `MODEL_ID`/`ORD` in the values, so each template is written
  individually through `models/<mid>/templates/<ord>` with only the format columns.
* Same full-sync caveat as `updateModelStyling`.

### `createModel`
* See: [Anki-Connect `createModel`](https://git.sr.ht/~foosoft/anki-connect#codecreatemodelcode)
* Supports `modelName`, `inOrderFields`, `css` and `cardTemplates` (`Name`/`Front`/`Back`).
  Returns the new model ID.
* **`isCloze` is rejected**: AnkiDroid's `addNewCustomModel` cannot create cloze note types, and
  silently creating a normal model would be worse than an error.

<br>

## Note Actions

### `findNotes`
* See: [Anki-Connect `findNotes`](https://git.sr.ht/~foosoft/anki-connect#codefindnotescode)
* Attempting to escape a query with spaces using quotes will not work, unless
    AnkiDroid is using the new (Rust) backend.
    For example, the following query will not work: `"Note:My Mining Note"`
* Expect this to take longer to run compared to the PC version of Anki-Connect.
* Used by Yomichan

### `guiBrowse`
* See: [Anki-Connect `guiBrowse`](https://git.sr.ht/~foosoft/anki-connect#codeguibrowsecode)
* This call only works with AnkiDroid versions past [October 8, 2022](https://github.com/ankidroid/Anki-Android/pull/11899) (2.16alpha88 and above)
* Used by Yomichan

### `canAddNotes`
* See: [Anki-Connect `canAddNotes`](https://git.sr.ht/~foosoft/anki-connect#codecanaddnotescode)
* Internally, this behaves entirely different from Anki-Connect. Anki-Connect literally attempts to add
    a note (without saving the collection) in order to determine whether the note can be added or not.
    AnkiConnect Android instead queries the collection with the first field, and sees if any other cards
    exist.
    For example, if your first field was `Word`, `canAddNotes` determines whether a note can be added
    or not by seeing if the query `Word:(WORD FIELD CONTENTS)` finds any matches.
    Finding any match will return `false`, and no matches will return `true`.
* Because this internally queries the database, this action suffers from the same problems as `findNotes`.
    To guarantee the correctness of the query, you must use the new backend.
* If all notes have the same model, then the call is optimized as we can call an internal Ankidroid API
    function on the entire set of data.
* Used by Yomichan

### `canAddNotesWithErrorDetail`
* See: [Anki-Connect `canAddNotesWithErrorDetail](https://git.sr.ht/~foosoft/anki-connect#codecanaddnoteswitherrordetailcode)
* Currently, if a card fails `canAddNotes`, the error message will always say it's due to it being a duplicate, even if there was a different reason for the failure (For example, in Anki-Connect a card could fail the `canAddNotes` check if the first field was empty).
* Used by Yomitan

### `notesInfo`
* See: [Anki-Connect `notesInfo`](https://git.sr.ht/~foosoft/anki-connect#codenotesinfocode)
* `cards` is always an empty list: AnkiDroid does not expose real card IDs to third-party apps.
* Used by Yomitan

### `addNote`
* See: [Anki-Connect `addNote`](https://git.sr.ht/~foosoft/anki-connect#codeaddnotecode)
* Used by Yomichan
* Anki-Connect desktop allows using various formats for the media file, but this api currently only
  supports using the `url` and `data` field. Does not support `skipHash` for the `url` field.
  All of `picture`, `audio` and `video` are supported.

### `updateNoteFields`
* See: [Anki-Connect `updateNoteFields`](https://git.sr.ht/~foosoft/anki-connect#codeupdatenotefieldscode)
* See [addNote](#addnote) for supported media actions.

### `getTags`
* See: [Anki-Connect `getTags`](https://git.sr.ht/~foosoft/anki-connect#codegettagscode)
* Returns every distinct tag in the collection, sorted.

### `addTags`
* See: [Anki-Connect `addTags`](https://git.sr.ht/~foosoft/anki-connect#codeaddtagscode)
* Takes `params.notes` (note IDs) and `params.tags` (space-separated string; an array is accepted
  too). Existing tags are kept; the result is the set union.

### `removeTags`
* See: [Anki-Connect `removeTags`](https://git.sr.ht/~foosoft/anki-connect#coderemovetagscode)
* Same parameters as `addTags`; removes only the requested tags.

### `deleteNotes`
* See: [Anki-Connect `deleteNotes`](https://git.sr.ht/~foosoft/anki-connect#codedeletenotescode)
* Takes `params.notes` (note IDs). AnkiDroid removes the notes and their cards for real
  (`col.removeNotes`), not just from a deck.
* A note ID that does not exist raises `note was not found: <id>` instead of silently succeeding.

<br>

## Card Actions

### `findCards`
* See: [Anki-Connect `findCards`](https://git.sr.ht/~foosoft/anki-connect#codefindcardscode)
* **Returns real card IDs** (AnkiDroid's `cards` route exposes `col.findCards(query)`), so the IDs
  can be passed to `cardsInfo`, `changeDeck`, `suspend` and `areSuspended`.
* The query uses Anki search syntax, not SQL. `deck:current`, `is:new`, `tag:*` and `nid:` work;
  searching by deck name (`deck:Foo`) does not on AnkiDroid.
* AnkiDroid renders every matching card even when only the ID is requested, so a very broad query
  (for example the whole collection) is slower than on desktop.
* Used by Yomitan (with the "Suspend new cards" setting)

### `cardsInfo`
* See: [Anki-Connect `cardsInfo`](https://git.sr.ht/~foosoft/anki-connect#codecardsinfocode)
* Returns real scheduling data: `cardId`, `note`, `ord`, `fieldOrder`, `fields`, `question`,
  `answer`, `modelName`, `deckName`, `css`, `factor`, `interval`, `type`, `queue`, `due`, `reps`,
  `lapses` and `left`.
* `mod` is always `0`: AnkiDroid's card route does not expose the card modification time.
* Unknown card IDs are skipped rather than failing the whole call.
* Used by Yomitan

### `suspend`
* See: [Anki-Connect `suspend`](https://git.sr.ht/~foosoft/anki-connect#codesuspendcode)
* Accepts the real card IDs returned by `findCards`; resolves each card's note/ordinal and writes
  `SUSPEND=1` through the `schedule` route.
* Used by Yomitan (with the "Suspend new cards" setting)

### `areSuspended`
* See: [Anki-Connect `areSuspended`](https://git.sr.ht/~foosoft/anki-connect#codearesuspendedcode)
* Returns one boolean per card (`true` when the card's queue is `-1`).
* Added so clients that check suspension before calling `suspend` (for example the AnkiMCP
  `suspend` tool) work instead of failing on an unsupported action.

### `changeDeck`
* See: [Anki-Connect `changeDeck`](https://git.sr.ht/~foosoft/anki-connect#codechangedeckcode)
* Takes `params.cards` and `params.deck`. AnkiDroid only allows card updates of `DECK_ID` and
  `FLAGS`, and refuses filtered decks.

<br>

## Deck Actions

### `deckStats`
* See: [Anki-Connect `deckStats`](https://git.sr.ht/~foosoft/anki-connect#codedeckstatscode)
* Returns `deck_id`, `name`, `new_count`, `learn_count`, `review_count` and `total_in_deck`.
* Counts come from AnkiDroid's `deck_count` array, which the provider emits in the order
  `[learning, review, new]` and which includes subdecks (like the deck picker).
* `total_in_deck` uses the `deck:"<name>"` search; if AnkiDroid returns nothing for that query the
  value falls back to the sum of the three due counts.

### `createDeck`
* See: [Anki-Connect `createDeck`](https://git.sr.ht/~foosoft/anki-connect#codecreatedeckcode)
* Takes `params.deck` and returns the new deck ID. Duplicate or invalid names raise an error.

<br>

## Media Actions

### `storeMediaFile`
* See: [Anki-Connect `storeMediaFile`](https://git.sr.ht/~foosoft/anki-connect#codestoremediafilecode)
* Filenames will get a random number appended to the end of them, i.e. `file.png` becomes `file_123456789.png`
* Used by Yomichan

<br>

## Miscellaneous Actions

### `multi`
* See: [Anki-Connect `multi`](https://git.sr.ht/~foosoft/anki-connect#codemulticode)
* Used by Yomichan

### `requestPermission`
* See: [Anki-Connect `requestPermission`](https://git.sr.ht/~foosoft/anki-connect#coderequestpermissioncode)
* Always grants permission (`{"permission": "granted", "requireApiKey": false, "version": 6}`); there is no API-key or origin concept on Android.
* Used by KOReader's AnkiConnect plugin
