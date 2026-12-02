-- Postgres doesn't index foreign key columns automatically. Without these, every deleted test run or coverage
-- stats row is checked against its referencing table with a sequential scan, which makes cleanup slow as data grows.

-- Cascaded from test_run on delete, and fetched by test run when appending results
CREATE INDEX IF NOT EXISTS idx_test_suite_group_test_run_id ON test_suite_group(test_run_id);

-- Cascaded from test_run on delete, and joined on when fetching a test run's reports
CREATE INDEX IF NOT EXISTS idx_code_quality_report_test_run_id ON code_quality_report(test_run_id);

-- Checked for each code_coverage_stats row deleted when coverage is deleted
CREATE INDEX IF NOT EXISTS idx_code_coverage_group_stats_id ON code_coverage_group(stats_id);
CREATE INDEX IF NOT EXISTS idx_code_coverage_file_stats_id ON code_coverage_file(stats_id);

-- Filtered on by cleanup and sorted on by the most recent test run queries
CREATE INDEX IF NOT EXISTS idx_test_run_created_timestamp ON test_run(created_timestamp);
