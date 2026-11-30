package com.smartystreets.api;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.junit.runners.Parameterized.Parameters;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collection;
import java.util.Iterator;
import java.util.Map;

import static org.junit.Assert.*;

/**
 * Deserializes one fixture for each response type that a client reads, with both
 * SmartySerializer (Jackson 3) and Jackson2Serializer (Jackson 2). The test then compares
 * every field of the two object graphs by reflection, so it does not depend on getters.
 * The fixtures in src/test/resources/serializer-parity/ come from the existing model tests.
 */
@RunWith(Parameterized.class)
public class SerializerParityTest {
    private final String fixture;
    private final Class<?> type;
    private final int minimumLeaves;

    public SerializerParityTest(String fixture, Class<?> type, int minimumLeaves) {
        this.fixture = fixture;
        this.type = type;
        this.minimumLeaves = minimumLeaves;
    }

    @Parameters(name = "{0}")
    public static Collection<Object[]> fixtures() {
        return Arrays.asList(new Object[][]{
                {"us_street_candidates.json", com.smartystreets.api.us_street.Candidate[].class, 70},
                {"us_zipcode_results.json", com.smartystreets.api.us_zipcode.Result[].class, 25},
                {"international_street_candidates.json", com.smartystreets.api.international_street.Candidate[].class, 120},
                {"international_autocomplete_result.json", com.smartystreets.api.international_autocomplete.Result.class, 12},
                {"international_postal_code_candidates.json", com.smartystreets.api.international_postal_code.Candidate[].class, 12},
                {"us_autocomplete_result.json", com.smartystreets.api.us_autocomplete.Result.class, 7},
                {"us_autocomplete_pro_result.json", com.smartystreets.api.us_autocomplete_pro.Result.class, 3},
                {"us_extract_result.json", com.smartystreets.api.us_extract.Result.class, 12},
                {"us_reverse_geo_response.json", com.smartystreets.api.us_reverse_geo.SmartyResponse.class, 10},
                {"us_enrichment_principal.json", com.smartystreets.api.us_enrichment.result_types.property_principal.PrincipalResponse[].class, 9},
                {"us_enrichment_secondary.json", com.smartystreets.api.us_enrichment.result_types.secondary.SecondaryResponse[].class, 25},
                {"us_enrichment_secondary_count.json", com.smartystreets.api.us_enrichment.result_types.secondary.SecondaryCountResponse[].class, 2},
                {"us_enrichment_georeference.json", com.smartystreets.api.us_enrichment.result_types.georeference.GeoReferenceResponse[].class, 10},
                {"us_enrichment_business_summary.json", com.smartystreets.api.us_enrichment.result_types.business.BusinessSummaryResponse[].class, 4},
                {"us_enrichment_business_detail.json", com.smartystreets.api.us_enrichment.result_types.business.BusinessDetailResponse[].class, 6},
        });
    }

    @Test
    public void bothSerializersReadTheSameObjectGraph() throws Exception {
        byte[] payload = readFixture(this.fixture);

        Object expected = new SmartySerializer().deserialize(payload, this.type);
        Object actual = new Jackson2Serializer().deserialize(payload, this.type);

        int leaves = assertDeepEquals("$", expected, actual);
        assertTrue(this.fixture + ": only " + leaves + " non-null values were read; the fixture does not exercise the model",
                leaves >= this.minimumLeaves);
    }

    @Test
    public void bothSerializersWriteTheSameJson() throws Exception {
        Object model = new SmartySerializer().deserialize(readFixture(this.fixture), this.type);

        assertEquals(new String(new SmartySerializer().serialize(model), StandardCharsets.UTF_8),
                new String(new Jackson2Serializer().serialize(model), StandardCharsets.UTF_8));
    }

    private static byte[] readFixture(String name) throws IOException {
        try (InputStream in = SerializerParityTest.class.getResourceAsStream("/serializer-parity/" + name)) {
            assertNotNull("missing fixture " + name, in);
            return in.readAllBytes();
        }
    }

    // assertDeepEquals compares two object graphs field by field and returns the number of non-null leaf values.
    private static int assertDeepEquals(String path, Object expected, Object actual) throws IllegalAccessException {
        if (expected == null || actual == null) {
            assertEquals(path, expected, actual);
            return 0;
        }
        assertEquals(path + " type", expected.getClass(), actual.getClass());
        Class<?> type = expected.getClass();

        if (isLeaf(type)) {
            assertEquals(path, expected, actual);
            return 1;
        }
        if (type.isArray()) {
            assertEquals(path + " length", Array.getLength(expected), Array.getLength(actual));
            int leaves = 0;
            for (int i = 0; i < Array.getLength(expected); i++) {
                leaves += assertDeepEquals(path + "[" + i + "]", Array.get(expected, i), Array.get(actual, i));
            }
            return leaves;
        }
        if (expected instanceof Collection) {
            Collection<?> e = (Collection<?>) expected;
            Collection<?> a = (Collection<?>) actual;
            assertEquals(path + " size", e.size(), a.size());
            int leaves = 0;
            int i = 0;
            for (Iterator<?> ei = e.iterator(), ai = a.iterator(); ei.hasNext(); i++) {
                leaves += assertDeepEquals(path + "[" + i + "]", ei.next(), ai.next());
            }
            return leaves;
        }
        if (expected instanceof Map) {
            Map<?, ?> e = (Map<?, ?>) expected;
            Map<?, ?> a = (Map<?, ?>) actual;
            assertEquals(path + " keys", e.keySet(), a.keySet());
            int leaves = 0;
            for (Object key : e.keySet()) {
                leaves += assertDeepEquals(path + "." + key, e.get(key), a.get(key));
            }
            return leaves;
        }
        assertTrue(path + ": unexpected type " + type.getName(), type.getName().startsWith("com.smartystreets.api."));

        int leaves = 0;
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field field : c.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || field.isSynthetic()) {
                    continue;
                }
                field.setAccessible(true);
                leaves += assertDeepEquals(path + "." + field.getName(), field.get(expected), field.get(actual));
            }
        }
        return leaves;
    }

    private static boolean isLeaf(Class<?> type) {
        return type.isPrimitive() || type.isEnum() || type == String.class || type == Boolean.class
                || type == Character.class || Number.class.isAssignableFrom(type);
    }
}
