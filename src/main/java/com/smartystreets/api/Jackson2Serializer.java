package com.smartystreets.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.json.JsonWriteFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;

import java.io.IOException;

/**
 * A <b>Serializer</b> that uses Jackson 2 (<b>com.fasterxml.jackson.core:jackson-databind</b>)
 * in place of the default Jackson 3 <b>SmartySerializer</b>.<br>
 * Use it on Android below API 34. Jackson 3 calls <b>Class.isRecord()</b>, which does not
 * exist there, and the default serializer then fails with <b>NoSuchMethodError</b>.<br>
 * The SDK declares Jackson 2 as an optional dependency, so you must add
 * <b>com.fasterxml.jackson.core:jackson-databind</b> 2.21 or later to your own build.<br>
 * Older 2.x versions do not have all the features that this class sets, and the constructor
 * then fails with <b>NoSuchFieldError</b>.<br>
 * <pre>
 * new ClientBuilder(credentials).withSerializer(new Jackson2Serializer())
 * </pre>
 * This class sets Jackson 2 to the Jackson 3 defaults that affect the SDK's JSON.
 * Tests compare its output with <b>SmartySerializer</b> for each SDK model. One difference
 * stays: for bad JSON it throws an <b>IOException</b>, where Jackson 3 throws an unchecked
 * <b>JacksonException</b>.
 */
public class Jackson2Serializer implements Serializer {
    private final ObjectMapper mapper;

    public Jackson2Serializer() {
        this.mapper = JsonMapper.builder()
            // NON_NULL for properties only, like SmartySerializer. serializationInclusion(NON_NULL)
            // would also drop null values inside maps, such as null custom parameters.
            .defaultPropertyInclusion(JsonInclude.Value.construct(JsonInclude.Include.NON_NULL, JsonInclude.Include.USE_DEFAULTS))
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(DeserializationFeature.READ_ENUMS_USING_TO_STRING)
            .enable(SerializationFeature.WRITE_ENUMS_USING_TO_STRING)
            .disable(SerializationFeature.FAIL_ON_EMPTY_BEANS)
            .disable(SerializationFeature.FAIL_ON_ORDER_MAP_BY_INCOMPARABLE_KEY)
            .enable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY)
            .disable(MapperFeature.USE_GETTERS_AS_SETTERS)
            .disable(MapperFeature.ALLOW_FINAL_FIELDS_AS_MUTATORS)
            .disable(MapperFeature.DEFAULT_VIEW_INCLUSION)
            .enable(MapperFeature.FIX_FIELD_NAME_UPPER_CASE_PREFIX)
            .enable(MapperFeature.ALLOW_VOID_VALUED_PROPERTIES)
            .enable(JsonWriteFeature.COMBINE_UNICODE_SURROGATES_IN_UTF8)
            .build();
    }

    public byte[] serialize(Object obj) throws IOException {
        return this.mapper.writeValueAsBytes(obj);
    }

    public <T> T deserialize(byte[] payload, Class<T> type) throws IOException {
        if (payload == null || payload.length == 0) {
            return null;
        }
        return this.mapper.readValue(payload, type);
    }

    ObjectMapper getMapper() {
        return this.mapper;
    }
}
