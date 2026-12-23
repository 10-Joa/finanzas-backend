package com.finanzas.savings.domain;

/** La ficha: lo que hace tuya la meta. Todo es opcional. */
public record GoalProfile(String destination, String durationLabel, String motivationQuote, String notes) {

    public static final GoalProfile EMPTY = new GoalProfile(null, null, null, null);
    private static final int MAX_QUOTE = 300;
    private static final int MAX_NOTES = 2000;

    public static GoalProfile of(String destination, String durationLabel, String motivationQuote, String notes) {
        return new GoalProfile(Inputs.text("destination", destination, Inputs.MAX_NAME),
                Inputs.text("durationLabel", durationLabel, Inputs.MAX_NAME),
                Inputs.text("motivationQuote", motivationQuote, MAX_QUOTE), Inputs.text("notes", notes, MAX_NOTES));
    }
}
