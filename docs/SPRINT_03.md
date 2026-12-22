# Sprint 03 — Library and FB2 import

## Goal
Make the on-device library usable and import the first supported book formats without a cloud service.

## Implemented
- Added the `:feature:import` Android library module and connected it to the app.
- Added FB2 XML parsing for title, author, language, annotation, body text and section headings.
- Added FB2.ZIP parsing by locating an FB2 entry inside the archive.
- Added SAF document selection through Android's document picker.
- Added import service that stores the original source file and extracted UTF-8 text in app-private storage.
- Added SHA-256 duplicate detection before creating a second library entry.
- Added a Room transaction that writes the book, both file records, chapters and completed import job atomically.
- Replaced the library placeholder with a list of imported books, metadata, import action and status/error feedback.
- Added Robolectric parser tests for metadata, text, chapter extraction and FB2 inside ZIP.
- Added the import parser test task to Android CI.

## Current limitations
- PDF, EPUB, TXT and DOCX are not supported in this sprint.
- Extracted text is retained locally for later course generation; course generation is not part of this sprint.
- Chapter hierarchy is currently flattened to an ordered list.
- Import currently runs while the library screen is open; resumable background import and progress persistence for interrupted imports remain follow-up work.
- Archive expansion and source file size limits need additional hardening before accepting untrusted large files.

## Acceptance checks
- [ ] Android CI builds the APK.
- [ ] Database tests pass.
- [ ] FB2 parser tests pass.
- [ ] Import a real FB2 file on a physical Android device.
- [ ] Import a real FB2.ZIP file on a physical Android device.
- [ ] Reopen the app and confirm imported books remain in the library.
- [ ] Import the same file twice and confirm duplicate detection.
- [ ] Confirm unsupported file formats are rejected with a readable message.
