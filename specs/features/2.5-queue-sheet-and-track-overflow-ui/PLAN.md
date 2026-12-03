# Implementation Plan: Interactive Queue Sheet & Track Overflow Menu UI

**Project:** Navifield  
**Milestone:** 2 — Streaming Playback, Player UI & Telemetry  
**Feature ID:** `2.5`  
**Dependencies:** `1.2`, `1.6`, `2.3`, `2.4`  
**Governed By:** [`CONSTITUTION.md`](../../CONSTITUTION.md) (v1.3), [`DESIGN_SYSTEM.md`](../../DESIGN_SYSTEM.md) (v1.2), [`SPEC.md`](./SPEC.md) (Ready v1.2)

---

## 1. Architecture & File Map

```text
shared/src/
├── commonMain/kotlin/com/navifield/
│   ├── di/
│   │   └── SharedModule.kt                   # Registers QueueSheetViewModel
│   └── ui/
│       ├── components/
│       │   ├── MediaCards.kt                 # Upgrades TrackSearchRow with isActive, isOffline, onOverflowClick
│       │   └── TrackOverflowMenu.kt          # Play Next, Add to Queue (+ nullable slots for 3.2/4.1)
│       ├── player/
│       │   ├── QueueSheetViewModel.kt        # QueueSheetUiState, moveUpcomingItem, removeItem, skipToUpcomingItem
│       │   └── QueueBottomSheet.kt           # Now Playing + Manual Up Next (drag/customActions + SwipeToDismissBox)
│       ├── detail/
│       │   ├── AlbumDetailScreen.kt          # Wires TrackOverflowMenu on TrackRow ⋮
│       │   ├── ArtistDetailScreen.kt         # Wires TrackOverflowMenu on TrackRow ⋮
│       │   └── PlaylistDetailScreen.kt       # Wires TrackOverflowMenu on TrackRow ⋮
│       ├── search/
│       │   └── SearchScreen.kt               # Wires TrackOverflowMenu on TrackSearchRow ⋮
│       └── NavifieldRoot.kt                  # Hosts QueueBottomSheet & wires NowPlayingSheet Queue button
├── commonTest/kotlin/com/navifield/ui/player/
│   └── QueueSheetViewModelTest.kt
└── androidHostTest/kotlin/com/navifield/ui/
    ├── player/QueueBottomSheetUiTest.kt      # Active track guard, customActions reorder, swipe-remove, >= 48.dp
    └── components/TrackOverflowMenuUiTest.kt # Play Next / Add to Queue + SearchScreen & Detail integration
```

---

## 2. UI & Gesture Decisions

* **`QueueSheetViewModel`:**
  * Observes `QueueRepository.observeQueue()` and maps `PlaybackQueueState` into `QueueSheetUiState`:
    * `nowPlaying = state.items.getOrNull(state.currentIndex)`
    * `upcomingItems = if (state.currentIndex >= 0 && state.currentIndex < state.items.lastIndex) state.items.subList(state.currentIndex + 1, state.items.size) else emptyList()`
  * `moveUpcomingItem(fromOffset, toOffset)`: validates both offsets within `0 until upcomingItems.size`, maps to `(currentIndex + 1 + fromOffset)` and `(currentIndex + 1 + toOffset)`, and calls `queueRepository.moveItem(...)`.
  * `removeItem(queueEntryId)`: delegates to `queueRepository.removeItem(queueEntryId)`.
  * `skipToUpcomingItem(offset)`: delegates to `queueRepository.skipToIndex(currentIndex + 1 + offset)`.
* **`QueueBottomSheet` (Zero Third-Party Drag Dependencies):**
  * Uses Compose Material 3 `ModalBottomSheet` (`NavifieldTheme.colors.surfaceElevated`) with:
    * Optional header actions slot (`onSaveQueueAsPlaylist: (() -> Unit)? = null` for `4.1`, `infinitePlayEnabled: Boolean? = null` / `onToggleInfinitePlay: ((Boolean) -> Unit)? = null` for `4.2`).
    * Pinned **Now Playing** item (never wrapped in `SwipeToDismissBox` and no drag handle).
    * **Manual Up Next** (plus optional **Auto-Queued** section parameter `autoQueuedItems: List<QueueItem> = emptyList()` or badge rendering for `QueueItemSource.AUTO_INFINITE` in `4.2`).
    * Each upcoming item row:
      * Wrapped in `SwipeToDismissBox` (`enableDismissFromStartToEnd = false`, `enableDismissFromEndToStart = true`, invoking `onRemoveItem(item.queueEntryId)` on `EndToStart` confirmation).
      * Includes a `>= 48.dp x 48.dp` drag handle `IconButton` / `Box` (`Icons.Filled.DragHandle`, `contentDescription = "Reorder track"`) using `pointerInput(item.queueEntryId)` `detectVerticalDragGestures` that tracks vertical pixel offset divided by measured item height and swaps steps clamped within `0..upcomingItems.lastIndex`.
      * Declares `semantics { customActions = listOf(...) }` with `"Move up"` (when `offset > 0`) and `"Move down"` (when `offset < upcomingItems.lastIndex`) so screen readers and Robolectric tests can trigger deterministic reorders cleanly.
* **`TrackOverflowMenu` & `TrackSearchRow`:**
  * `TrackOverflowMenu` renders an anchored `DropdownMenu` (or modal sheet) with `>= 48.dp`-tall rows: **Play Next**, **Add to Queue**, plus optional nullable `onDownloadOffline: (() -> Unit)? = null` (`3.2`) and `onAddToLocalPlaylist: (() -> Unit)? = null` (`4.1`).
  * `TrackSearchRow` (`MediaCards.kt`) gains optional parameters `isActive: Boolean = false`, `isOffline: Boolean = false`, `isLocallyAvailable: Boolean = false`, `onOverflowClick: (() -> Unit)? = null` (rendering `>= 48.dp` `MoreVert` button when `onOverflowClick != null` so existing Search UI tests remain 100% compatible).

---

## 3. Verification Gate

```bash
./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest
./gradlew :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest
./gradlew :androidApp:assembleDebug
```
