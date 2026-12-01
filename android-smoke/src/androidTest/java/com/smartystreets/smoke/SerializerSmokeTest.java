package com.smartystreets.smoke;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.smartystreets.api.SmartySerializer;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Runs the SDK's JSON (de)serialization on a real Android runtime. This is where
 * a JSON library that uses APIs missing from older Android versions (for example
 * Class.isRecord(), API 34+) fails.
 */
@RunWith(AndroidJUnit4.class)
public class SerializerSmokeTest {

    // Copied from src/test/java/com/smartystreets/api/us_street/CandidateTest.java
    static final String US_STREET_RESPONSE = """
            [
            {
            "input_id": "blah",
            "input_index": 0,
            "candidate_index": 4242,
            "addressee": "John Smith",
            "delivery_line_1": "3214 N University Ave # 409",
            "delivery_line_2": "blah blah",
            "last_line": "Provo UT 84604-4405",
            "delivery_point_barcode": "846044405140",
            "smarty_key": "1750774478",
            "smarty_key_ext": "0",
            "components": {
            "primary_number": "3214",
            "street_predirection": "N",
            "street_postdirection": "Q",
            "street_name": "University",
            "street_suffix": "Ave",
            "secondary_number": "409",
            "secondary_designator": "#",
            "extra_secondary_number": "410",
            "extra_secondary_designator": "Apt",
            "pmb_number": "411",
            "pmb_designator": "Box",
            "city_name": "Provo",
            "default_city_name": "Provo",
            "state_abbreviation": "UT",
            "zipcode": "84604",
            "plus4_code": "4405",
            "delivery_point": "14",
            "delivery_point_check_digit": "0",
            "urbanization": "urbanization"
            },
            "metadata": {
            "record_type": "S",
            "zip_type": "Standard",
            "county_fips": "49049",
            "county_name": "Utah",
            "carrier_route": "C016",
            "congressional_district": "03",
            "building_default_indicator": "hi",
            "rdi": "Commercial",
            "elot_sequence": "0016",
            "elot_sort": "A",
            "latitude": 40.27658,
            "longitude": -111.65759,
            "precision": "Zip9",
            "time_zone": "Mountain",
            "utc_offset": -7,
            "dst": true,
            "iana_time_zone": "America/Denver",
            "iana_utc_offset": -7,
            "iana_dst": true,
            "ews_match": true
            },
            "analysis": {
            "dpv_match_code": "S",
            "dpv_footnotes": "AACCRR",
            "dpv_cmra": "Y",
            "dpv_vacant": "N",
            "dpv_no_stat": "N",
            "active": "Y",
            "components": {
            "primary_number": {"status": "confirmed"},
            "street_predirection": {"status": "confirmed", "change": ["replaced"]},
            "street_name": {"status": "confirmed", "change": ["abbreviation"]},
            "street_suffix": {"status": "confirmed"},
            "secondary_number": {"status": "unconfirmed"},
            "secondary_designator": {"status": "unconfirmed", "change": ["added"]},
            "city_name": {"status": "confirmed"},
            "state_abbreviation": {"status": "confirmed"},
            "zipcode": {"status": "confirmed"},
            "plus4_code": {"status": "confirmed", "change": ["added"]}
            },
            "footnotes": "footnotes",
            "lacslink_code": "lacslink_code",
            "lacslink_indicator": "lacslink_indicator",
            "suitelink_match": true,
            "enhanced_match": "enhanced_match"
            }
            }
            ]
            """;

    // Subset of src/test/java/com/smartystreets/api/international_street/CandidateTest.java
    static final String INTERNATIONAL_STREET_RESPONSE = "[{\"input_id\":\"1234\",\"organization\":\"1\",\"address1\":\"2\",\"address2\":\"3\"," +
            "\"components\":{\"country_iso_3\":\"14\",\"administrative_area\":\"16\",\"locality\":\"21\"," +
            "\"postal_code\":\"22\",\"premise_number\":\"27\",\"thoroughfare_name\":\"32\"}," +
            "\"metadata\":{\"latitude\":52.0,\"longitude\":53.0," +
            "\"geocode_precision\":\"54\",\"geocode_classification\":\"multiple-point-average\",\"address_format\":\"56\"}," +
            "\"analysis\":{\"verification_status\":\"57\",\"address_precision\":\"58\"," +
            "\"max_address_precision\":\"59\",\"changes\":{\"organization\":\"60\",\"address1\":\"61\"," +
            "\"components\":{\"locality\":\"81\",\"postal_code\":\"82\"}}}}]";

    // Copied from src/test/java/com/smartystreets/api/SmartySerializerTest.java
    static final String US_ZIPCODE_RESPONSE = "[{\"input_index\":0,\"city_states\":[{\"city\":\"Washington\",\"state_abbreviation\":\"DC\",\"state\":\"District of Columbia\",\"mailable_city\":true}],\"zipcodes\":[{\"zipcode\":\"20500\",\"zipcode_type\":\"S\",\"default_city\":\"Washington\",\"county_fips\":\"11001\",\"county_name\":\"District of Columbia\",\"latitude\":38.89769,\"longitude\":-77.03869}]},{\"input_index\":1,\"input_id\":\"test id\",\"city_states\":[{\"city\":\"Provo\",\"state_abbreviation\":\"UT\",\"state\":\"Utah\",\"mailable_city\":true}],\"zipcodes\":[{\"zipcode\":\"84606\",\"zipcode_type\":\"S\",\"county_fips\":\"11501\",\"county_name\":\"Utah\",\"latitude\":38.89769,\"longitude\":-77.03869}]},{\"input_index\":2,\"status\":\"invalid_zipcode\",\"reason\":\"Invalid ZIP Code.\"}]";

    private final SmartySerializer serializer = new SmartySerializer();

    @Test
    public void deserializesUsStreetCandidates() throws Exception {
        com.smartystreets.api.us_street.Candidate[] candidates = serializer.deserialize(
                US_STREET_RESPONSE.getBytes(StandardCharsets.UTF_8),
                com.smartystreets.api.us_street.Candidate[].class);

        assertEquals(1, candidates.length);
        com.smartystreets.api.us_street.Candidate candidate = candidates[0];

        assertEquals(0, candidate.getInputIndex());
        assertEquals(4242, candidate.getCandidateIndex());
        assertEquals("blah", candidate.getInputId());
        assertEquals("3214 N University Ave # 409", candidate.getDeliveryLine1());
        assertEquals("Provo UT 84604-4405", candidate.getLastLine());
        assertEquals("1750774478", candidate.getSmartyKey());

        assertEquals("3214", candidate.getComponents().getPrimaryNumber());
        assertEquals("N", candidate.getComponents().getStreetPredirection());
        assertEquals("Provo", candidate.getComponents().getCityName());
        assertEquals("UT", candidate.getComponents().getState());
        assertEquals("84604", candidate.getComponents().getZipCode());
        assertEquals("4405", candidate.getComponents().getPlus4Code());

        assertEquals("S", candidate.getMetadata().getRecordType());
        assertEquals("Utah", candidate.getMetadata().getCountyName());
        assertEquals("Commercial", candidate.getMetadata().getRdi());
        assertEquals(40.27658, candidate.getMetadata().getLatitude(), 0.00001);
        assertEquals(-111.65759, candidate.getMetadata().getLongitude(), 0.00001);
        assertEquals("America/Denver", candidate.getMetadata().getIanaTimeZone());
        assertTrue(candidate.getMetadata().obeysDst());
        assertTrue(candidate.getMetadata().isEwsMatch());

        assertEquals("S", candidate.getAnalysis().getDpvMatchCode());
        assertEquals("AACCRR", candidate.getAnalysis().getDpvFootnotes());
        assertEquals("Y", candidate.getAnalysis().getCmra());
        assertTrue(candidate.getAnalysis().isSuiteLinkMatch());
        assertEquals("confirmed", candidate.getAnalysis().getComponents().getPrimaryNumber().getStatus());
        assertNull(candidate.getAnalysis().getComponents().getPrimaryNumber().getChange());
        assertEquals("replaced", candidate.getAnalysis().getComponents().getStreetPredirection().getChange().get(0));
        assertEquals("added", candidate.getAnalysis().getComponents().getPlus4Code().getChange().get(0));
    }

    @Test
    public void deserializesInternationalStreetCandidate() throws Exception {
        com.smartystreets.api.international_street.Candidate candidate = serializer.deserialize(
                INTERNATIONAL_STREET_RESPONSE.getBytes(StandardCharsets.UTF_8),
                com.smartystreets.api.international_street.Candidate[].class)[0];

        assertEquals("1234", candidate.getInputId());
        assertEquals("1", candidate.getOrganization());
        assertEquals("2", candidate.getAddress1());

        assertNotNull(candidate.getComponents());
        assertEquals("14", candidate.getComponents().getCountryIso3());
        assertEquals("21", candidate.getComponents().getLocality());
        assertEquals("22", candidate.getComponents().getPostalCode());

        assertNotNull(candidate.getMetadata());
        assertEquals(52, candidate.getMetadata().getLatitude(), 0.001);
        assertEquals("multiple-point-average", candidate.getMetadata().getGeocodeClassification());

        assertNotNull(candidate.getAnalysis());
        assertEquals("57", candidate.getAnalysis().getVerificationStatus());
        assertEquals("61", candidate.getAnalysis().getChanges().getAddress1());
        assertEquals("82", candidate.getAnalysis().getChanges().getComponents().getPostalCode());
    }

    @Test
    public void deserializesUsZipCodeResults() throws Exception {
        com.smartystreets.api.us_zipcode.Result[] results = serializer.deserialize(
                US_ZIPCODE_RESPONSE.getBytes(StandardCharsets.UTF_8),
                com.smartystreets.api.us_zipcode.Result[].class);

        assertEquals(3, results.length);
        assertEquals("Washington", results[0].getCity(0).getCity());
        assertEquals("20500", results[0].getZipCode(0).getZipCode());
        assertEquals("Utah", results[1].getCity(0).getState());
        assertEquals(38.89769, results[1].getZipCode(0).getLatitude(), 0.00001);
        assertNull(results[2].getCities());
        assertEquals("invalid_zipcode", results[2].getStatus());
        assertEquals("Invalid ZIP Code.", results[2].getReason());
    }

    @Test
    public void serializesUsStreetLookups() throws Exception {
        com.smartystreets.api.us_street.Lookup first = new com.smartystreets.api.us_street.Lookup();
        first.setInputId("first");
        first.setStreet("1600 Amphitheatre Pkwy");
        first.setCity("Mountain View");
        first.setState("CA");

        com.smartystreets.api.us_street.Lookup second = new com.smartystreets.api.us_street.Lookup();
        second.setStreet("3214 N University Ave");
        second.setZipCode("84604");

        List<com.smartystreets.api.us_street.Lookup> lookups = new ArrayList<>();
        lookups.add(first);
        lookups.add(second);

        String json = new String(serializer.serialize(lookups), StandardCharsets.UTF_8);

        assertTrue(json, json.startsWith("["));
        assertTrue(json, json.endsWith("]"));
        assertTrue(json, json.contains("\"input_id\":\"first\""));
        assertTrue(json, json.contains("\"street\":\"1600 Amphitheatre Pkwy\""));
        assertTrue(json, json.contains("\"city\":\"Mountain View\""));
        assertTrue(json, json.contains("\"state\":\"CA\""));
        assertTrue(json, json.contains("\"street\":\"3214 N University Ave\""));
        assertTrue(json, json.contains("\"zipcode\":\"84604\""));
        assertTrue(json, json.contains("\"match\":\"enhanced\""));
        assertTrue(json, json.contains("\"candidates\":"));
    }
}
