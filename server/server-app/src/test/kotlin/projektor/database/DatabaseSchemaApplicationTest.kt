package projektor.database

import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import org.awaitility.kotlin.await
import org.awaitility.kotlin.until
import org.jooq.exception.DataAccessException
import org.junit.jupiter.api.Test
import projektor.ApplicationTestCase
import projektor.ApplicationTestCaseConfig
import projektor.incomingresults.randomPublicId
import projektor.server.api.results.SaveResultsResponse
import projektor.server.example.coverage.JacocoXmlLoader
import strikt.api.expectThat
import strikt.assertions.contains
import strikt.assertions.isEqualTo
import strikt.assertions.isGreaterThan
import strikt.assertions.isNotNull
import java.io.File
import kotlin.test.assertNotNull

class DatabaseSchemaApplicationTest : ApplicationTestCase() {
    @Test
    fun `should support saving results to a different schema`() =
        projektorTestApplication(
            ApplicationTestCaseConfig(
                databaseSchema = "projektor",
            ),
        ) {
            val requestBody = resultsXmlLoader.passing()

            dslContext.execute("CREATE SCHEMA IF NOT EXISTS projektor;")

            val postResponse =
                client.post("/results") {
                    headers {
                        append(HttpHeaders.ContentType, "text/plain")
                    }
                    setBody(requestBody)
                }
            expectThat(postResponse.status).isEqualTo(HttpStatusCode.OK)
            waitForTestRunSaveToComplete(postResponse)

            val resultsResponse = objectMapper.readValue(postResponse.bodyAsText(), SaveResultsResponse::class.java)

            val publicId = resultsResponse.id
            assertNotNull(publicId)

            await until {
                val results = dslContext.resultQuery("select id from projektor.test_run where public_id = {0}", publicId).fetch()
                results.isNotEmpty
            }

            try {
                await until {
                    val results =
                        dslContext.resultQuery("select id from public.test_run where public_id = {0}", publicId)
                            .fetch()
                    results.isEmpty()
                }
            } catch (e: DataAccessException) {
                expectThat(e.message).isNotNull().contains("""relation "public.test_run" does not exist""")
            }
        }

    @Test
    fun `should support saving coverage and attachments to a different schema`() =
        projektorTestApplication(
            ApplicationTestCaseConfig(
                databaseSchema = "projektor",
                attachmentsEnabled = true,
            ),
        ) {
            dslContext.execute("CREATE SCHEMA IF NOT EXISTS projektor;")

            val publicId = randomPublicId()
            // The test case's DAOs use the application's DSLContext, so this saves the test run to the projektor schema
            testRunDBGenerator.createSimpleTestRun(publicId)

            val coverageResponse =
                client.post("/run/$publicId/coverage") {
                    setBody(JacocoXmlLoader().serverApp().toByteArray())
                }
            expectThat(coverageResponse.status).isEqualTo(HttpStatusCode.OK)

            val attachmentBytes = File("src/test/resources/test-attachment.txt").readBytes()
            val attachmentResponse =
                client.post("/run/$publicId/attachments/test-attachment.txt") {
                    headers {
                        append("content-length", attachmentBytes.size.toString())
                    }
                    setBody(attachmentBytes)
                }
            expectThat(attachmentResponse.status).isEqualTo(HttpStatusCode.OK)

            // Saving coverage files allocates their stats IDs from the schema's own sequence, so check the files and
            // their stats both made it to the projektor schema
            val coverageRunId =
                dslContext.resultQuery("select id from projektor.code_coverage_run where test_run_public_id = {0}", publicId.id)
                    .fetchSingle(0, Long::class.java)
            val coverageFileCount =
                dslContext.resultQuery(
                    """
                    select count(*) from projektor.code_coverage_file f
                    inner join projektor.code_coverage_stats s on s.id = f.stats_id
                    where f.code_coverage_run_id = {0}
                    """.trimIndent(),
                    coverageRunId,
                ).fetchSingle(0, Int::class.java)
            expectThat(coverageFileCount).isNotNull().isGreaterThan(0)

            // IDs from the public schema's sequence instead (which the shared test database has used far more) would be
            // past the projektor schema sequence's last value
            val maxStatsId =
                dslContext.resultQuery("select max(id) from projektor.code_coverage_stats where code_coverage_run_id = {0}", coverageRunId)
                    .fetchSingle(0, Long::class.java)
            val projektorSequenceLastValue =
                dslContext.resultQuery("select last_value from projektor.code_coverage_stats_id_seq").fetchSingle(0, Long::class.java)
            expectThat(maxStatsId).isEqualTo(projektorSequenceLastValue)

            await until {
                dslContext.resultQuery("select 1 from projektor.test_run_attachment where test_run_public_id = {0}", publicId.id)
                    .fetch().isNotEmpty
            }

            val getCoverageResponse = client.get("/run/$publicId/coverage/overall")
            expectThat(getCoverageResponse.status).isEqualTo(HttpStatusCode.OK)

            val getAttachmentResponse = client.get("/run/$publicId/attachments/test-attachment.txt")
            expectThat(getAttachmentResponse.status).isEqualTo(HttpStatusCode.OK)
            expectThat(getAttachmentResponse.bodyAsText()).isEqualTo("Here is a test attachment file")
        }
}
