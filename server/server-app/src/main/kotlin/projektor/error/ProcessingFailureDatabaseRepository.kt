package projektor.error

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jooq.DSLContext
import projektor.database.generated.Tables.RESULTS_PROCESSING_FAILURE
import projektor.database.generated.tables.daos.ResultsProcessingFailureDao
import projektor.persistence.objectstore.toStoredPrecision
import projektor.server.api.PublicId
import projektor.server.api.error.FailureBodyType
import projektor.server.api.error.ResultsProcessingFailure
import projektor.util.nowUtc
import projektor.util.toInstantUtc
import java.time.Instant
import projektor.database.generated.tables.pojos.ResultsProcessingFailure as ResultsProcessingFailureDB

class ProcessingFailureDatabaseRepository(private val dslContext: DSLContext) : ProcessingFailureRepository {
    private val resultsProcessingFailureDao = ResultsProcessingFailureDao(dslContext.configuration())

    override suspend fun recordProcessingFailure(
        publicId: PublicId,
        body: String,
        bodyType: FailureBodyType,
        failureMessage: String?,
    ): ResultsProcessingFailure =
        withContext(Dispatchers.IO) {
            val resultsProcessingFailureDB = ResultsProcessingFailureDB()
            resultsProcessingFailureDB.publicId = publicId.id
            resultsProcessingFailureDB.body = body
            resultsProcessingFailureDB.bodyType = bodyType.name
            resultsProcessingFailureDB.failureMessage = failureMessage
            resultsProcessingFailureDB.createdTimestamp = nowUtc().toStoredPrecision()
            resultsProcessingFailureDao.insert(resultsProcessingFailureDB)

            ResultsProcessingFailure(
                id = publicId.id,
                body = body,
                bodyType = bodyType,
                failureMessage = failureMessage,
                createdTimestamp = resultsProcessingFailureDB.createdTimestamp.toInstantUtc(),
            )
        }

    override suspend fun fetchRecentProcessingFailures(failureCount: Int): List<ResultsProcessingFailure> =
        withContext(Dispatchers.IO) {
            dslContext
                .select(
                    RESULTS_PROCESSING_FAILURE.PUBLIC_ID,
                    RESULTS_PROCESSING_FAILURE.BODY,
                    RESULTS_PROCESSING_FAILURE.BODY_TYPE,
                    RESULTS_PROCESSING_FAILURE.FAILURE_MESSAGE,
                    RESULTS_PROCESSING_FAILURE.CREATED_TIMESTAMP,
                )
                .from(RESULTS_PROCESSING_FAILURE)
                .orderBy(RESULTS_PROCESSING_FAILURE.CREATED_TIMESTAMP.desc().nullsLast())
                .limit(failureCount)
                .fetch { record ->
                    // Failures recorded before the body type and created timestamp columns were added have neither,
                    // and only test results failures were recorded then
                    ResultsProcessingFailure(
                        id = record.get(RESULTS_PROCESSING_FAILURE.PUBLIC_ID),
                        body = record.get(RESULTS_PROCESSING_FAILURE.BODY),
                        bodyType =
                            record.get(
                                RESULTS_PROCESSING_FAILURE.BODY_TYPE,
                            )?.let { FailureBodyType.valueOf(it) } ?: FailureBodyType.TEST_RESULTS,
                        failureMessage = record.get(RESULTS_PROCESSING_FAILURE.FAILURE_MESSAGE),
                        createdTimestamp = record.get(RESULTS_PROCESSING_FAILURE.CREATED_TIMESTAMP)?.toInstantUtc() ?: Instant.EPOCH,
                    )
                }
        }
}
