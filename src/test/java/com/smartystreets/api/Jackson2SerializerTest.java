package com.smartystreets.api;

import com.smartystreets.api.us_street.CountySource;
import com.smartystreets.api.us_street.MatchType;
import com.smartystreets.api.us_street.OutputFormat;
import com.smartystreets.api.us_zipcode.Lookup;
import com.smartystreets.api.us_zipcode.Result;
import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.Assert.*;

public class Jackson2SerializerTest {
    private static final String expectedJsonInput = "[{\"city\":\"Washington\",\"state\":\"District of Columbia\",\"zipcode\":\"20500\"},{\"city\":\"Provo\",\"state\":\"Utah\"},{\"zipcode\":\"54321\"}]";
    private static final String expectedJsonOutput = "[{\"input_index\":0,\"city_states\":[{\"city\":\"Washington\",\"state_abbreviation\":\"DC\",\"state\":\"District of Columbia\",\"mailable_city\":true}],\"zipcodes\":[{\"zipcode\":\"20500\",\"zipcode_type\":\"S\",\"default_city\":\"Washington\",\"county_fips\":\"11001\",\"county_name\":\"District of Columbia\",\"latitude\":38.89769,\"longitude\":-77.03869}]},{\"input_index\":1,\"input_id\":\"test id\",\"city_states\":[{\"city\":\"Provo\",\"state_abbreviation\":\"UT\",\"state\":\"Utah\",\"mailable_city\":true}],\"zipcodes\":[{\"zipcode\":\"84606\",\"zipcode_type\":\"S\",\"county_fips\":\"11501\",\"county_name\":\"Utah\",\"latitude\":38.89769,\"longitude\":-77.03869}]},{\"input_index\":2,\"status\":\"invalid_zipcode\",\"reason\":\"Invalid ZIP Code.\"}]";
    private final Jackson2Serializer jackson2Serializer = new Jackson2Serializer();
    private final SmartySerializer smartySerializer = new SmartySerializer();

    @Test
    public void testSerialize() throws Exception {
        ArrayList<Lookup> lookups = new ArrayList<>();
        byte[] lookupBytes;
        lookups.add(new Lookup("Washington", "District of Columbia", "20500"));
        lookups.add(new Lookup("Provo", "Utah"));
        lookups.add(new Lookup("54321"));

        lookupBytes = jackson2Serializer.serialize(lookups);
        assertEquals(expectedJsonInput, new String(lookupBytes));
    }

    @Test
    public void testDeserialize() throws Exception {
        Result[] results = jackson2Serializer.deserialize(expectedJsonOutput.getBytes(), Result[].class);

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
        assertNull(jackson2Serializer.deserialize(new byte[0], Result[].class));
        assertNull(jackson2Serializer.deserialize(null, Result[].class));
    }

    @Test
    public void testSerializeUsStreetBatchMatchesSmartySerializer() throws Exception {
        List<com.smartystreets.api.us_street.Lookup> lookups = new ArrayList<>();

        com.smartystreets.api.us_street.Lookup full = new com.smartystreets.api.us_street.Lookup();
        full.setInputId("id-1");
        full.setStreet("3214 N University Ave");
        full.setStreet2("Building B");
        full.setSecondary("409");
        full.setCity("Provo");
        full.setState("UT");
        full.setZipCode("84604");
        full.setLastline("Provo UT 84604");
        full.setAddressee("John Smith");
        full.setUrbanization("urbanization");
        full.setCountySource(CountySource.GEOGRAPHIC);
        full.setMatch(MatchType.STRICT);
        full.setFormat(OutputFormat.PROJECT_USA);
        full.setMaxCandidates(3);
        full.setCompatibility("compat");
        full.addCustomParameter("custom_b", "2");
        full.addCustomParameter("custom_a", "1");
        lookups.add(full);
        lookups.add(new com.smartystreets.api.us_street.Lookup("1600 Amphitheatre Pkwy, Mountain View, CA"));

        String expected = new String(smartySerializer.serialize(lookups), StandardCharsets.UTF_8);
        String actual = new String(jackson2Serializer.serialize(lookups), StandardCharsets.UTF_8);

        assertEquals(expected, actual);
        assertTrue(actual.contains("\"match\":\"strict\""));
        assertTrue(actual.contains("\"custom_a\":\"1\""));
    }

    @Test
    public void testSerializeSpecialCharactersMatchesSmartySerializer() throws Exception {
        List<com.smartystreets.api.us_street.Lookup> lookups = new ArrayList<>();
        com.smartystreets.api.us_street.Lookup lookup = new com.smartystreets.api.us_street.Lookup("123 1/2 Main St, c/o \"Ann\" \\ Bo\t<x>&");
        lookup.setUrbanization("Urb. Las Am\u00e9ricas");
        lookup.setAddressee("Caf\u00e9 \uD83D\uDE00 \uD842\uDFB7 \u2028");
        lookups.add(lookup);

        assertArrayEquals(smartySerializer.serialize(lookups), jackson2Serializer.serialize(lookups));
    }

    @Test
    public void testSerializeNullCustomParameterMatchesSmartySerializer() throws Exception {
        // NON_NULL applies to properties only. A null value in a map (here the @JsonAnyGetter map of
        // custom parameters) stays in the JSON, the same as in SmartySerializer.
        List<com.smartystreets.api.us_street.Lookup> lookups = new ArrayList<>();
        com.smartystreets.api.us_street.Lookup lookup = new com.smartystreets.api.us_street.Lookup("1 Main St");
        lookup.addCustomParameter("k", null);
        lookups.add(lookup);

        String expected = new String(smartySerializer.serialize(lookups), StandardCharsets.UTF_8);
        String actual = new String(jackson2Serializer.serialize(lookups), StandardCharsets.UTF_8);

        assertEquals(expected, actual);
        assertTrue(actual.contains("\"k\":null"));
    }

    @Test
    public void testSerializeMapWithNullValueMatchesSmartySerializer() throws Exception {
        Map<String, Object> map = new TreeMap<>();
        map.put("a", null);
        map.put("b", 1);

        assertEquals(new String(smartySerializer.serialize(map), StandardCharsets.UTF_8),
                new String(jackson2Serializer.serialize(map), StandardCharsets.UTF_8));
        assertEquals("{\"a\":null,\"b\":1}", new String(jackson2Serializer.serialize(map), StandardCharsets.UTF_8));
    }

    @Test
    public void testSerializeUsZipCodeBatchMatchesSmartySerializer() throws Exception {
        ArrayList<Lookup> lookups = new ArrayList<>();
        Lookup lookup = new Lookup("Provo", "UT", "84604");
        lookup.setInputId("zip-1");
        lookup.setCompatibility("compat");
        lookups.add(lookup);
        lookups.add(new Lookup("54321"));

        assertEquals(new String(smartySerializer.serialize(lookups), StandardCharsets.UTF_8),
                new String(jackson2Serializer.serialize(lookups), StandardCharsets.UTF_8));
    }

    @Test
    public void testDeserializeIgnoresUnknownPropertiesLikeSmartySerializer() throws Exception {
        byte[] payload = "[{\"input_index\":4,\"not_a_field\":{\"x\":[1,2]},\"status\":\"ok\"}]".getBytes();

        Result[] expected = smartySerializer.deserialize(payload, Result[].class);
        Result[] actual = jackson2Serializer.deserialize(payload, Result[].class);

        assertEquals(expected[0].getInputIndex(), actual[0].getInputIndex());
        assertEquals("ok", actual[0].getStatus());
    }

    @Test
    public void testRejectsTrailingTokensLikeSmartySerializer() {
        byte[] payload = "[{\"input_index\":0}] []".getBytes();

        assertThrows(Exception.class, () -> smartySerializer.deserialize(payload, Result[].class));
        assertThrows(IOException.class, () -> jackson2Serializer.deserialize(payload, Result[].class));
    }

    @Test
    public void testFeatureFlagsMatchJackson3Defaults() throws IOException {
        // SmartySerializer uses the Jackson 3 defaults. Each databind and JSON read or write feature
        // that exists in both versions must have the same state in Jackson2Serializer. Date and time features are not
        // compared: Jackson 3 keeps them in DateTimeFeature, and no SDK model has a date or time type.
        tools.jackson.databind.json.JsonMapper jackson3 = tools.jackson.databind.json.JsonMapper.builder().build();
        com.fasterxml.jackson.databind.ObjectMapper jackson2 = jackson2Serializer.getMapper();

        Map<String, Boolean> want = new TreeMap<>();
        for (tools.jackson.databind.MapperFeature f : tools.jackson.databind.MapperFeature.values())
            want.put(f.name(), jackson3.isEnabled(f));
        for (tools.jackson.databind.DeserializationFeature f : tools.jackson.databind.DeserializationFeature.values())
            want.put(f.name(), jackson3.isEnabled(f));
        for (tools.jackson.databind.SerializationFeature f : tools.jackson.databind.SerializationFeature.values())
            want.put(f.name(), jackson3.isEnabled(f));
        for (tools.jackson.databind.cfg.EnumFeature f : tools.jackson.databind.cfg.EnumFeature.values())
            want.put(f.name(), jackson3.isEnabled(f));
        for (tools.jackson.core.json.JsonWriteFeature f : tools.jackson.core.json.JsonWriteFeature.values())
            want.put(f.name(), jackson3.isEnabled(f));
        for (tools.jackson.core.json.JsonReadFeature f : tools.jackson.core.json.JsonReadFeature.values())
            want.put(f.name(), jackson3.isEnabled(f));

        Map<String, Boolean> got = new TreeMap<>();
        for (com.fasterxml.jackson.databind.MapperFeature f : com.fasterxml.jackson.databind.MapperFeature.values())
            got.put(f.name(), jackson2.isEnabled(f));
        for (com.fasterxml.jackson.databind.DeserializationFeature f : com.fasterxml.jackson.databind.DeserializationFeature.values())
            got.put(f.name(), jackson2.isEnabled(f));
        for (com.fasterxml.jackson.databind.SerializationFeature f : com.fasterxml.jackson.databind.SerializationFeature.values())
            got.put(f.name(), jackson2.isEnabled(f));
        for (com.fasterxml.jackson.databind.cfg.EnumFeature f : com.fasterxml.jackson.databind.cfg.EnumFeature.values())
            got.put(f.name(), jackson2.getDeserializationConfig().isEnabled(f));
        try (com.fasterxml.jackson.core.JsonGenerator generator = jackson2.createGenerator(new java.io.ByteArrayOutputStream());
             com.fasterxml.jackson.core.JsonParser parser = jackson2.createParser("{}".getBytes())) {
            for (com.fasterxml.jackson.core.json.JsonWriteFeature f : com.fasterxml.jackson.core.json.JsonWriteFeature.values())
                got.put(f.name(), f.mappedFeature() != null
                        ? generator.isEnabled(f.mappedFeature())
                        : f.enabledIn(generator.getFormatFeatures()));
            for (com.fasterxml.jackson.core.json.JsonReadFeature f : com.fasterxml.jackson.core.json.JsonReadFeature.values())
                got.put(f.name(), f.mappedFeature() != null
                        ? parser.isEnabled(f.mappedFeature())
                        : f.enabledIn(parser.getFormatFeatures()));
        }

        List<String> different = new ArrayList<>();
        for (Map.Entry<String, Boolean> entry : want.entrySet()) {
            Boolean jackson2State = got.get(entry.getKey());
            if (jackson2State != null && !jackson2State.equals(entry.getValue())) {
                different.add(entry.getKey() + " (Jackson 3: " + entry.getValue() + ", Jackson2Serializer: " + jackson2State + ")");
            }
        }
        assertEquals("[]", different.toString());
    }

    @Test
    public void testRejectsNullForPrimitiveLikeSmartySerializer() {
        byte[] payload = "[{\"input_index\":null}]".getBytes();

        assertThrows(Exception.class, () -> smartySerializer.deserialize(payload, Result[].class));
        assertThrows(IOException.class, () -> jackson2Serializer.deserialize(payload, Result[].class));
    }
}
