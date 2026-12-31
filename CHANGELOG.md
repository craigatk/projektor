# Changelog

## Projektor server

Full list of releases and the packaged server .jar file for each release at: https://github.com/craigatk/projektor/releases

* v7.0.1
  * Fixing line coverage being wrongly merged between files that don't have a file path when coverage from multiple reports is combined into one test run
  * Fixing some coverage percentages being off by 0.01 because they were rounded twice
* v7.0.0
  * BREAKING CHANGE: Projektor server is now built with Java 25 and requires Java 25+ to run (the Docker image now uses a Java 25 runtime)
  * Fixing timestamps being shifted by the server's time zone offset when the server isn't running in UTC - timestamps are now always read and written as UTC
  * Speeding up database persistence by batching inserts of test results, coverage, and code quality reports, and adding missing indexes that made cleanup deletes slow
  * Limiting concurrent test case reads in object store persistence so one large history query can't use up all the server's IO threads
  * Updating the OpenTelemetry Java agent to 2.33.1
* v6.7.1
  * Fixing server startup crashes from conflicting BouncyCastle versions and when `MAX_PAYLOAD_SIZE` is set
  * Fixing uploads not being processed after an earlier upload failed, and scheduled jobs stopping after a failure
  * Hardening object store persistence with request retries, index repair, more thorough cleanup, and startup checks of the store
  * Adding `PROCESSING_SHUTDOWN_TIMEOUT_SECONDS` to set how long the server waits on shutdown for accepted uploads to finish (default 25)
  * Rejecting non-alphanumeric public IDs and attachment names containing a slash
* v6.7.0
  * Adding metrics, tracing, and slow-call logging to the persistence layer
* v6.6.0
  * Adding alpha support for storing test results in an S3-compatible object store instead of Postgres, selected with `PERSISTENCE_TYPE=object-store`
  * Fixing races when concurrent uploads append test results or coverage to the same test run or results group
* v6.5.0
  * Adding support for test case failure analysis with Anthropic Claude, with an `AI_PROVIDER` setting to choose between OpenAI and Anthropic
* v6.4.0
  * Adding failure clustering by normalized root cause
  * Adding slow test regression detection
  * Adding Slack notifications for mainline failures, coverage drops, and new flaky tests
  * Adding MCP tools for flaky tests, test history, and coverage
* v6.3.0
  * Adding test case history tab
* v6.2.0
  * Keeping repo current coverage even when reports cleaned up
* v6.1.0
  * Adding initial support for Go native coverage format
* v6.0.0
  * BREAKING CHANGE: Projektor server is now built with Java 21 and requires Java 21+ to run
* v5.2.0
  * Adding support for test case failure analysis with ChatGPT
* v5.1.1
  * Fix sorting by duration on all-tests page
* v5.1.0
  * Upgrading server to ktor 3 - along with additional dependency updates
* v5.0.0
  * BREAKING CHANGE: Projektor server is now built with Java 17 and requires Java 17+ to run
* v4.39.0
  * Adding API endpoint for fetching recent test runs for a repo
* v4.38.1
  * Handling Jest code coverage reports in root directory with no packages
* v4.38.0
  * Adding API endpoint for repo flaky tests
* v4.37.0
  * Adding test run badge to main tests dashboard page
* v4.36.1
  * Adding link to tests readme to repo page
* v4.36.0
  * Adding readme page for current test status in repo
* v4.35.0
  * Use mainline when no branch specified when getting repo current coverage
* v4.34.0
  * Adding /api endpoints for getting org and repo current coverage percentage
* v4.33.2
  * Adding test file name to failed tests view on dashboard
* v4.33.1
  * Updating version of follow-redirects to 1.15.4
* v4.33.0
  * Making server max payload size configurable and fixing UI styling regression
* v4.32.0
  * Allowing larger payload sizes and updating dependencies
* v4.31.0
  * Another round of dependency updates
* v4.30.0
  * Upgrading to Kotlin 1.8.22 and other dependency updates
* v4.29.0
  * Dependency upgrades, including OpenTelemetry 1.21.0
* v4.28.0
  * Dependency upgrades, including ktor v2
* v4.27.0
  * Upgrading dependencies across the board
* v4.26.1
  * Improving failure message on home page in certain cases
* v4.26.0
  * Upgrading to React 18
* v4.25.3
  * Improving graph with low code coverage
* v4.25.2
  * Fixing organization coverage page when one repo has no coverage data
* v4.25.1
  * Upgrading async dependency
* v4.25.0
  * Dependency updates in server and UI
* v4.24.0
  * Dependency updates across the board
* v4.23.2
  * Server dependency upgrades, including jOOQ 3.16
* v4.23.1
  * Server dependency updates, including Parcel 2.1.1 and maintained material table fork
* v4.23.0
  * Dependency upgrades, including React 17
* v4.22.4
  * Hide coverage section on UI if no coverage data
* v4.22.3
  * Dependency updates, including logback 1.2.9
* v4.22.2
  * Supporting Cobertura code coverage files without DocType header
* v4.22.1
  * Dependency version upgrades, including logback 1.2.8
* v4.22.0
  * Making failed test case name text selection easier
