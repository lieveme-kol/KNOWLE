# Sprint 05 — Knowledge checks and exams

## Goal
Turn saved course lessons into an offline-first assessment workflow with lesson checks, course exams, explain-in-your-own-words prompts, adaptive difficulty, persistent results and targeted retries.

## Delivered in this implementation
- New Tests destination in bottom navigation.
- Course picker and active-version lesson loading.
- Lesson-level checks and course-wide exams across the active version.
- Questions generated locally from the actual lesson text. Choice questions use source-grounded statements; explanation questions ask the learner to express the central idea in their own words.
- Adaptive difficulty based on the average of previous course attempts: below 60% = level 1, 60–84% = level 2, 85% and above = level 3. The level increases the number of key statements selected per lesson and the maximum question count.
- Lesson check limits: 4/5/6 questions by difficulty. Course exam limits: 8/10/12 questions by difficulty. Available questions depend on source material quality and quantity.
- Immediate feedback for every answer, including expected answer and a concise explanation.
- Free-text evaluation runs offline using normalized keyword coverage against key terms extracted from the source statement. It is a transparent heuristic, not a cloud LLM or human-grade semantic evaluator.
- Score percentage and mastery percentage are shown separately. Score is average awarded points; mastery is the percentage of answers earning at least 70 points.
- Unlimited retakes. Every completed attempt is saved separately.
- Attempt history stores kind, difficulty, score, mastery, question count, date and duration. Per-question records retain the prompt, options, expected answer, feedback, response and points.
- Local evaluation and result storage do not require network access.

## Persistence and migration
- Room schema version 3.
- Migration 2→3 adds assessment_attempts and assessment_answers with course/attempt foreign keys and query indexes.
- Existing library, courses, versions, topics and lessons remain unchanged.
- Attempt and answer records are saved in one Room transaction; a partial attempt cannot be committed.
- Deleting a course cascades its assessment history. Lesson references in the history are informational and do not block course-version regeneration.

## Reliability rules
- Do not start a test when no usable lesson text exists.
- Do not count blank answers as correct.
- Do not allow completion while the current answer is blank.
- Clamp difficulty to supported levels 1–3.
- Keep question and answer ordering stable within a generated attempt.
- Escape JSON string content before storing options and keywords.
- Do not overwrite previous attempts on retake.
- Keep exam scope to the currently active course version.
- Keep source lesson text unchanged; assessment generation is read-only.

## Automated tests
- Difficulty boundaries and question-count scaling.
- Generation of both choice and explain questions from lesson text.
- Correct and incorrect multiple-choice grading.
- Full, partial and empty free-text grading.
- Exam aggregation across multiple lessons and question caps.
- Empty/insufficient lesson handling.
- Score and mastery calculations.
- Attempt and answer entity mapping.
- JSON escaping of quotes, slashes and control characters.
- Room migration 2→3 preserving existing courses and creating both assessment tables.
- Transactional persistence of attempts and per-question answers.

## Physical device acceptance — Samsung Galaxy A15
- Install the new signed APK over the previous version without uninstalling.
- Confirm existing library, courses and course versions remain.
- Open Tests from bottom navigation and select an existing course.
- Complete a lesson test using both a choice question and a written explanation.
- Confirm blank answer cannot be submitted.
- Confirm immediate feedback and result percentages are shown.
- Complete an exam and verify questions refer to multiple lessons.
- Close and reopen the app; verify attempt history remains.
- Complete another attempt; verify it is added instead of replacing the previous result.
- Repeat in airplane mode.
- Verify low scores select the basic level and stronger scores raise difficulty.
- Check very short lessons show a useful insufficient-content message rather than crashing.

## Known limits and future work
- Offline free-text scoring is keyword coverage, not semantic AI. A future AI tutor phase may add an optional cloud evaluator with source citations and a user-controlled privacy policy.
- Question quality depends on lesson text containing complete, meaningful sentences. Scanned pages without OCR or fragments may not produce enough questions.
- The current generator uses source-grounded sentence selection rather than open-ended question generation. It does not invent unsupported facts.
- Voice answers, advanced distractor generation, per-concept knowledge graph scoring and a spaced-repetition scheduler are out of scope for this sprint.
