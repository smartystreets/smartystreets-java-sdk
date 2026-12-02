package com.smartystreets.api;

import com.smartystreets.api.us_zipcode.Lookup;
import com.smartystreets.api.us_zipcode.Result;
import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

public class SmartySerializerTest {
    private static final String expectedJsonInput = "[{\"city\":\"Washington\",\"state\":\"District of Columbia\",\"zipcode\":\"20500\"},{\"city\":\"Provo\",\"state\":\"Utah\"},{\"zipcode\":\"54321\"}]";
    private static final String expectedJsonOutput = "[{\"input_index\":0,\"city_states\":[{\"city\":\"Washington\",\"state_abbreviation\":\"DC\",\"state\":\"District of Columbia\",\"mailable_city\":true}],\"zipcodes\":[{\"zipcode\":\"20500\",\"zipcode_type\":\"S\",\"default_city\":\"Washington\",\"county_fips\":\"11001\",\"county_name\":\"District of Columbia\",\"latitude\":38.89769,\"longitude\":-77.03869}]},{\"input_index\":1,\"input_id\":\"test id\",\"city_states\":[{\"city\":\"Provo\",\"state_abbreviation\":\"UT\",\"state\":\"Utah\",\"mailable_city\":true}],\"zipcodes\":[{\"zipcode\":\"84606\",\"zipcode_type\":\"S\",\"county_fips\":\"11501\",\"county_name\":\"Utah\",\"latitude\":38.89769,\"longitude\":-77.03869}]},{\"input_index\":2,\"status\":\"invalid_zipcode\",\"reason\":\"Invalid ZIP Code.\"}]";
    private final SmartySerializer smartySerializer = new SmartySerializer();

    @Test
    public void testSerialize() throws Exception {
        ArrayList<Lookup> lookups = new ArrayList<>();
        byte[] lookupBytes;
        lookups.add(new Lookup("Washington", "District of Columbia", "20500"));
        lookups.add(new Lookup("Provo", "Utah"));
        lookups.add(new Lookup("54321"));

        lookupBytes = smartySerializer.serialize(lookups);
        assertEquals(expectedJsonInput, new String(lookupBytes));
    }

    @Test
    public void testSerializeUsZipCodeLookupSendsInputIdAsInputId() throws Exception {
        ArrayList<Lookup> lookups = new ArrayList<>();
        lookups.add(new Lookup("Provo", "Utah", "84601").setInputId("my-id"));

        String json = new String(smartySerializer.serialize(lookups));

        assertEquals("[{\"city\":\"Provo\",\"input_id\":\"my-id\",\"state\":\"Utah\",\"zipcode\":\"84601\"}]", json);
    }

    @Test
    public void testDeserialize() throws Exception {
        Result[] results = smartySerializer.deserialize(expectedJsonOutput.getBytes(), Result[].class);

        assertNotNull(results[0]);
        assertEquals(0, results[0].getInputIndex());
        assertNotNull(results[0].getCity(0));
        assertEquals("Washington", results[0].getCity(0).getCity());
        assertEquals("20500", results[0].getZipCode(0).getZipCode());

        assertNotNull(results[1]);
        assertNull(results[1].getStatus());
        assertEquals("Utah", results[1].getCity(0).getState());
        assertEquals(38.89769, results[1].getZipCode(0).getLatitude(), .00001);

        assertNotNull(results[2]);
        assertNull(results[2].getCities());
        assertEquals("invalid_zipcode", results[2].getStatus());
        assertEquals("Invalid ZIP Code.", results[2].getReason());
    }

    @Test
    public void testDeserializeEmptyPayloadReturnsNull() throws Exception {
        assertNull(smartySerializer.deserialize(new byte[0], Result[].class));
        assertNull(smartySerializer.deserialize(null, Result[].class));
    }

    //region [ Behavior pinned across Jackson versions ]

    // Releases 5.1.0-7.4.0 used Jackson 3; the SDK now uses Jackson 2 so that it runs on Android
    // below API 34. These tests pin the behavior those releases had, so a Jackson upgrade or a
    // change to the mapper settings in SmartySerializer cannot silently change it.

    private Result[] deserializeResults(String json) throws IOException {
        return smartySerializer.deserialize(json.getBytes(StandardCharsets.UTF_8), Result[].class);
    }

    @Test
    public void testUnknownFieldsAreIgnored() throws Exception {
        Result[] results = deserializeResults(
                "[{\"input_index\":1,\"brand_new\":{\"a\":[1,2]},\"city_states\":[{\"city\":\"Provo\",\"new_field\":1}]}]");

        assertEquals(1, results[0].getInputIndex());
        assertEquals("Provo", results[0].getCity(0).getCity());
    }

    @Test
    public void testMissingAndNullObjectFieldsAreLeftNull() throws Exception {
        Result[] results = deserializeResults("[{},{\"status\":null,\"city_states\":null}]");

        assertEquals(0, results[0].getInputIndex());
        assertNull(results[0].getStatus());
        assertNull(results[1].getStatus());
        assertNull(results[1].getCities());
    }

    @Test
    public void testNullForPrimitiveFieldIsRejected() {
        assertThrows(IOException.class, () -> deserializeResults("[{\"input_index\":null}]"));
        assertThrows(IOException.class, () -> deserializeResults("[{\"city_states\":[{\"mailable_city\":null}]}]"));
        assertThrows(IOException.class, () -> deserializeResults("[{\"zipcodes\":[{\"latitude\":null}]}]"));
    }

    @Test
    public void testEmptyStringForNumberIsRejected() {
        assertThrows(IOException.class, () -> deserializeResults("[{\"input_index\":\"\"}]"));
    }

    @Test
    public void testScalarCoercions() throws Exception {
        Result[] results = deserializeResults(
                "[{\"input_index\":\"7\",\"status\":5,\"city_states\":[{\"mailable_city\":\"true\"}],\"zipcodes\":[{\"latitude\":38,\"longitude\":\"-77.5\"}]}]");

        assertEquals(7, results[0].getInputIndex());
        assertEquals("5", results[0].getStatus());
        assertTrue(results[0].getCity(0).getMailableCity());
        assertEquals(38.0, results[0].getZipCode(0).getLatitude(), 0);
        assertEquals(-77.5, results[0].getZipCode(0).getLongitude(), 0);
    }

    @Test
    public void testTrailingContentIsRejected() {
        assertThrows(IOException.class, () -> deserializeResults("[{\"input_index\":1}] garbage"));
        assertThrows(IOException.class, () -> deserializeResults("[{\"input_index\":1}] []"));
    }

    @Test
    public void testMalformedPayloadThrowsIOException() {
        assertThrows(IOException.class, () -> deserializeResults("[{\"input_index\":"));
        assertThrows(IOException.class, () -> deserializeResults("<html>502 Bad Gateway</html>"));
        assertThrows(IOException.class, () -> deserializeResults("{\"input_index\":1}"));
    }

    @Test
    public void testNestedUsStreetCandidateIsDeserialized() throws Exception {
        String json = "[{\"input_index\":2,\"candidate_index\":1,\"delivery_line_1\":\"1 A St\","
                + "\"components\":{\"zipcode\":\"84601\",\"future_field\":1},"
                + "\"metadata\":{\"latitude\":1.5,\"dst\":true},"
                + "\"analysis\":{\"dpv_match_code\":\"Y\"}}]";

        com.smartystreets.api.us_street.Candidate[] candidates = smartySerializer.deserialize(
                json.getBytes(StandardCharsets.UTF_8), com.smartystreets.api.us_street.Candidate[].class);

        assertEquals(2, candidates[0].getInputIndex());
        assertEquals(1, candidates[0].getCandidateIndex());
        assertEquals("1 A St", candidates[0].getDeliveryLine1());
        assertEquals("84601", candidates[0].getComponents().getZipCode());
        assertEquals(1.5, candidates[0].getMetadata().getLatitude(), 0);
        assertTrue(candidates[0].getMetadata().obeysDst());
        assertEquals("Y", candidates[0].getAnalysis().getDpvMatchCode());
    }

    @Test
    public void testUsStreetBatchPayloadIsUnchanged() throws Exception {
        com.smartystreets.api.us_street.Lookup enhancedByDefault = new com.smartystreets.api.us_street.Lookup("1 Rosedale St");
        enhancedByDefault.setCity("Baltimore");
        enhancedByDefault.setState("MD");
        enhancedByDefault.setInputId("id-1");

        com.smartystreets.api.us_street.Lookup strictWithCustomParameters = new com.smartystreets.api.us_street.Lookup();
        strictWithCustomParameters.setStreet("2 Main");
        strictWithCustomParameters.setZipCode("84601");
        strictWithCustomParameters.setMatch(com.smartystreets.api.us_street.MatchType.STRICT);
        strictWithCustomParameters.setMaxCandidates(3);
        strictWithCustomParameters.addCustomParameter("zeta", "z");
        strictWithCustomParameters.addCustomParameter("alpha", "a");

        com.smartystreets.api.us_street.Lookup invalidWithSpecialCharacters = new com.smartystreets.api.us_street.Lookup();
        invalidWithSpecialCharacters.setMatch(com.smartystreets.api.us_street.MatchType.INVALID);
        invalidWithSpecialCharacters.setLastline("x \"q\" \u00e9 </tag>");

        List<com.smartystreets.api.us_street.Lookup> lookups = new ArrayList<>();
        lookups.add(enhancedByDefault);
        lookups.add(strictWithCustomParameters);
        lookups.add(invalidWithSpecialCharacters);

        String expected = "[{\"candidates\":5,\"city\":\"Baltimore\",\"input_id\":\"id-1\",\"match\":\"enhanced\",\"result\":[],\"state\":\"MD\",\"street\":\"1 Rosedale St\"},"
                + "{\"candidates\":3,\"match\":\"strict\",\"result\":[],\"street\":\"2 Main\",\"zipcode\":\"84601\",\"zeta\":\"z\",\"alpha\":\"a\"},"
                + "{\"candidates\":0,\"lastline\":\"x \\\"q\\\" \u00e9 </tag>\",\"match\":\"invalid\",\"result\":[]}]";

        assertEquals(expected, new String(smartySerializer.serialize(lookups), StandardCharsets.UTF_8));
    }

    @Test
    public void testJackson3IsNotOnTheClasspath() {
        // Jackson 3 calls Class.isRecord(), which crashes on Android below API 34.
        assertThrows(ClassNotFoundException.class, () -> Class.forName("tools.jackson.databind.ObjectMapper"));
    }

    //endregion
}
