# KNOWLE database schema and migration policy

## Current baseline

- Database: `KnowleDatabase`
- Current Room version: `3`
- Export: enabled with KSP `room.schemaLocation` set to `core/database/schemas`.
- Destructive migrations are not permitted for user learning data.

Version 1 is the original installed baseline. Version 2 adds normalized course sources, topics and lessons through `MIGRATION_1_2`. Version 3 adds persistent assessment attempts and per-question answers through `MIGRATION_2_3`, preserving all existing learning data. The exported JSON schemas for every supported database version must be committed under `core/database/schemas`; CI artifacts are a backup for review, not a substitute for version-controlled schemas.

## Rules for every schema change

1. Never edit an already released schema JSON by hand.
2. Increase the Room database version whenever the schema changes.
3. Add an explicit `Migration(oldVersion, newVersion)` for every supported upgrade path.
4. Preserve user data. Do not use `fallbackToDestructiveMigration` in production.
5. Export the new schema JSON in the same commit as the entity/database changes.
6. Add migration tests using Room's `MigrationTestHelper`, covering both the target schema and preservation of representative records.
7. Test a fresh install and an upgrade from every supported prior database version.
8. Keep foreign-key behavior and indexes in the exported schema under review.

## Release policy

- Before the first public release, the version 1 schema is the baseline.
- After release, all schema changes require a version bump, migration implementation, exported schema, and migration test in one pull request.
- If an upgrade path cannot safely preserve user data, block the release rather than silently deleting the database.

## Current limitations

The current database contains library, import-job, versioned course, topic and lesson tables plus assessment attempts and per-question answers. Review scheduling, knowledge graph, AI history, planning, backups and extended settings remain later increments. Add them only with deliberate schema versioning, explicit migrations and preservation tests.
