package com.smartystreets.smoke;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.smartystreets.api.ClientBuilder;
import com.smartystreets.api.exceptions.BadCredentialsException;
import com.smartystreets.api.us_street.Batch;
import com.smartystreets.api.us_street.Candidate;
import com.smartystreets.api.us_street.Client;
import com.smartystreets.api.us_street.Lookup;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * Sends lookups through the real SDK client: the full sender chain, the real
 * OkHttp transport and the real serializer, against a loopback stub server.
 */
@RunWith(AndroidJUnit4.class)
public class ClientSmokeTest {

    private static final String BATCH_RESPONSE = "["
            + "{\"input_index\":0,\"candidate_index\":0,\"delivery_line_1\":\"1600 Amphitheatre Pkwy\","
            + "\"last_line\":\"Mountain View CA 94043-1351\","
            + "\"components\":{\"city_name\":\"Mountain View\",\"state_abbreviation\":\"CA\",\"zipcode\":\"94043\"},"
            + "\"metadata\":{\"latitude\":37.42357,\"longitude\":-122.08661},"
            + "\"analysis\":{\"dpv_match_code\":\"Y\"}},"
            + "{\"input_index\":1,\"candidate_index\":0,\"delivery_line_1\":\"3214 N University Ave\","
            + "\"last_line\":\"Provo UT 84604-4405\","
            + "\"components\":{\"city_name\":\"Provo\",\"state_abbreviation\":\"UT\",\"zipcode\":\"84604\"},"
            + "\"metadata\":{\"latitude\":40.27658,\"longitude\":-111.65759},"
            + "\"analysis\":{\"dpv_match_code\":\"Y\"}}"
            + "]";

    private StubHttpServer server;

    @Before
    public void setUp() throws Exception {
        server = new StubHttpServer();
    }

    @After
    public void tearDown() throws Exception {
        server.close();
    }

    private Client buildClient() {
        return new ClientBuilder("id", "token")
                .retryAtMost(0)
                .withCustomBaseUrl(server.url("/street-address"))
                .buildUsStreetApiClient();
    }

    @Test
    public void singleLookupIsSentAsGetAndPopulatesTheLookup() throws Exception {
        server.enqueue(200, SerializerSmokeTest.US_STREET_RESPONSE);

        Lookup lookup = new Lookup();
        lookup.setStreet("3214 N University Ave");
        lookup.setCity("Provo");
        lookup.setState("UT");

        try (Client client = buildClient()) {
            client.send(lookup);
        }

        StubHttpServer.RecordedRequest request = server.takeRequest();
        assertEquals("GET", request.method);
        assertTrue(request.target, request.target.startsWith("/street-address?"));
        assertTrue(request.target, request.target.contains("street=3214+N+University+Ave"));
        assertTrue(request.target, request.target.contains("city=Provo"));
        assertTrue(request.target, request.target.contains("state=UT"));
        assertTrue(request.target, request.target.contains("auth-id=id"));
        assertTrue(request.target, request.target.contains("auth-token=token"));

        assertEquals(1, lookup.getResult().size());
        Candidate candidate = lookup.getResult(0);
        assertEquals("3214 N University Ave # 409", candidate.getDeliveryLine1());
        assertEquals("Provo", candidate.getComponents().getCityName());
        assertEquals("Utah", candidate.getMetadata().getCountyName());
        assertEquals("S", candidate.getAnalysis().getDpvMatchCode());
    }

    @Test
    public void batchIsSentAsPostAndResultsAreAssigned() throws Exception {
        server.enqueue(200, BATCH_RESPONSE);

        Lookup first = new Lookup();
        first.setInputId("first");
        first.setStreet("1600 Amphitheatre Pkwy");
        first.setCity("Mountain View");
        first.setState("CA");

        Lookup second = new Lookup();
        second.setStreet("3214 N University Ave");
        second.setZipCode("84604");

        Batch batch = new Batch();
        batch.add(first);
        batch.add(second);

        try (Client client = buildClient()) {
            client.send(batch);
        }

        StubHttpServer.RecordedRequest request = server.takeRequest();
        assertEquals("POST", request.method);
        assertTrue(request.target, request.target.startsWith("/street-address?"));
        assertTrue(request.target, request.target.contains("auth-id=id"));
        String body = request.bodyAsString().trim();
        assertTrue(body, body.startsWith("["));
        assertTrue(body, body.endsWith("]"));
        assertTrue(body, body.contains("\"input_id\":\"first\""));
        assertTrue(body, body.contains("\"street\":\"1600 Amphitheatre Pkwy\""));
        assertTrue(body, body.contains("\"zipcode\":\"84604\""));

        assertEquals(1, first.getResult().size());
        assertEquals("1600 Amphitheatre Pkwy", first.getResult(0).getDeliveryLine1());
        assertEquals("CA", first.getResult(0).getComponents().getState());
        assertEquals(37.42357, first.getResult(0).getMetadata().getLatitude(), 0.00001);

        assertEquals(1, second.getResult().size());
        assertEquals("3214 N University Ave", second.getResult(0).getDeliveryLine1());
        assertEquals("Provo", second.getResult(0).getComponents().getCityName());
    }

    @Test
    public void unauthorizedResponseThrowsBadCredentialsException() throws Exception {
        server.enqueue(401, "{\"errors\":[{\"id\":1,\"message\":\"Authentication failed.\"}]}");

        Lookup lookup = new Lookup("3214 N University Ave Provo UT");

        try (Client client = buildClient()) {
            client.send(lookup);
            fail("Expected BadCredentialsException");
        } catch (BadCredentialsException e) {
            assertNotNull(e.getMessage());
            assertTrue(e.getMessage(), e.getMessage().contains("Authentication failed."));
        }

        assertEquals("GET", server.takeRequest().method);
    }
}
