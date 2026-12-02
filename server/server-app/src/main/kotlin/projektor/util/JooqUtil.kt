package projektor.util

import org.jooq.DSLContext
import org.jooq.impl.DSL
import org.jooq.impl.SQLDataType
import projektor.database.generated.Tables.TEST_RUN
import projektor.server.api.PublicId
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset

// Timestamp columns are stored without a time zone, as UTC wall-clock time (see ApiToDBMapper). Read them back
// as UTC too, never in the JVM's default zone, or they shift by the server's offset when it isn't running in UTC.
fun LocalDateTime.toInstantUtc(): Instant = toInstant(ZoneOffset.UTC)

// The current time as UTC wall-clock time, for writing to a timestamp (without time zone) column
fun nowUtc(): LocalDateTime = LocalDateTime.now(ZoneOffset.UTC)

/**
 * Takes a Postgres advisory lock on the key until the current transaction ends, serializing transactions that
 * change the same data (e.g. appends to the same test run) without needing a row to lock.
 */
fun DSLContext.lockUntilTransactionEnds(key: String) {
    fetch("select pg_advisory_xact_lock(hashtext(?))", key)
}

/**
 * Allocates [count] IDs from a bigserial column's sequence in one round trip, so rows that other rows reference
 * (e.g. test suites referenced by their test cases) can be batch inserted with their IDs already known.
 * The sequence name is unqualified, so it resolves through the connection's schema like the tables do.
 */
fun DSLContext.nextIds(
    sequenceName: String,
    count: Int,
): List<Long> =
    if (count == 0) {
        listOf()
    } else {
        nextvals(DSL.sequence(DSL.name(sequenceName), SQLDataType.BIGINT), count)
    }

// Resolves the internal test run row ID so it doesn't need to leak out through the repository interfaces.
// Throws NoDataFoundException if no test run exists with this public ID.
fun fetchTestRunId(
    dslContext: DSLContext,
    publicId: PublicId,
): Long =
    dslContext
        .select(TEST_RUN.ID)
        .from(TEST_RUN)
        .where(TEST_RUN.PUBLIC_ID.eq(publicId.id))
        .fetchSingle(TEST_RUN.ID)!!
