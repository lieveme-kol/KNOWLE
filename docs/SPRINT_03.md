# Sprint 03 — Library and book import

## Goal
Deliver a reliable on-device library that imports supported book formats without a cloud service.

## Implemented
- Added and connected the `:feature:import` Android module.
- Added FB2 parsing: title, author, language, annotation, body text and section headings.
- Added FB2.ZIP support by locating the FB2 entry in the archive.
- Added PDF text extraction with document title/author metadata, page-based sections and readable errors for encrypted, oversized, invalid and textless (likely scanned) PDFs.
- Added Android SAF document selection and format routing for PDF, FB2 and ZIP.
- Stores the original source file and extracted UTF-8 text in app-private storage.
- Detects duplicate originals using SHA-256.
- Writes the book, file records, chapters and completed import job in one Room transaction.
- Cleans up partially written files if an import fails.
- Added source/archive limits: FB2 and ZIP source files up to 80 MiB; extracted FB2 entry up to 80 MiB. PDF is limited to 80 MiB, 2,000 pages and 20 million extracted characters.
- Added parser tests for metadata, chapter extraction, FB2 in ZIP, ZIP without an FB2 entry and malformed XML.
- CI builds the debug APK, runs database and import tests, verifies Room schema export and publishes artifacts.

## Device acceptance (Samsung Galaxy A15)
Confirmed by the user on build 84:
- [x] Real PDF import.
- [x] Real FB2 import.
- [x] Real FB2.ZIP import.
- [x] Duplicate import detection.
- [x] Library persistence after app restart.
- [x] App/library operation on device.

## Automated acceptance
- [x] Debug APK build succeeds on CI (run 84).
- [x] Database unit tests pass on CI (run 84).
- [x] Import parser tests pass on CI (run 84).
- [x] Room schema export is present on CI (run 84).
- [x] Additional invalid archive and malformed XML tests added; pending CI run after hardening changes.

## Known limitations / explicit follow-ups
- Scanned/image-only PDFs are not OCR'd; the importer reports that no text was found. OCR is a later feature.
- EPUB, TXT and DOCX are not supported.
- Chapter hierarchy is currently flattened to an ordered list.
- Import runs while the library screen is open; resumable background import and persisted progress are future work.
- Reading the original PDF/FB2 inside the app is a separate reader feature, not part of this import sprint.
- ZIP/FB2 byte limits bound input and expansion, but do not replace broader parser fuzzing and device-level performance testing on unusually complex documents.

## Sprint exit
Implementation and the user's device checks for the supported formats are complete. Final exit depends on the CI run for the latest hardening commits.
