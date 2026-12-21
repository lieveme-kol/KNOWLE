# Sprint 02 — Persistence foundation

## Scope
- Room database module
- Book, file, chapter and import-job entities
- Course and course-version entities
- Library and course DAOs
- DataStore preferences
- Database provider
- Initial schema export configuration

## Data rules
- Original book files are stored outside SQLite.
- Database records store file paths, sizes and checksums.
- IDs are stable strings.
- Import state is persisted so a later import pipeline can resume.
- Course versions are retained independently.
- Destructive migrations are not enabled.

## Next implementation tasks
- Add foreign keys and indexes.
- Add repository interfaces and implementations.
- Add database migration tests.
- Add file storage service and checksum verification.
- Persist theme selection in the UI.
- Add approved KNOWLE adaptive launcher icon.

## Acceptance
- App builds with Room and DataStore.
- Database opens and can read/write test records.
- Settings survive process restart.
- Schema is exported and versioned.
- No original book file is stored as a database blob.
