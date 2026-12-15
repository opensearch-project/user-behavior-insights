# CHANGELOG

Inspired from [Keep a Changelog](https://keepachangelog.com/en/1.0.0/)

## [Unreleased]

Updated pyarrow to 26.0.0

### Breaking Changes

### Features

### Enhancements

### Bug Fixes
- Send the query id as `ubi.query_id` instead of `ubi.user_id` in the OTel trace. ([#229](https://github.com/opensearch-project/user-behavior-insights/pull/229))
- Replace non-thread-safe `SimpleDateFormat` with `DateTimeFormatter` in `QueryRequest` timestamp generation. ([#180](https://github.com/opensearch-project/user-behavior-insights/pull/179))

### Infrastructure
- Add a PR check that runs the YAML REST tests against a cluster with the Security plugin installed (`./gradlew yamlRestTest -Dsecurity.enabled=true`), and remove the broken `-Dsecurity.enabled` wiring on `integTest`.
- Add SPDX license header checker and missing headers ([#207](https://github.com/opensearch-project/user-behavior-insights/pull/207))
- Rename CI workflow job IDs to valid identifiers (no spaces) so the workflow validates, while preserving display names that match branch-protection rules. ([#179](https://github.com/opensearch-project/user-behavior-insights/pull/179))

### Documentation

### Maintenance
- Update Jackson to 3.2.4. ([#215](https://github.com/opensearch-project/user-behavior-insights/pull/215))
- Bump OpenSearch to 3.8.0-SNAPSHOT. Also updates Jackson to 3.2.0. ([#191](https://github.com/opensearch-project/user-behavior-insights/pull/191))
- Bump OpenSearch to 3.7.0-SNAPSHOT. ([#179](https://github.com/opensearch-project/user-behavior-insights/pull/179))
- Update Jackson to 3.1.2. ([#174](https://github.com/opensearch-project/user-behavior-insights/pull/174))
- Upgrade Gradle wrapper from 9.2.0 to 9.4.1. ([#180](https://github.com/opensearch-project/user-behavior-insights/pull/180))
- Removed opensearch-scheduler dependency. ([#187](https://github.com/opensearch-project/user-behavior-insights/pull/187))

### Refactoring
- Replace Mockito-based `XContent` stubbing in `UbIParametersTests` with a real JSON serialize/parse roundtrip. ([#179](https://github.com/opensearch-project/user-behavior-insights/pull/180))
