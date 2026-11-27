package com.pccoe.placement.model;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.util.*;

/** Stores small JSON values (form questions, answers) in a text column. */
public final class JsonConverters {
    private static final ObjectMapper M = new ObjectMapper();

    private JsonConverters() {}

    @Converter
    public static class Questions implements AttributeConverter<List<RegistrationQuestion>, String> {
        @Override public String convertToDatabaseColumn(List<RegistrationQuestion> v) {
            try { return v == null || v.isEmpty() ? null : M.writeValueAsString(v); } catch (Exception e) { throw new IllegalStateException(e); }
        }
        @Override public List<RegistrationQuestion> convertToEntityAttribute(String s) {
            try { return s == null || s.isBlank() ? new ArrayList<>() : M.readValue(s, new TypeReference<List<RegistrationQuestion>>() {}); }
            catch (Exception e) { return new ArrayList<>(); }
        }
    }

    @Converter
    public static class StringMap implements AttributeConverter<Map<String, String>, String> {
        @Override public String convertToDatabaseColumn(Map<String, String> v) {
            try { return v == null || v.isEmpty() ? null : M.writeValueAsString(v); } catch (Exception e) { throw new IllegalStateException(e); }
        }
        @Override public Map<String, String> convertToEntityAttribute(String s) {
            try { return s == null || s.isBlank() ? new LinkedHashMap<>() : M.readValue(s, new TypeReference<LinkedHashMap<String, String>>() {}); }
            catch (Exception e) { return new LinkedHashMap<>(); }
        }
    }

    @Converter
    public static class StringList implements AttributeConverter<List<String>, String> {
        @Override public String convertToDatabaseColumn(List<String> v) {
            try { return v == null || v.isEmpty() ? null : M.writeValueAsString(v); } catch (Exception e) { throw new IllegalStateException(e); }
        }
        @Override public List<String> convertToEntityAttribute(String s) {
            try { return s == null || s.isBlank() ? new ArrayList<>() : M.readValue(s, new TypeReference<List<String>>() {}); }
            catch (Exception e) { return new ArrayList<>(); }
        }
    }

    @Converter
    public static class MapList implements AttributeConverter<List<Map<String, String>>, String> {
        @Override public String convertToDatabaseColumn(List<Map<String, String>> v) {
            try { return v == null || v.isEmpty() ? null : M.writeValueAsString(v); } catch (Exception e) { throw new IllegalStateException(e); }
        }
        @Override public List<Map<String, String>> convertToEntityAttribute(String s) {
            try { return s == null || s.isBlank() ? new ArrayList<>() : M.readValue(s, new TypeReference<List<Map<String, String>>>() {}); }
            catch (Exception e) { return new ArrayList<>(); }
        }
    }
}
