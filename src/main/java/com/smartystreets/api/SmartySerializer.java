package com.smartystreets.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.json.JsonWriteFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.cfg.CoercionAction;
import com.fasterxml.jackson.databind.cfg.CoercionInputShape;
import com.fasterxml.jackson.databind.json.JsonMapper;

import java.io.*;

public class SmartySerializer implements Serializer {
    // The SDK uses Jackson 2.x because Jackson 3.x requires Android API 34+ (it calls Class.isRecord()).
    // Releases 5.1.0 through 7.4.0 used Jackson 3.x, so every setting below pins a Jackson 3 default
    // that differs in Jackson 2, to keep request payloads and response handling the same.
    private static final JsonMapper MAPPER = JsonMapper.builder()
        .defaultPropertyInclusion(JsonInclude.Value.construct(JsonInclude.Include.NON_NULL, JsonInclude.Include.ALWAYS))
        .enable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY)
        .enable(MapperFeature.FIX_FIELD_NAME_UPPER_CASE_PREFIX)
        .disable(MapperFeature.USE_GETTERS_AS_SETTERS)
        .disable(MapperFeature.ALLOW_FINAL_FIELDS_AS_MUTATORS)
        .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
        .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
        .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
        .disable(SerializationFeature.FAIL_ON_EMPTY_BEANS)
        .enable(JsonWriteFeature.COMBINE_UNICODE_SURROGATES_IN_UTF8)
        .withCoercionConfigDefaults(config -> config.setCoercion(CoercionInputShape.EmptyString, CoercionAction.Fail))
        .build();

    public SmartySerializer() {}

    public byte[] serialize(Object obj) throws IOException {
        return MAPPER.writeValueAsBytes(obj);
    }

    public <T> T deserialize(byte[] payload, Class<T> type) throws IOException {
        if (payload == null || payload.length == 0) {
            return null;
        }
        return MAPPER.readValue(payload, type);
    }
}
