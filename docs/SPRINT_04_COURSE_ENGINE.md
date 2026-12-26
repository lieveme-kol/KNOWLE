# Sprint 04 — Course engine

## Goal
Build a complete offline-first course engine from one or more imported books. A course has a stable identity and immutable, versioned outlines and lessons. The learner can inspect and edit the proposed outline before generation.

## Delivered
- Normalized Room tables for course sources, topics and lessons.
- Room migration 1→2, preserving existing courses and backfilling their source-book relation.
- Transactional course creation and transactional version creation/activation.
- Multi-book course source mapping.
- Offline outline proposal based on leaf chapters. Parent sections are excluded when their child sections cover the same source material, avoiding duplicated lessons.
- Outline editor: rename course and topics, include/exclude topics, reorder topics, and merge adjacent topics from the same source book.
- Lessons are generated only after the user confirms the outline.
- Text is split into lessons of at most 12,000 characters, preferring paragraph and sentence boundaries.
- Each lesson stores its source book, optional source chapter, and exact start/end character offsets.
- Source offsets use Kotlin/JVM string indices (UTF-16 code units) and are validated against decoded text length, not UTF-8 file byte length. This keeps `substring()` and persisted lesson ranges in the same coordinate system.
- Regeneration creates a new immutable version and switches the active version atomically. Earlier versions and lessons remain available.
- Version history is visible, and a previous version can be restored without deleting newer versions.
- All course generation is local and does not require network or AI access.

## Reliability and safety
- Reject empty course titles, empty outlines, blank topic names, duplicate source topics, missing books/files, empty text, oversized source files, invalid ranges, overlapping ranges and chapter IDs that do not belong to their selected source book.
- Escape every JSON control character in saved version metadata, including quotes, backslashes, tabs, line breaks and non-printing control codes.
- Reject a version that attempts to add books outside the course's original source set.
- Keep source files immutable.
- Persist course, version, source relations, topics and lessons in Room transactions.
- Use stable ordering for topics and lessons.
- Room migration test verifies legacy course preservation and source backfill.
- Integration tests cover one/multiple book outline creation, exact source offsets including supplementary Unicode characters, version regeneration, old-version preservation, restore, empty outlines, overlapping ranges, foreign chapter IDs, empty source files and JSON control-character escaping.
- Chunker tests cover continuity, no overlap, size limits and paragraph boundaries.

## User flow
1. Import one or more supported books.
2. Open Courses and select source books.
3. KNOWLE proposes an outline from the source chapters.
4. Rename, exclude, reorder or merge topics.
5. Confirm the outline; KNOWLE generates lessons locally.
6. Open the course and study its lessons.
7. Edit the structure later to create a new version. The previous version remains available.
8. Restore any earlier version from version history.

## Release acceptance checklist

### Automated checks
- [ ] Android debug APK assembles with the stable signing key configured in CI.
- [ ] Room database, FB2 import, reader and course unit tests pass.
- [ ] Room exports schema version 2 and CI verifies the exact 2.json file.
- [ ] Migration 1→2 preserves the legacy course, linked book, source file, chapters and version records; PRAGMA foreign_key_check reports no violations.
- [ ] Course tests cover one/multiple source books, nested FB2 section coverage, text outside section tags, Unicode offsets, 12,000-character lesson limits, gap-free chunking, overlapping ranges, foreign chapter IDs, empty/missing files, JSON escaping, immutable old versions, restore, monotonic version numbering and rejection of unregistered books.

### Physical-device checks (Samsung Galaxy A15)
- [ ] Install the signed APK over the previous installed build without uninstalling; confirm the existing library and courses remain.
- [ ] Fresh-install the APK; confirm the app opens and the course screen has a useful empty state.
- [ ] Create a course from one book and from multiple books.
- [ ] Rename the course and topics; exclude a topic; reorder topics; merge adjacent topics from the same book.
- [ ] Confirm that no lessons are written before the outline is confirmed.
- [ ] Confirm generated lessons stay within 12,000 characters and preserve the exact source text and offsets.
- [ ] Close and reopen the app; confirm course, lessons and source links persist.
- [ ] Regenerate the course; confirm the previous version remains readable.
- [ ] Restore an older version; confirm the active title, lessons and active-version marker all switch together.
- [ ] Attempt to restore a version belonging to another course; confirm the operation is rejected without changing either course.
- [ ] Repeat course creation, regeneration and restore in airplane mode.

Record device model, Android version, installed app version, test date and any failed step before marking the device gate complete.

## Explicitly out of scope
- Knowledge checks, quizzes and exams (Sprint 05).
- Lee conversational tutor and AI-assisted lesson enrichment (Sprint 06).
- Spaced repetition and adaptive scheduling (Sprint 07).
- OCR, EPUB, DOCX and TXT import support.

## Acceptance and remaining device verification
- Automated acceptance is covered by CI build, database/import/reader/course unit tests and Room schema export.
- The migration test uses a version-1 SQLite fixture and verifies existing course data is retained.
- Final physical-device acceptance still requires installing the new signed APK on Samsung Galaxy A15 and checking outline editing, creation, regeneration, history and restore.
