# Sprint 03.6 — Reader improvements

## Goal
Improve FB2 navigation and reading-state persistence, and add automated parser coverage before closing the reader work.

## Implemented
- FB2 sections preserve nesting depth for an indented table of contents.
- Parent sections are emitted before their nested sections, preserving natural reading order.
- FB2 and FB2.ZIP reader parsing has dedicated Robolectric unit tests.
- Tests cover top-level and nested sections, titles, reading order, ZIP extraction, ZIP without FB2, multiple FB2 entries and malformed XML.
- Reader test task is included in Android CI.
- Existing reader state stores current page/section, theme, font size and multiple bookmarks per book.

## Remaining device checks
- Verify nested FB2 contents and parent-first ordering on a real device.
- Verify adding, removing and opening multiple bookmarks for PDF and FB2.
- Verify last position, theme and font size after closing and reopening a book.
- Exercise large PDF/FB2 files on Samsung Galaxy A15 and observe memory behavior.

## Known limitations
- FB2 embedded images and full rich-text formatting are not rendered yet.
- PDF rendering is limited to the current page; large-file performance still needs device validation.
- OCR for scanned PDFs is not included.

## Exit criteria
- Reader parser tests pass in CI.
- Debug APK and existing database/import tests pass.
- User confirms the reader checks on a physical Android device.
