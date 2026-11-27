package com.pccoe.placement.model;

import java.util.List;

/**
 * One extra question on a drive's in-app registration form (the student's profile fields are filled in automatically).
 * Types: TEXT, LONG_TEXT, NUMBER, YES_NO, CHOICE, LINK, DATE.
 */
public record RegistrationQuestion(String id, String label, String type, List<String> options, boolean required, String help) {
    public static final List<String> TYPES = List.of("TEXT", "LONG_TEXT", "NUMBER", "YES_NO", "CHOICE", "LINK", "DATE");
}
