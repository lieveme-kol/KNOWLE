# Sprint 04 — Course engine foundation

## Goal
Turn imported books into structured, editable courses and lessons while preserving traceability to the original source. This sprint establishes the learning structure; quizzes, exams and the Lee tutor are later work.

## Implemented foundation (in progress)
- Added normalized course source, topic and lesson tables.
- Added Room migration 1→2. Existing single-book courses are backfilled into the new course-source relation.
- Added transactional persistence for a course, its first version, source books, topics and lessons.
- Added an offline course generator that maps imported chapters to topics and creates bounded lesson chunks (12,000 characters maximum).
- Lesson records retain source book, chapter and exact text offsets; source ranges are not silently trimmed.
- Added a Courses tab where users can select multiple books, create a course and inspect its generated lessons.
- Added unit tests for chunk continuity, maximum size, paragraph boundaries and invalid chunk sizes.

## Existing foundation
- Imported books are stored in `books`, with original files in `book_files`.
- Extracted chapters are stored in `book_chapters` with source text offsets and optional parent IDs.
- The database already contains `courses` and `course_versions`. A course can be linked to one book today, and its version stores a `structureJson` snapshot.
- Database schema is exported by CI. Any schema change must include a Room migration and migration tests; do not delete or recreate user databases.

## Product flow
1. User chooses one or more imported books and creates a course.
2. KNOWLE proposes a course title and a draft structure based on the source chapters.
3. User can rename, reorder, combine or exclude proposed topics before generation is accepted.
4. KNOWLE creates lessons from selected source ranges, with each lesson retaining source-book and chapter references.
5. The course is saved locally and remains usable without a network connection.
6. Re-running generation creates a new course version; it must not silently overwrite the version the user is currently studying.

## Proposed data model
- Keep `CourseEntity` as the stable course identity.
- Extend source mapping through a dedicated course-source join entity so a course can reference multiple books without relying on the current single `bookId` field.
- Store versioned topic/lesson structure in normalized Room entities rather than treating JSON as the only queryable representation. Keep a serialized snapshot only if needed for export/debugging.
- Every lesson must retain source provenance: book ID, chapter ID where available, and start/end offsets into the extracted text.
- Add generation status, timestamps and actionable error state so interrupted preparation can resume safely.

## Architecture
- UI: course list, course creation, source selection, outline editor, course detail and lesson list.
- Domain: create course, propose outline, edit outline, generate lessons, activate course version.
- Data: repositories over Room; source text access through the existing private file storage.
- Generation: deterministic local baseline first (chapter-to-topic mapping and safe text chunking). AI-assisted enrichment is an optional adapter, not a hard dependency for creating or opening a course.
- Background: use WorkManager only when lesson generation becomes long-running; persist stage and progress so work can resume.

## Remaining work in this sprint
- Validate Room 1→2 migration against a real version-1 database and preserve existing books, files and reader data.
- Add end-to-end course creation tests for one and multiple books, source offsets and transactional rollback.
- Add outline editing, topic reordering and course version regeneration without overwriting the active version.
- Verify the new course flow on a physical Samsung Galaxy A15.

## Acceptance criteria
- A course can be created from one book and from multiple books.
- User can inspect and edit the outline before lesson generation.
- Generated lessons have stable ordering and source references.
- Course and lesson data survive app restart and APK update.
- Re-generation creates a new version and preserves the previous version.
- Large source books are processed in bounded chunks; never send an entire book as one AI request.
- Unit tests cover outline mapping, ordering, source offsets, multi-book sources and version activation.
- Room migration tests prove existing library and reader data survive schema upgrades.

## Explicitly out of scope
- Knowledge checks, quizzes and exams (Sprint 05).
- Lee conversational tutor and cloud AI integration (Sprint 06).
- Spaced repetition and adaptive scheduling (Sprint 07).
- OCR, EPUB, DOCX and TXT import support.
